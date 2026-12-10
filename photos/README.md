# Product photos

Every product has a drawn illustration. A photo, when there is one, takes its place in the store.
This folder holds the photos, and it travels with the project, so they survive a database rebuild.

## Adding many at once

1. Run `python manage.py photos --list`. It writes `products.csv` here, listing every product's id and name.
2. Save each photo here, named after the product id:
   - `NH-SOF-0001.jpg` is the cover;
   - `NH-SOF-0001-2.jpg`, `NH-SOF-0001-3.jpg` and so on are extra photos (up to 6 per product).
3. Run `python manage.py photos`. It links the files to their products; the store shows them straight away.

You don't need photos for every product: products without one keep their illustration. Setup runs step 3
by itself, so a fresh install picks the photos up too.

## Adding one at a time

Admin → Inventory → **Edit** a product → **Photos**: upload, make a photo the cover, or remove it.
Uploaded photos are saved here as well, as `NH-SOF-0001-<random>.jpg`.

JPG, PNG or WebP, up to 6 MB each. Use photos you own or are free to use.
