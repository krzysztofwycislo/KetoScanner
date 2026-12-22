---
parent: "[[Reference]]"
order: 2
---
# Open Food Facts exports

What the Open Food Facts export files really contain: their size, format and fields, as the server's import reads them.

Checked on 2026-11-26, for the full import, with HEAD requests, range downloads of the first megabytes, three single API reads, Open Food Facts' data page (https://world.openfoodfacts.org/data) and its server source on GitHub (`lib/ProductOpener/Products.pm`, `lib/ProductOpener/Images.pm`, `taxonomies/countries.txt`). No full file was downloaded.

## Files

| File | URL | Size (compressed) | Last-Modified | Notes |
|---|---|---:|---|---|
| Full JSONL export | `https://static.openfoodfacts.org/data/openfoodfacts-products.jsonl.gz` | 13,814,318,875 bytes (12.9 GiB) | Thu, 26 Nov 2026 05:41:49 GMT | 302 redirect to `https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/openfoodfacts-products.jsonl.gz`; S3 answers `Accept-Ranges: bytes`, `Content-Type: application/gzip`, an `ETag` |
| CSV export | `https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz` | 1,543,434,827 bytes | Mon, 23 Nov 2026 10:14:57 GMT | Same S3 redirect; three days old although the page says "nightly"; other field names than the API |
| Daily change files, list | `https://static.openfoodfacts.org/data/delta/index.txt` | 689 bytes | 26 Nov 2026 06:43:52 GMT | No redirect; 13 lines that day, newest first |
| Daily change file | `https://static.openfoodfacts.org/data/delta/openfoodfacts_products_<first>_<last>.json.gz` | 22 MB to 34 MB each | written about 06:40 UTC daily | Names carry UNIX seconds of the first and last change (1795588819 = 2026-11-25 06:40:19 UTC, 1795675416 = 2026-11-26 06:43:36 UTC) |

Open Food Facts' data page, verbatim points: exports are "generated nightly"; the JSONL "represents the same data as the MongoDB export. The file is compressed with gzip"; "Daily delta exports are provided for the previous 14 days"; files can be applied "in alphabetical order"; "the delta files cannot tell you about deleted products. To remove deleted products from your database, you will need to import the full MongoDB dump." Licence: database ODbL, contents DbCL, images CC BY-SA.

## Format, confirmed on samples

- JSONL: one product document per line, gzip, UTF-8. The first 4 MB compressed gave 1,105 complete lines, about 24 KB each uncompressed (largest 62 KB), so the compression ratio is about 6.3 and the whole file is about 85 GB uncompressed. Never decompress it to disk.
- Daily change files: the same one-document-per-line shape and gzip (the `.json.gz` name notwithstanding). The first 1 MB gave 329 complete lines of about 22 KB. A 34 MB file is therefore about 10,000 changed products.
- The file starts with codes beginning `0000...` and ascending; whether it is sorted throughout is not verified.

## Fields, confirmed (sample: 1,106 JSONL lines and 330 change-file lines)

| Field | Type seen | Notes |
|---|---|---|
| `code`, `_id` | string, always equal | lengths 8, 13 and 14 seen; not normalised (leading zeros as entered) |
| `product_name`, `brands`, `ingredients_text`, `lang`, `lc` | string | `lang` present on every line |
| `categories_tags`, `countries_tags` | list of strings | country tags are `en:<english name>`, for example `en:france`, `en:czech-republic` |
| `nutriscore_grade` | string | also `unknown`, `not-applicable` |
| `nova_group` | **number** (the API mapping models it as a string) | |
| `serving_quantity` | **number, string or null** (481 float, 297 string, 112 int, 6 null in one sample) | |
| `ingredients[].percent` | **number** | `ingredients[].is_in_taxonomy` is a number, `id` and `text` strings |
| `last_modified_t` | number (UNIX seconds), on every line | `last_updated_t` is sometimes a float |
| `product_type` | `food` on every sampled line | other values (beauty, petfood, product) not seen |
| `obsolete` | empty string on the lines that have it | a set value is not seen |
| `image_url` | **absent from the export** | the API computes it |
| `images` | object, two shapes | new: `images.selected.front.<lc>.rev` (rev a string or a number); old: `images.front_<lc>.rev` at the top of `images` |
| `nutriments` | object | **empty or absent on products already moved to Open Food Facts' new nutrition data** |
| `nutrition.aggregated_set` | object | `per` (`100g`, `100ml`, rarely missing), `preparation` (`as_sold`), `nutrients.<name>.{value, unit, source, modifier}` |

### The new nutrition data (most important finding)
- In the JSONL sample, 703 lines have a filled `nutriments` and 349 have `nutrition` instead; no line has both. In the change-file sample, every one of the 330 lines has an empty `nutriments` and 328 have `nutrition`. So most products edited recently carry their values only in `nutrition.aggregated_set`.
- The API v2 still returns the old flat `nutriments` (`carbohydrates_100g`, `..._serving` and so on), computed from the new data: checked on 5410041066005, whose export line has `nutriments: {}`. Per serving values in that answer equal per 100 g times `serving_quantity` / 100 (serving 100 g; energy-kJ rounded 2073 to 2070, so the API rounds; its rounding rule is not verified).
- Names in `aggregated_set.nutrients`: `energy-kcal`, `fat`, `saturated-fat`, `carbohydrates`, `sugars`, `fiber`, `proteins`, `salt` (also `energy`, `energy-kj`, `sodium`, `added-sugars`, `nova-group`, `fruits-vegetables-...`). Units seen for these: `kcal` for energy-kcal, `g` for the rest, no other unit.
- `source` values: `packaging` (4,057), `estimate` (74), `manufacturer` (21). Estimates appear for carbohydrates, fat, proteins, fibre, sugars, saturated fat, salt and energy, marked `modifier: "~"`. The API's flat `nutriments` includes estimates (seen: `added-sugars` 0 with modifier `~`).

## Image URL rule, confirmed
- URL: `https://images.openfoodfacts.org/images/products/<path>/front_<lc>.<rev>.400.jpg`.
- `<path>` (from `split_code` in `Products.pm`): remove leading zeros, left-pad with zeros to 13 digits, split as 3/3/3/rest. Checked against the API for 0000101209159, 0000140323687 (old image shape) and the 8-digit 00001373 (path `000/000/000/1373`).
- Language (from `get_image_in_best_language` in `Images.pm`): the requested language, then the product's `lang` (else `lc`), then `en`, then any other in alphabetical order. The live lookup requests `lc=pl`. The current OFF code reads only `images.selected`; the API also answered for a product that has only the old shape in the export.

## EU country tags, confirmed in the taxonomy
`en:austria`, `en:belgium`, `en:bulgaria`, `en:croatia`, `en:cyprus`, `en:czech-republic`, `en:denmark`, `en:estonia`, `en:finland`, `en:france`, `en:germany`, `en:greece`, `en:hungary`, `en:ireland`, `en:italy`, `en:latvia`, `en:lithuania`, `en:luxembourg`, `en:malta`, `en:netherlands`, `en:poland`, `en:portugal`, `en:romania`, `en:slovakia`, `en:slovenia`, `en:spain`, `en:sweden`, and `en:european-union` (exists as "European Union"). Overseas regions such as `en:guadeloupe` have their own tags. `en:world` exists.

## Still unverified
- Number of lines in the full file (estimate 3.5 to 4 million), and the EU share of it. The first lines are mostly US products and are not representative.
- How many EU products end up with carbs, fat and protein once the new nutrition data is read (the 2026-11-04 audit numbers came from the Parquet file).
- Whether the file is sorted by code throughout; whether non-food product types or obsolete products appear in it.
- Whether a download that spans the nightly rewrite of the S3 object (about 05:40 UTC) keeps reading the old object.
- The exact rounding the API applies to computed per serving values, and whether the API's `product_name` changes with `lc`.
- The structure of `nutrition` when `per` is `serving` or `preparation` is `prepared` (not seen in `aggregated_set`).
