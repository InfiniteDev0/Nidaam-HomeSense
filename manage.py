#!/usr/bin/env python3
"""One entry point for local setup and running. Needs only the standard library.

    python manage.py setup [--reset]    Install dependencies, create databases, seed data, train models
    python manage.py train              Retrain the machine-learning models
    python manage.py test               Run the Python, Java and frontend checks
    python manage.py start [--compiled] Start the ML service, the API and the storefront
    python manage.py smoke              Run the end-to-end test against the running system
    python manage.py photos [--list]    Link the files in photos/ to their products (--list: which name each needs)
    python manage.py package            Build the compiled code and the submission files
"""
from __future__ import annotations

import argparse
import getpass
import os
import secrets
import shutil
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).absolute().parent
ML_DIR = ROOT / "ml-service"
BACKEND_DIR = ROOT / "backend"
FRONTEND_DIR = ROOT / "frontend"
ENV_FILE = ROOT / ".env"
VENV = ML_DIR / ".venv"
VENV_PYTHON = VENV / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
MVN = shutil.which("mvn.cmd" if os.name == "nt" else "mvn") or shutil.which("mvn")
NODE = shutil.which("node")
PNPM = shutil.which("pnpm.cmd" if os.name == "nt" else "pnpm") or shutil.which("pnpm")
NPM = shutil.which("npm.cmd" if os.name == "nt" else "npm") or shutil.which("npm")
DIST = ROOT / "dist"
JAR = DIST / "nidaam-homesense-api.jar"
STOREFRONT = DIST / "storefront"
SUBMISSION = ROOT / "submission"
PHOTOS = ROOT / "photos"
REPORT_NAME = "Nidaam-HomeSense-eProject-Report"
# Never packaged: secrets, local environments, build output and personal notes. Hidden folders
# (.venv, .git, .next, editor settings) are skipped as well, and README.md is the only Markdown shipped.
EXCLUDED_DIRS = {"target", "logs", "dist", "submission", "study", "__pycache__", "node_modules", "incoming"}
EXCLUDED_FILES = {".env", "tsconfig.tsbuildinfo", "next-env.d.ts"}


def is_excluded(path: Path) -> bool:
    parts = path.relative_to(ROOT).parts
    folders = parts[:-1] if path.is_file() else parts
    if EXCLUDED_DIRS.intersection(folders) or any(part.startswith(".") for part in folders):
        return True
    return path.is_file() and (path.name in EXCLUDED_FILES or path.suffix.lower() == ".zip"
                               or (path.suffix.lower() == ".md" and path.name != "README.md"))


def read_env() -> dict[str, str]:
    values: dict[str, str] = {}
    if ENV_FILE.exists():
        for line in ENV_FILE.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip()
    return values


def ensure_env_file() -> None:
    template = (ROOT / ".env.example").read_text(encoding="utf-8").splitlines()
    if not ENV_FILE.exists():
        output = [line.replace("change-me", secrets.token_urlsafe(32)) if line.endswith("=change-me") else line for line in template]
        ENV_FILE.write_text("\n".join(output) + "\n", encoding="utf-8")
        print("Created .env with freshly generated secrets.")
        return
    # An older .env keeps its values; settings added since then are appended.
    present = read_env()
    missing = [line for line in template if "=" in line and not line.startswith("#") and line.split("=", 1)[0] not in present]
    if missing:
        with ENV_FILE.open("a", encoding="utf-8") as handle:
            handle.write("\n" + "\n".join(line.replace("change-me", secrets.token_urlsafe(32)) for line in missing) + "\n")
        print(f"Added {len(missing)} new setting(s) to .env.")


def child_env() -> dict[str, str]:
    # Real environment variables win, so individual settings can be overridden per run.
    env = {**read_env(), **os.environ, "PYTHONUNBUFFERED": "1", "NEXT_TELEMETRY_DISABLED": "1"}
    env.setdefault("API_URL", f"http://127.0.0.1:{env.get('API_PORT', '8090')}")
    env.setdefault("PHOTOS_DIR", str(PHOTOS))
    return env


def node_tool() -> list[str]:
    if PNPM:
        return [PNPM]
    if NPM:
        return [NPM]
    raise SystemExit("Node.js 22 with pnpm or npm is needed for the storefront. Install it from https://nodejs.org.")


def ensure_venv() -> None:
    # Some scikit-learn files have very long names, and Windows limits full paths to 260 characters.
    if os.name == "nt" and not VENV_PYTHON.exists() and len(str(ROOT)) > 120:
        raise SystemExit(f"This folder's path is too long for Windows ({len(str(ROOT))} characters). "
                         "Move the project somewhere shorter, such as C:\\Nidaam-HomeSense, and run setup again.")
    if VENV_PYTHON.exists() and subprocess.run([str(VENV_PYTHON), "--version"], capture_output=True).returncode != 0:
        print("The Python environment was made on another computer. Rebuilding it...")
        shutil.rmtree(VENV)
    if not VENV_PYTHON.exists():
        print("Creating Python virtual environment...")
        subprocess.run([sys.executable, "-m", "venv", str(VENV)], check=True)
    print("Installing Python dependencies...")
    subprocess.run([str(VENV_PYTHON), "-m", "pip", "install", "--quiet", "--disable-pip-version-check", "-r", "requirements.txt"],
                   cwd=ML_DIR, check=True)


def build_frontend() -> None:
    tool = node_tool()
    print("Installing storefront packages...")
    subprocess.run([*tool, "install"], cwd=FRONTEND_DIR, check=True)
    print("Building the storefront...")
    subprocess.run([*tool, "run", "build"], cwd=FRONTEND_DIR, env=child_env(), check=True)


def frontend_is_stale() -> bool:
    """True when there is no build yet, or a source file changed after the last one."""
    build_id = FRONTEND_DIR / ".next" / "BUILD_ID"
    if not build_id.exists():
        return True
    built_at = build_id.stat().st_mtime
    sources = [*(FRONTEND_DIR / "src").rglob("*"), *(FRONTEND_DIR / "public").rglob("*"),
               *(FRONTEND_DIR / name for name in ("package.json", "next.config.ts", "tsconfig.json"))]
    # Folders count too: deleting a file only changes its folder's timestamp.
    return any(path.exists() and path.stat().st_mtime > built_at for path in sources)


def train() -> None:
    subprocess.run([str(VENV_PYTHON), "-m", "ml.pipeline"], cwd=ML_DIR, env=child_env(), check=True)


def setup(args: argparse.Namespace) -> None:
    ensure_env_file()
    ensure_venv()
    env = child_env()
    env.setdefault("MYSQL_ADMIN_USER", "root")
    if "MYSQL_ADMIN_PASSWORD" not in env:
        env["MYSQL_ADMIN_PASSWORD"] = getpass.getpass(f"MySQL password for '{env['MYSQL_ADMIN_USER']}': ")
    command = [str(VENV_PYTHON), str(ROOT / "scripts" / "provision.py")]
    if args.reset:
        command.append("--reset")
    subprocess.run(command, cwd=ROOT, env=env, check=True)
    photos(argparse.Namespace(list=False))
    train()
    # The compiled package ships a built storefront in dist/, so only a source copy needs building.
    if (FRONTEND_DIR / "package.json").exists():
        build_frontend()
    print("\nSetup complete. Start the system with: python manage.py start")


def port_in_use(port: int) -> bool:
    with socket.socket() as probe:
        probe.settimeout(1)
        return probe.connect_ex(("127.0.0.1", port)) == 0


def wait_for(url: str, process: subprocess.Popen, seconds: int, name: str) -> None:
    deadline = time.time() + seconds
    while time.time() < deadline:
        if process.poll() is not None:
            raise SystemExit(f"{name} stopped during startup; see its log in the logs folder.")
        try:
            with urllib.request.urlopen(url, timeout=2) as response:
                if response.status < 500:
                    return
        except (urllib.error.URLError, TimeoutError, ConnectionError):
            pass
        time.sleep(1)
    raise SystemExit(f"{name} did not become ready within {seconds} seconds.")


def api_launch(compiled: bool) -> tuple[list[str], Path]:
    if compiled or not (BACKEND_DIR / "pom.xml").exists():
        java = shutil.which("java")
        if java is None:
            raise SystemExit("Java is not on PATH. Install JDK 17 or newer.")
        if not JAR.exists():
            raise SystemExit("The compiled API was not found. Run: python manage.py package")
        return [java, "-jar", str(JAR)], DIST
    if MVN is None:
        raise SystemExit("Maven (mvn) is not on PATH. Install it, or run the compiled build with: python manage.py start --compiled")
    return [MVN, "-q", "spring-boot:run"], BACKEND_DIR


def storefront_launch(compiled: bool, env: dict[str, str]) -> tuple[list[str], Path]:
    env["PORT"] = env["WEB_PORT"]
    env["HOSTNAME"] = "127.0.0.1"
    if compiled or not (FRONTEND_DIR / "package.json").exists():
        if NODE is None:
            raise SystemExit("Node.js is not on PATH. Install Node.js 22 from https://nodejs.org.")
        if not (STOREFRONT / "server.js").exists():
            raise SystemExit("The compiled storefront was not found. Run: python manage.py package")
        return [NODE, "server.js"], STOREFRONT
    if frontend_is_stale():
        build_frontend()
    return [*node_tool(), "exec", "next", "start", "--port", env["WEB_PORT"]], FRONTEND_DIR


def stop(processes: list[subprocess.Popen | None]) -> None:
    for process in processes:
        if process is not None and process.poll() is None:
            if os.name == "nt":
                subprocess.run(["taskkill", "/PID", str(process.pid), "/T", "/F"], capture_output=True)
            else:
                process.terminate()


def start(args: argparse.Namespace) -> None:
    if not ENV_FILE.exists():
        raise SystemExit("No .env file found. Run: python manage.py setup")
    env = child_env()
    api_command, api_folder = api_launch(args.compiled)
    web_command, web_folder = storefront_launch(args.compiled, env)
    logs = ROOT / "logs"
    logs.mkdir(exist_ok=True)
    ports = {"ML service": env["ML_SERVICE_PORT"], "API": env["API_PORT"], "Storefront": env["WEB_PORT"]}
    for name, port in ports.items():
        if port_in_use(int(port)):
            raise SystemExit(f"Port {port} ({name}) is already in use. Stop whatever is using it, such as an earlier run, and try again.")

    running: list[subprocess.Popen | None] = []
    try:
        print(f"Starting ML service on http://127.0.0.1:{ports['ML service']} ...")
        ml = subprocess.Popen([str(VENV_PYTHON), "-m", "uvicorn", "app.main:app", "--host", env["ML_SERVICE_HOST"], "--port", ports["ML service"],
                               "--log-level", "warning"], cwd=ML_DIR, env=env, stdout=(logs / "ml-service.log").open("w", encoding="utf-8"),
                              stderr=subprocess.STDOUT)
        running.append(ml)
        wait_for(f"http://127.0.0.1:{ports['ML service']}/health", ml, 60, "ML service")

        print(f"Starting API on http://127.0.0.1:{ports['API']} (a first run from source also compiles it)...")
        api = subprocess.Popen(api_command, cwd=api_folder, env=env, stdout=(logs / "api.log").open("w", encoding="utf-8"), stderr=subprocess.STDOUT)
        running.append(api)
        wait_for(f"http://127.0.0.1:{ports['API']}/api/health", api, 300, "API")

        print(f"Starting storefront on http://localhost:{ports['Storefront']} ...")
        web = subprocess.Popen(web_command, cwd=web_folder, env=env, stdout=(logs / "storefront.log").open("w", encoding="utf-8"),
                               stderr=subprocess.STDOUT)
        running.append(web)
        wait_for(f"http://127.0.0.1:{ports['Storefront']}/login", web, 120, "Storefront")

        print(f"\nNidaam HomeSense is running at http://localhost:{ports['Storefront']}")
        print(f"  Admin:    {env['DEMO_ADMIN_EMAIL']} / {env['DEMO_ADMIN_PASSWORD']}")
        print(f"  Customer: {env['DEMO_CUSTOMER_EMAIL']} / {env['DEMO_CUSTOMER_PASSWORD']}")
        print(f"  API docs: http://127.0.0.1:{ports['API']}/api/docs/ui")
        print("Press Ctrl+C to stop.")
        while all(process.poll() is None for process in running if process):
            time.sleep(1)
        print("A service stopped unexpectedly; see the logs folder.")
    except KeyboardInterrupt:
        print("\nStopping...")
    finally:
        stop(list(reversed(running)))


def test(_: argparse.Namespace) -> None:
    env = child_env()
    subprocess.run([str(VENV_PYTHON), "-m", "pytest", "-q"], cwd=ML_DIR, env=env, check=True)
    if (BACKEND_DIR / "pom.xml").exists():
        if MVN is None:
            raise SystemExit("Maven (mvn) is not on PATH.")
        subprocess.run([MVN, "-q", "test"], cwd=BACKEND_DIR, env=env, check=True)
    else:
        print("Java tests skipped: this copy has the compiled application only. They are in the source package.")
    if (FRONTEND_DIR / "package.json").exists():
        tool = node_tool()
        subprocess.run([*tool, "run", "typecheck"], cwd=FRONTEND_DIR, env=env, check=True)
        subprocess.run([*tool, "run", "lint"], cwd=FRONTEND_DIR, env=env, check=True)


def smoke(_: argparse.Namespace) -> None:
    sys.exit(subprocess.run([str(VENV_PYTHON), str(ROOT / "scripts" / "smoke_test.py")], cwd=ROOT, env=child_env()).returncode)


def packable_files(top: Path):
    """Files under a folder, leaving out secrets, local environments and build output."""
    for path in ([top] if top.is_file() else sorted(top.rglob("*"))):
        if path.is_file() and not is_excluded(path):
            yield path


def photos(args: argparse.Namespace) -> None:
    """Product photos live in photos/ (see photos/README.md); this links them to the products in MongoDB."""
    if not VENV_PYTHON.exists():
        ensure_venv()
    command = [str(VENV_PYTHON), str(ROOT / "scripts" / "photos.py")] + (["--list"] if args.list else [])
    subprocess.run(command, cwd=ROOT, env=child_env(), check=True)


def write_zip(target: Path, folder_name: str, sources: list[Path], built: list[Path] = ()) -> None:
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for source in sources:
            for path in packable_files(source):
                archive.write(path, f"{folder_name}/{path.relative_to(ROOT).as_posix()}")
        # Build output is added as is: it lives in folders that the source package leaves out.
        for top in built:
            for path in ([top] if top.is_file() else sorted(p for p in top.rglob("*") if p.is_file())):
                archive.write(path, f"{folder_name}/{path.relative_to(ROOT).as_posix()}")
    print(f"  {target.relative_to(ROOT)} ({target.stat().st_size / 1_048_576:.1f} MB)")


def package(_: argparse.Namespace) -> None:
    if MVN is None:
        raise SystemExit("Maven (mvn) is not on PATH.")
    print("Compiling the API...")
    subprocess.run([MVN, "-q", "-DskipTests", "package"], cwd=BACKEND_DIR, check=True)
    DIST.mkdir(exist_ok=True)
    shutil.copy2(next((BACKEND_DIR / "target").glob("*.jar")), JAR)

    build_frontend()
    # The standalone server needs its static files and public folder beside it.
    if STOREFRONT.exists():
        shutil.rmtree(STOREFRONT)
    shutil.copytree(FRONTEND_DIR / ".next" / "standalone", STOREFRONT, symlinks=False)
    shutil.copytree(FRONTEND_DIR / ".next" / "static", STOREFRONT / ".next" / "static")
    shutil.copytree(FRONTEND_DIR / "public", STOREFRONT / "public")

    print("Creating submission files...")
    SUBMISSION.mkdir(exist_ok=True)
    source = [p for p in ROOT.iterdir() if not is_excluded(p)]
    write_zip(SUBMISSION / "Nidaam-HomeSense-Source-Code.zip", "Nidaam-HomeSense", source)
    # Python has no compile step, so the compiled package carries the ML service and its trained models.
    runtime = [ROOT / name for name in ("manage.py", ".env.example", "README.md", "database", "scripts", "photos")]
    runtime += [ML_DIR / name for name in ("app", "ml", "models", "requirements.txt")]
    write_zip(SUBMISSION / "Nidaam-HomeSense-Compiled-Application.zip", "Nidaam-HomeSense-Compiled", runtime, [JAR, STOREFRONT])

    for extension in ("docx", "pdf"):
        report = ROOT / "docs" / f"{REPORT_NAME}.{extension}"
        if report.exists():
            shutil.copy2(report, SUBMISSION / report.name)
            print(f"  submission\\{report.name}")
    print("Done. Everything to submit is in the submission folder.")


def main() -> None:
    parser = argparse.ArgumentParser(description="Nidaam HomeSense local tooling")
    commands = parser.add_subparsers(dest="command", required=True)
    setup_parser = commands.add_parser("setup")
    setup_parser.add_argument("--reset", action="store_true", help="Replace existing Nidaam HomeSense databases")
    setup_parser.set_defaults(handler=setup)
    commands.add_parser("train").set_defaults(handler=lambda _: train())
    commands.add_parser("test").set_defaults(handler=test)
    start_parser = commands.add_parser("start")
    start_parser.add_argument("--compiled", action="store_true", help="Run the compiled API and storefront from dist/")
    start_parser.set_defaults(handler=start)
    commands.add_parser("smoke").set_defaults(handler=smoke)
    commands.add_parser("package").set_defaults(handler=package)
    photos_parser = commands.add_parser("photos")
    photos_parser.add_argument("--list", action="store_true", help="write photos/products.csv")
    photos_parser.set_defaults(handler=photos)
    args = parser.parse_args()
    args.handler(args)


if __name__ == "__main__":
    main()
