"""Deterministic furniture catalogue for the demo store.

Every product is generated from a fixed random seed, so repeated setups produce
the same SKUs. Each product's photo lives in photos/; PHOTO_MATCH rewrites its
finish, material and description to match. Without a photo, the web app draws
an illustration from `type`, `artMain` and `artAccent`.
"""
from __future__ import annotations

from datetime import datetime, timedelta

import numpy as np

STYLES = ["Modern", "Scandinavian", "Industrial", "Rustic", "Classic", "Coastal"]

COLLECTIONS = {
    "Modern": ["Hargeisa", "Garowe", "Marka"],
    "Scandinavian": ["Borama", "Erigavo", "Sheikh"],
    "Industrial": ["Burao", "Galkayo", "Bosaso"],
    "Rustic": ["Baidoa", "Afgooye", "Jowhar"],
    "Classic": ["Zeila", "Mogadishu", "Merca Court"],
    "Coastal": ["Berbera", "Kismayo", "Eyl"],
}

STYLE_WORDS = {
    "Modern": "clean-lined",
    "Scandinavian": "light and unfussy",
    "Industrial": "steel-framed",
    "Rustic": "hand-finished",
    "Classic": "tailored",
    "Coastal": "breezy",
}

# name, main colour, accent colour (hex without '#')
SOFT_COLOURS = [
    ("Sand", "D8C4A5", "8A6A45"), ("Forest", "4F6146", "A98B5D"), ("Clay", "B2603E", "6E4A32"),
    ("Ink", "39454C", "B79B6B"), ("Oat", "E4D9C5", "9A7B52"), ("Dusk Blue", "5F7C8F", "C2A16F"),
    ("Mustard", "C9962F", "5F4A2F"), ("Rose Clay", "C88B7A", "7D5A44"),
]
WOOD_COLOURS = [
    ("Natural Oak", "C8A06E", "8F6B42"), ("Walnut", "6F4A2F", "C9A877"), ("Ash", "D9C6A3", "A1835C"),
    ("Charcoal", "3F4347", "A68A62"), ("Teak", "A87442", "54402C"), ("White Oak", "DDCCAE", "9C8058"),
]
TEXTILE_COLOURS = [
    ("Terracotta", "B5573A", "E8D7BC"), ("Indigo", "2F4A6D", "D9C7A0"), ("Moss", "66744F", "E2D7BC"),
    ("Ivory", "E9E0CE", "A77F52"), ("Charcoal", "444A4F", "D4BE96"),
]

TAXONOMY = [
    {"_id": "living-room", "name": "Living Room", "sortOrder": 1,
     "blurb": "Sofas, armchairs and low tables for the room everyone ends up in.",
     "types": [{"code": "sofa", "name": "Sofas"}, {"code": "armchair", "name": "Armchairs"},
               {"code": "coffee-table", "name": "Coffee Tables"}, {"code": "tv-unit", "name": "TV Units"}]},
    {"_id": "bedroom", "name": "Bedroom", "sortOrder": 2,
     "blurb": "Beds and storage built around a good night's sleep.",
     "types": [{"code": "bed", "name": "Beds"}, {"code": "wardrobe", "name": "Wardrobes"},
               {"code": "nightstand", "name": "Nightstands"}, {"code": "dresser", "name": "Dressers"}]},
    {"_id": "dining", "name": "Dining", "sortOrder": 3,
     "blurb": "Tables that seat the family and chairs that keep them there.",
     "types": [{"code": "dining-table", "name": "Dining Tables"}, {"code": "dining-chair", "name": "Dining Chairs"},
               {"code": "sideboard", "name": "Sideboards"}]},
    {"_id": "office", "name": "Home Office", "sortOrder": 4,
     "blurb": "Desks, task chairs and shelving for focused work at home.",
     "types": [{"code": "desk", "name": "Desks"}, {"code": "office-chair", "name": "Office Chairs"},
               {"code": "bookcase", "name": "Bookcases"}]},
    {"_id": "outdoor", "name": "Outdoor", "sortOrder": 5,
     "blurb": "Weather-ready seating for rooftops, courtyards and balconies.",
     "types": [{"code": "patio-set", "name": "Patio Sets"}, {"code": "lounger", "name": "Sun Loungers"}]},
    {"_id": "decor", "name": "Lighting & Decor", "sortOrder": 6,
     "blurb": "The lamps, rugs and mirrors that finish a room.",
     "types": [{"code": "floor-lamp", "name": "Floor Lamps"}, {"code": "rug", "name": "Rugs"},
               {"code": "mirror", "name": "Mirrors"}]},
]

# A small shop: one product of each type and two patio sets, so 20 products, three or four per category.
PER_TYPE = {"patio-set": 2}

# type: (SKU prefix, singular, price low, price high, colour family, descriptors, materials)
TYPE_DETAILS = {
    "sofa": ("SOF", "Sofa", 549, 1899, "soft", ["3-Seater", "Low-Arm", "Corner", "2-Seater", "Deep-Seat"],
             ["Bouclé on oak legs", "Linen blend", "Performance velvet", "Recycled weave"]),
    "armchair": ("ARM", "Armchair", 189, 749, "soft", ["Accent", "Wingback", "Reading", "Swivel", "Low"],
                 ["Bouclé on oak legs", "Linen blend", "Performance velvet", "Woven cane and oak"]),
    "coffee-table": ("COF", "Coffee Table", 119, 549, "wood", ["Round", "Nesting", "Slatted", "Lift-Top", "Oval"],
                     ["Solid oak", "Walnut veneer", "Mango wood", "Powder-coated steel and ash"]),
    "tv-unit": ("TVU", "TV Unit", 199, 799, "wood", ["Low", "Slatted", "Floating", "Wide", "Media"],
                ["Solid oak", "Walnut veneer", "Mango wood", "Powder-coated steel and ash"]),
    "bed": ("BED", "Bed Frame", 349, 1499, "wood", ["Platform", "Storage", "Upholstered", "Canopy", "Slatted"],
            ["Solid oak", "Walnut veneer", "Mango wood", "Upholstered headboard on ash"]),
    "wardrobe": ("WAR", "Wardrobe", 399, 1599, "wood", ["2-Door", "3-Door", "Sliding", "Mirrored", "Open"],
                 ["Solid oak", "Walnut veneer", "Ash veneer", "Powder-coated steel and ash"]),
    "nightstand": ("NIG", "Nightstand", 69, 259, "wood", ["1-Drawer", "2-Drawer", "Open-Shelf", "Round", "Floating"],
                   ["Solid oak", "Walnut veneer", "Mango wood", "Rattan and ash"]),
    "dresser": ("DRE", "Dresser", 249, 899, "wood", ["6-Drawer", "4-Drawer", "Tall", "Low", "Bow-Front"],
                ["Solid oak", "Walnut veneer", "Mango wood", "Ash veneer"]),
    "dining-table": ("DIT", "Dining Table", 299, 1399, "wood", ["6-Seat", "Extending", "Round", "8-Seat", "Pedestal"],
                     ["Solid oak", "Walnut veneer", "Mango wood", "Powder-coated steel and ash"]),
    "dining-chair": ("DIC", "Dining Chair", 59, 279, "soft", ["Upholstered", "Spindle", "Cane-Back", "Stacking", "Curved"],
                     ["Solid oak and linen", "Beech and cane", "Powder-coated steel", "Ash and bouclé"]),
    "sideboard": ("SID", "Sideboard", 299, 1099, "wood", ["Slatted", "3-Door", "Low", "Wide", "Tambour"],
                  ["Solid oak", "Walnut veneer", "Mango wood", "Ash veneer"]),
    "desk": ("DES", "Desk", 149, 899, "wood", ["Writing", "Standing", "Corner", "Compact", "Executive"],
             ["Solid oak", "Walnut veneer", "Powder-coated steel and ash", "Bamboo"]),
    "office-chair": ("OFC", "Office Chair", 129, 649, "soft", ["Ergonomic", "Task", "Mesh-Back", "Executive", "Saddle"],
                     ["Mesh and aluminium", "Woven fabric and steel", "Vegan leather and steel", "Wool blend and ash"]),
    "bookcase": ("BOO", "Bookcase", 99, 699, "wood", ["5-Shelf", "Ladder", "Wide", "Cube", "Arched"],
                 ["Solid oak", "Walnut veneer", "Powder-coated steel and ash", "Bamboo"]),
    "patio-set": ("PAT", "Patio Set", 349, 1699, "soft", ["4-Seat", "Bistro", "Corner", "6-Seat", "Conversation"],
                  ["FSC acacia", "All-weather rattan", "Powder-coated aluminium", "Teak and rope"]),
    "lounger": ("LOU", "Sun Lounger", 129, 599, "soft", ["Reclining", "Folding", "Wheeled", "Woven", "Daybed"],
                ["FSC acacia", "All-weather rattan", "Powder-coated aluminium", "Teak and rope"]),
    "floor-lamp": ("LAM", "Floor Lamp", 49, 349, "textile", ["Arc", "Tripod", "Reading", "Linen-Shade", "Globe"],
                   ["Brushed brass", "Matte steel", "Oak and linen", "Rattan"]),
    "rug": ("RUG", "Rug", 79, 799, "textile", ["Hand-Knotted", "Flatweave", "Jute", "Runner", "Geometric"],
            ["Hand-spun wool", "Jute and cotton", "Recycled PET", "Wool and viscose"]),
    "mirror": ("MIR", "Mirror", 49, 389, "wood", ["Arched", "Round", "Full-Length", "Sunburst", "Leaning"],
               ["Brushed brass", "Solid oak frame", "Rattan", "Matte steel"]),
}

# Each product's finish, material and description written to match its photo in photos/.
# Applied after the random draws, so prices and the simulated history stay the same.
# id: (material, colour name, main colour, accent colour, description, spec changes)
PHOTO_MATCH = {
    "NH-SOF-0001": ("Bouclé on walnut legs", "Olive", "6B6B3A", "5A3E2B",
                    "The Zeila 3-Seater Sofa is upholstered in olive bouclé and set on tapered walnut legs. "
                    "Deep cushions and a soft, nubby weave make it the warm centre of a living room.", {}),
    "NH-COF-0001": ("Stone top on solid wood base", "White Stone", "E8E4DC", "4A3628",
                    "A round coffee table with a white stone top on a dark solid-wood base. The heavy top "
                    "shrugs off cups and keys, and the sculpted base gives it presence without bulk.", {}),
    "NH-TVU-0001": ("Oak veneer", "Light Oak", "D2B48C", "9A7650",
                    "A low, wide TV unit in light oak, with drawers for remotes and cables and open shelves "
                    "for consoles and speakers. It keeps the screen at a comfortable height and the clutter out of sight.", {}),
    "NH-ARM-0001": ("Performance velvet on wood legs", "Olive", "6E7041", "6B4A30",
                    "A tailored accent armchair in olive velvet on wooden legs. The performance velvet resists "
                    "spills and wear, so it works as an everyday reading chair as well as a statement piece.", {}),
    "NH-NIG-0001": ("Oak veneer", "Light Oak", "D2B48C", "9A7650",
                    "A compact bedside table in light oak, with one drawer for the small things and an open shelf "
                    "below for books. Its simple lines suit almost any bed.", {}),
    "NH-WAR-0001": ("Oak veneer", "Natural Oak", "C8A06E", "8F6B42",
                    "A two-door wardrobe in natural oak, with hanging space behind the doors and two deep drawers "
                    "underneath for folded clothes.", {"Width": "104 cm", "Shelves or drawers": "4"}),
    "NH-DRE-0001": ("Solid oak", "Light Oak", "D2B48C", "9A7650",
                    "Six handleless drawers in light oak, with finger-pull edges that keep the front clean. Wide "
                    "enough to share, and low enough to double as a dressing table.", {"Shelves or drawers": "6"}),
    "NH-BED-0001": ("Solid wood, teak finish", "Teak", "A87442", "54402C",
                    "A low platform bed in teak-toned wood with a wide panel headboard. The slatted base needs no "
                    "box spring, and the low profile makes a small bedroom feel bigger.", {}),
    "NH-SID-0001": ("Walnut veneer", "Walnut", "6F4A2F", "C9A877",
                    "A walnut sideboard with vertical slatted doors and softly rounded ends. Behind the slats there "
                    "is room for plates, glassware and table linen, and the top takes lamps and serving dishes.", {}),
    "NH-DIC-0001": ("Linen upholstery on walnut legs", "Ivory", "E9E0CE", "6F4A2F",
                    "An upholstered dining chair in ivory fabric with a curved back, on walnut legs. "
                    "Sold individually; the photo shows four together.", {}),
    "NH-DIT-0001": ("Walnut veneer", "Walnut", "6F4A2F", "C9A877",
                    "A six-seat dining table with a walnut top on a slatted pedestal base, so there are no corner "
                    "legs to knock knees on. Chairs are sold separately.", {}),
    "NH-OFC-0001": ("Mesh and aluminium", "Black", "2E2E2E", "8A8A8A",
                    "An ergonomic office chair with a breathable black mesh back, an adjustable headrest and "
                    "flip-up arms that slide under the desk. Built for long working days at home.", {}),
    "NH-BOO-0001": ("Solid oak", "Warm Oak", "B8864F", "7A5530",
                    "A five-shelf bookcase in warm oak, deep enough for large books and sturdy enough for plants "
                    "and ceramics. Its classic proportions suit a study or a living room.", {"Shelves or drawers": "5"}),
    "NH-DES-0001": ("Painted wood", "White", "F2F2EF", "B8B8B0",
                    "A white writing desk with a three-drawer pedestal on one side and open legroom on the other, "
                    "clean and practical for a home office. The chair in the photo is not included.", {}),
    "NH-PAT-0002": ("All-weather rattan and iron", "Natural Rattan", "C8A877", "2E2E2E",
                    "A bistro set for two: a round table on a black iron base and two all-weather rattan chairs. "
                    "Small enough for a balcony, sturdy enough to stay outside all year.",
                    {"Width": "130 cm", "Depth": "70 cm"}),
    "NH-LOU-0001": ("Solid hardwood", "Dark Hardwood", "5A3E2B", "8F6B42",
                    "A reclining sun lounger in dark slatted hardwood. The back sets to several positions and the "
                    "frame folds flat for storage over winter.", {}),
    "NH-PAT-0001": ("Powder-coated aluminium and teak", "Grey", "8C8C88", "A87442",
                    "A four-seat patio set: a loveseat, two armchairs and a coffee table, with grey powder-coated "
                    "aluminium frames, teak armrests and weather-resistant grey cushions.", {}),
    "NH-MIR-0001": ("Matte steel frame", "Black", "2E2E2E", "C8C8C8",
                    "A tall arched floor mirror with a thin black metal frame. Lean it against a wall to see an "
                    "outfit head to toe and bounce light around the room.", {"Width": "60 cm", "Height": "170 cm"}),
    "NH-RUG-0001": ("Hand-spun wool", "Greige", "C9C0B0", "9A8F7E",
                    "A hand-knotted runner in plain greige wool with fringed ends. Soft underfoot and quiet in "
                    "colour, it suits hallways, kitchens and the side of a bed.", {"Width": "80 cm", "Depth": "300 cm"}),
    "NH-LAM-0001": ("Matte steel and linen", "Black", "2E2E2E", "E8DFCC",
                    "An arc floor lamp in black metal with a linen drum shade on a weighted round base. It reaches "
                    "over a sofa or reading chair to put soft light where you need it.", {"Height": "190 cm"}),
}

SEATING = {"sofa", "armchair", "dining-chair", "office-chair", "lounger", "patio-set"}
STORAGE = {"wardrobe", "dresser", "sideboard", "bookcase", "tv-unit", "nightstand"}
TABLES = {"coffee-table", "dining-table", "desk"}


def _dims(rng: np.random.Generator, kind: str) -> dict:
    ranges = {
        "sofa": ((180, 280), (85, 100), (75, 90)), "armchair": ((70, 95), (75, 90), (75, 105)),
        "coffee-table": ((80, 130), (50, 80), (35, 46)), "tv-unit": ((140, 220), (38, 48), (40, 60)),
        "bed": ((160, 200), (205, 220), (90, 125)), "wardrobe": ((100, 220), (55, 62), (190, 225)),
        "nightstand": ((40, 60), (35, 45), (45, 62)), "dresser": ((80, 160), (42, 52), (75, 125)),
        "dining-table": ((140, 240), (85, 100), (74, 77)), "dining-chair": ((44, 55), (48, 58), (78, 92)),
        "sideboard": ((140, 200), (40, 50), (70, 85)), "desk": ((110, 180), (55, 80), (72, 76)),
        "office-chair": ((58, 70), (58, 70), (95, 125)), "bookcase": ((70, 160), (28, 38), (150, 210)),
        "patio-set": ((180, 280), (120, 220), (70, 90)), "lounger": ((60, 80), (190, 205), (30, 90)),
        "floor-lamp": ((30, 60), (30, 60), (145, 190)), "rug": ((160, 300), (230, 400), (1, 3)),
        "mirror": ((50, 100), (3, 6), (60, 190)),
    }
    (w0, w1), (d0, d1), (h0, h1) = ranges[kind]
    return {"Width": f"{int(rng.integers(w0, w1 + 1))} cm", "Depth": f"{int(rng.integers(d0, d1 + 1))} cm",
            "Height": f"{int(rng.integers(h0, h1 + 1))} cm"}


def _specs(rng: np.random.Generator, kind: str, material: str) -> dict:
    specs = _dims(rng, kind)
    specs["Material"] = material
    if kind in SEATING:
        specs["Seat height"] = f"{int(rng.integers(40, 50))} cm"
        specs["Max load"] = f"{int(rng.integers(110, 181))} kg per seat"
    if kind in STORAGE:
        specs["Shelves or drawers"] = str(int(rng.integers(2, 9)))
    if kind in TABLES:
        specs["Top thickness"] = f"{int(rng.integers(18, 41))} mm"
    if kind == "bed":
        specs["Mattress size"] = str(rng.choice(["Queen 160 x 200", "King 180 x 200", "Super king 200 x 200"]))
    if kind == "floor-lamp":
        specs["Bulb"] = "E27, max 40 W LED (not included)"
    specs["Assembly"] = str(rng.choice(["Delivered assembled", "Legs only", "Self-assembly, about 40 min", "Self-assembly, about 90 min"]))
    years = int(rng.choice([1, 2, 3, 5, 10]))
    specs["Warranty"] = f"{years} year{'s' if years != 1 else ''}"
    return specs


MATERIAL_TAGS = {"solid-wood", "eco-friendly", "natural-fibre", "metal-frame"}


def _material_tags(material: str) -> set[str]:
    m = material.lower()
    tags = set()
    if "solid" in m or "fsc" in m or "teak" in m:
        tags.add("solid-wood")
    if "recycled" in m or "bamboo" in m or "fsc" in m or "jute" in m:
        tags.add("eco-friendly")
    if "rattan" in m or "cane" in m:
        tags.add("natural-fibre")
    if "steel" in m or "aluminium" in m or "iron" in m:
        tags.add("metal-frame")
    return tags


def _tags(rng: np.random.Generator, style: str, material: str, kind: str) -> list[str]:
    tags = {style.lower()} | _material_tags(material)
    if kind in STORAGE or kind == "bed":
        tags.add("storage")
    pool = ["small-spaces", "easy-assembly", "pet-friendly", "family-size", "easy-clean"]
    for t in rng.choice(pool, size=int(rng.integers(1, 3)), replace=False):
        tags.add(str(t))
    return sorted(tags)


def _describe(name: str, style: str, material: str, type_name: str, colour: str) -> str:
    kind = type_name if type_name.startswith("TV") else type_name.lower()
    return (f"The {name} is a {STYLE_WORDS[style]} take on {kind}, finished in {colour.lower()}. "
            f"Built with {material.lower()} and made to be lived with, it suits {style} interiors "
            f"and settles in quietly next to pieces you already own.")


def build_catalogue(rng: np.random.Generator, now: datetime) -> list[dict]:
    colour_families = {"soft": SOFT_COLOURS, "wood": WOOD_COLOURS, "textile": TEXTILE_COLOURS}
    category_of = {t["code"]: (c["_id"], c["name"], t["name"]) for c in TAXONOMY for t in c["types"]}
    products = []
    for kind, (prefix, singular, low, high, family, descriptors, materials) in TYPE_DETAILS.items():
        category, category_name, type_name = category_of[kind]
        for i in range(PER_TYPE.get(kind, 1)):
            style = str(rng.choice(STYLES))
            collection = str(rng.choice(COLLECTIONS[style]))
            descriptor = descriptors[i % len(descriptors)]
            material = str(rng.choice(materials))
            palette = colour_families[family]
            colour_name, main, accent = palette[int(rng.integers(len(palette)))]
            name = f"{collection} {descriptor} {singular}"
            # A premium multiplier ties price to material and style without making it deterministic.
            premium = 1.0 + (0.18 if "solid" in material.lower() or "teak" in material.lower() else 0.0) \
                + (0.12 if style == "Classic" else 0.0) + float(rng.normal(0, 0.08))
            position = float(rng.beta(2.0, 2.6))
            price = max(low, min(high, (low + (high - low) * position) * premium))
            price = float(int(round(price / 10.0)) * 10 - 1)
            created = now - timedelta(days=int(rng.integers(60, 800)))
            products.append({
                "_id": f"NH-{prefix}-{i + 1:04d}",
                "name": name,
                "category": category,
                "categoryName": category_name,
                "type": kind,
                "typeName": type_name,
                "style": style,
                "collection": collection,
                "material": material,
                "colorName": colour_name,
                "artMain": main,
                "artAccent": accent,
                "description": _describe(name, style, material, type_name, colour_name),
                "tags": _tags(rng, style, material, kind),
                "price": price,
                "stock": int(rng.choice([0, 2, 3, 4, 6, 9, 12, 18, 25, 40],
                                        p=[0.04, 0.06, 0.08, 0.1, 0.14, 0.16, 0.16, 0.12, 0.08, 0.06])),
                "lowStockThreshold": 5,
                "specs": _specs(rng, kind, material),
                "ratingAvg": 0.0,
                "ratingCount": 0,
                "soldCount": 0,
                "active": True,
                "createdAt": created,
                "updatedAt": created,
                # Hidden from the store; used only by the behaviour simulation.
                "_quality": float(np.clip(rng.normal(0.62, 0.18), 0.05, 0.98)),
            })
    for product in products:
        match_photo(product)
    return products


def match_photo(product: dict) -> None:
    """Rewrite a product's finish, material and description to match its photo (see PHOTO_MATCH)."""
    if product["_id"] not in PHOTO_MATCH:
        return
    material, colour, main, accent, description, spec_changes = PHOTO_MATCH[product["_id"]]
    product.update(material=material, colorName=colour, artMain=main, artAccent=accent, description=description)
    product["specs"] = {**product["specs"], "Material": material, **spec_changes}
    product["tags"] = sorted((set(product["tags"]) - MATERIAL_TAGS) | _material_tags(material))
