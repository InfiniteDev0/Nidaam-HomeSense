"""Link the files in the photos folder to their products. Run through `python manage.py photos`.

A file belongs to the product whose id starts its name:
    NH-SOF-0001.jpg            the cover
    NH-SOF-0001-2.jpg          further photos, in number order
    NH-SOF-0001-3fa9c1d0.png   a photo uploaded on the admin page
Each product's photo list is rebuilt from the folder, so this is safe to run any number of times,
and setup runs it after rebuilding the database. `--list` writes photos/products.csv: every product
id with its name, to see which file name each product needs.
"""
from __future__ import annotations

import argparse
import csv
import os
import re
from pathlib import Path

from pymongo import MongoClient

ROOT = Path(__file__).resolve().parents[1]
FOLDER = Path(os.environ.get("PHOTOS_DIR", ROOT / "photos"))
KINDS = {".jpg", ".jpeg", ".png", ".webp"}
MAX_PER_PRODUCT = 6
NAME = re.compile(r"^(?P<id>[A-Z]{2}-[A-Z]{3}-\d{4})(?:-(?P<tail>[0-9a-z]+))?$")


def sort_key(path: Path) -> tuple[int, int, str]:
    """Cover first, then numbered photos, then uploaded ones by name."""
    tail = NAME.match(path.stem).group("tail")
    if tail is None:
        return (0, 0, "")
    return (1, int(tail), "") if tail.isdigit() else (2, 0, tail)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--list", action="store_true", help="write photos/products.csv with every product id and name")
    args = parser.parse_args()

    db = MongoClient(os.environ.get("MONGODB_URI", "mongodb://127.0.0.1:27017"),
                     serverSelectionTimeoutMS=5000)[os.environ.get("MONGODB_DATABASE", "nidaam_homesense")]
    products = {p["_id"]: p for p in db.products.find({}, {"name": 1, "categoryName": 1, "photos": 1})}
    FOLDER.mkdir(exist_ok=True)

    if args.list:
        target = FOLDER / "products.csv"
        with target.open("w", newline="", encoding="utf-8") as out:
            writer = csv.writer(out)
            writer.writerow(["file name", "product", "category"])
            for pid in sorted(products):
                writer.writerow([f"{pid}.jpg", products[pid]["name"], products[pid].get("categoryName", "")])
        print(f"Wrote {target.relative_to(ROOT)}: {len(products)} products.")
        return

    found: dict[str, list[Path]] = {}
    for path in FOLDER.iterdir():
        match = NAME.match(path.stem)
        if path.suffix.lower() not in KINDS or not match:
            continue
        if match.group("id") not in products:
            print(f"  skipped {path.name}: no product {match.group('id')}")
            continue
        found.setdefault(match.group("id"), []).append(path)

    changed = 0
    for pid, product in products.items():
        names = [p.name for p in sorted(found.get(pid, []), key=sort_key)][:MAX_PER_PRODUCT]
        if names != (product.get("photos") or []):
            db.products.update_one({"_id": pid}, {"$set": {"photos": names}})
            changed += 1
    with_photos = sum(1 for pid in products if found.get(pid))
    print(f"Photos: {with_photos} of {len(products)} products have at least one ({changed} updated).")


if __name__ == "__main__":
    main()
