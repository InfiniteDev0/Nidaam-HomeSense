"""Create the databases, least-privilege accounts and seed data.

Run through `python manage.py setup`, which supplies the environment.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
from datetime import date, datetime, timezone
from pathlib import Path

import bcrypt
import numpy as np
import pymysql
from pymongo import MongoClient
from pymongo.errors import PyMongoError

ROOT =Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from scripts.seed.behaviour import simulate  # noqa: E402
from scripts.seed.catalog import build_catalogue  # noqa: E402
from scripts.seed.load import choose_demo_customers, promote_demo_customer, seed_mongo, seed_mysql  # noqa: E402

SEED = 20261109
CUSTOMERS = 500
# Simulated shoppers are purchase history for the AI, not accounts, so they get a hash no password matches.
# Only the administrator and the two demo customers can sign in.
NO_LOGIN = "!no-login"
DB_NAME_PATTERN = re.compile(r"^[A-Za-z0-9_]+$")


def env(name: str) -> str:
    value = os.environ.get(name)
    if not value:
        raise SystemExit(f"Missing required setting: {name}")
    return value


def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=10)).decode()


def admin_connection(admin_user: str, admin_password: str, database: str | None = None):
    return pymysql.connect(host=env("MYSQL_HOST"), port=int(env("MYSQL_PORT")), user=admin_user, password=admin_password,
                           database=database, charset="utf8mb4", autocommit=False)


def apply_schema(connection) -> None:
    text = (ROOT / "database" / "mysql" / "01_schema.sql").read_text(encoding="utf-8")
    lines = [line for line in text.splitlines() if not line.strip().startswith("--")]
    # Statements end at a semicolon on the end of a line; comments may contain their own.
    with connection.cursor() as cursor:
        for statement in re.split(r";[ \t]*$", "\n".join(lines), flags=re.MULTILINE):
            if statement.strip():
                cursor.execute(statement)
    connection.commit()


def create_accounts(connection, database: str) -> None:
    grants = {
        (env("MYSQL_APP_USER"), env("MYSQL_APP_PASSWORD")): "SELECT, INSERT, UPDATE, DELETE",
        (env("MYSQL_ML_USER"), env("MYSQL_ML_PASSWORD")): "SELECT",
    }
    with connection.cursor() as cursor:
        for (user, password), privileges in grants.items():
            for host in ("localhost", "127.0.0.1"):
                cursor.execute("CREATE USER IF NOT EXISTS %s@%s IDENTIFIED BY %s", (user, host, password))
                cursor.execute("ALTER USER %s@%s IDENTIFIED BY %s", (user, host, password))
                cursor.execute(f"GRANT {privileges} ON `{database}`.* TO %s@%s", (user, host))
    connection.commit()


def setup_mongo(db) -> None:
    schema_dir = ROOT / "database" / "mongodb" / "schemas"
    indexes = json.loads((ROOT / "database" / "mongodb" / "indexes.json").read_text(encoding="utf-8"))
    for name, definitions in indexes.items():
        validator = json.loads((schema_dir / f"{name}.schema.json").read_text(encoding="utf-8"))
        db.create_collection(name, validator=validator, validationLevel="strict")
        for definition in definitions:
            db[name].create_index(list(definition["keys"].items()), **definition["options"])


def write_dump(admin_user: str, admin_password: str, database: str) -> None:
    executable = shutil.which("mysqldump")
    if executable is None:
        candidates = sorted(Path("C:/Program Files/MySQL").glob("MySQL Server */bin/mysqldump.exe"), reverse=True)
        executable = str(candidates[0]) if candidates else None
    if executable is None:
        print("  mysqldump not found: skipped the SQL dump file.")
        return
    target = ROOT / "database" / "mysql" / "nidaam_homesense_dump.sql"
    command = [executable, "-h", env("MYSQL_HOST"), "-P", env("MYSQL_PORT"), "-u", admin_user,
               "--no-tablespaces", "--single-transaction", "--databases", database, f"--result-file={target}"]
    subprocess.run(command, check=True, env={**os.environ, "MYSQL_PWD": admin_password})
    print(f"  SQL dump written to {target.relative_to(ROOT)} ({target.stat().st_size / 1_048_576:.1f} MB)")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--reset", action="store_true", help="Drop existing Nidaam HomeSense databases first")
    parser.add_argument("--customers", type=int, default=CUSTOMERS)
    args = parser.parse_args()

    admin_user = os.environ.get("MYSQL_ADMIN_USER", "root")
    admin_password = os.environ.get("MYSQL_ADMIN_PASSWORD", "")
    database = env("MYSQL_DATABASE")
    mongo_name = env("MONGODB_DATABASE")
    if not DB_NAME_PATTERN.match(database):
        raise SystemExit("MYSQL_DATABASE may only contain letters, digits and underscores.")

    now = datetime.now(timezone.utc).replace(tzinfo=None, microsecond=0)
    try:
        connection = admin_connection(admin_user, admin_password)
    except pymysql.err.OperationalError as error:
        raise SystemExit(f"Could not sign in to MySQL at {env('MYSQL_HOST')}:{env('MYSQL_PORT')} as '{admin_user}'. "
                         f"Check that MySQL is running and the password is right. ({error.args[1]})") from None
    client = MongoClient(env("MONGODB_URI"), serverSelectionTimeoutMS=5000)
    try:
        client.admin.command("ping")
    except PyMongoError:
        raise SystemExit(f"Could not reach MongoDB at {env('MONGODB_URI')}. Start or restart the MongoDB service, "
                         "or set MONGODB_URI in .env to the right address.") from None

    with connection.cursor() as cursor:
        exists = cursor.execute("SHOW DATABASES LIKE %s", (database,))
    mongo_exists = mongo_name in client.list_database_names()
    if (exists or mongo_exists) and not args.reset:
        raise SystemExit(f"'{database}' already exists. Re-run with --reset to replace only the Nidaam HomeSense databases.")
    if args.reset:
        print(f"Dropping MySQL database '{database}' and MongoDB database '{mongo_name}'.")
        with connection.cursor() as cursor:
            cursor.execute(f"DROP DATABASE IF EXISTS `{database}`")
        connection.commit()
        client.drop_database(mongo_name)

    print("Creating MySQL schema and restricted accounts...")
    apply_schema(connection)
    create_accounts(connection, database)
    connection.close()

    print(f"Simulating {args.customers} customers (about a minute)...")
    rng = np.random.default_rng(SEED)
    products = build_catalogue(rng, now)
    data = simulate(rng, products, now, args.customers, NO_LOGIN)
    loyal, fading = choose_demo_customers(data, now)
    demo_hash = hash_password(env("DEMO_CUSTOMER_PASSWORD"))
    promote_demo_customer(data, loyal, 2, env("DEMO_CUSTOMER_EMAIL"), "Amina Warsame", "Female", date(1991, 3, 14), demo_hash)
    promote_demo_customer(data, fading, fading, "hodan@nidaam.example", "Hodan Abdullahi", "Female", date(1986, 8, 2), demo_hash)
    print(f"  {len(products)} products, {len(data.users)} customers, {len(data.orders)} orders, "
          f"{len(data.reviews)} reviews, {len(data.events)} clickstream events")

    print("Loading MySQL...")
    connection = admin_connection(admin_user, admin_password, database)
    admin_row = {"id": 1, "email": env("DEMO_ADMIN_EMAIL"), "password_hash": hash_password(env("DEMO_ADMIN_PASSWORD")),
                 "full_name": "Store Administrator", "role": "ADMIN", "enabled": 1, "failed_login_attempts": 0,
                 "locked_until": None, "created_at": now, "last_login_at": None}
    seed_mysql(connection, data, admin_row)
    connection.close()

    print("Loading MongoDB...")
    db = client[mongo_name]
    setup_mongo(db)
    seed_mongo(db, products, data)

    write_dump(admin_user, admin_password, database)
    print("Database provisioning complete.")


if __name__ == "__main__":
    main()
