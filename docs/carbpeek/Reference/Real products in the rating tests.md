---
parent: "[[Reference]]"
order: 4
---
# Real products in the rating tests

The rating tests use real EU products from Open Food Facts, not invented values. All rows pass since 2026-11-16, and an expected rating changes only with the owner's OK.

The "intended failures" below are history.

## real-products.json: real Open Food Facts values

Done 2026-11-12, so the tests check the values the app really works on.

## What changed
- Every generic row now uses a real EU product from the Open Food Facts dump of 2026-11-12: the most-scanned product
  in the matching category, with nutrient checks so the match is the right kind of product (e.g. Greek yoghurt fat ≥ 8 g).
  Names are "Generic name (Brand)". Barcodes and OFF product names: `real-products-sources.json`.
- 219 rows: 194 converted, 24 basket rows, and Coca-Cola / Coke Zero kept once as "(can)".
- Dropped: Cooked pasta, Cucumber, Black coffee, Greek salad (no packaged product a shopper would scan or no clear match),
  generic UHT milk (same product as the Łaciate basket row), and the duplicate Coca-Cola rows from the basket.
- Expected ratings: where the engine's rating on the real values is right, it was taken as expected (30 rows changed this
  way, e.g. cashews, Jack Link's jerky with 18 g sugar, ready meals with rice). Where it is wrong, the coach rating stays
  and the test fails on purpose (21 rows below).
- Fixture tests renamed: Hummus → Hummus (Labeyrie) (keto now GOOD), White bread → Jason's Sourdough, Coca-Cola (can),
  Chicken breast (Fleury Michon), milk test → Mleko świeże 2% (Piątnica) with 250 ml serving.

## Intended failures (21 rows, 32 ratings), by cause
1. **Hard cut-offs** (one gram over a limit drops a whole level): Low-carb protein bread 10.6 g (strict), Pesto 11 g
   (strict), Protein nut bar 20.7 g (keto), Protein pudding 10.4 g per serving, Roasted peanuts sugars 5.3 g (low carb),
   Almond flour sugars 6.9 g, Edamame pasta sugars 10.1 g.
2. **Light-carbs cap trusts tiny OFF servings**: Chicken nuggets (22 g = one nugget) and Fish fingers (30 g = one finger)
   become NEUTRAL in keto; Oat drink (100 ml serving) and Lipton iced tea (4.3 g sugar per 100 ml, 14 g per can) too.
3. **Serving = whole pack under 500 g**: Whipping cream (180 g), Tzatziki (200 g) drop to NEUTRAL in strict keto.
4. **Vegetables and fruit judged by energy share**: Red pepper, Onion, Tomato passata, Strawberries, Canned sweetcorn.
   Low-calorie produce is always mostly carbs, so the share rule makes them NOT_ADVISED even in low carb.
5. **US-style carbs including fibre**: Driscoll's raspberries and blackberries (9.5 g with 4.7 g fibre; net about 5 g).
6. **The 4 g gate**: Kefir 3.8 g skips the share rule and is GOOD, while milk at 4.7 g is NEUTRAL.

## Re-running the match
The dump (1.5 GB) and scripts are in the session scratchpad (`offdump/`, `match_dump.py`, `find_by_category.py`).
