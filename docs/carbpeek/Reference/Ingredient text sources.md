---
parent: "[[Reference]]"
order: 5
---
# Ingredient text sources

Which sources may back the short ingredient texts in the app, and how much of the common ingredients each covers.

Researched on 2026-11-24, for the descriptions of 200 to 300 ingredients. Read on the pages and through public interfaces that day. "Measured" means counted by script on the sample below. Not legal advice.

## Answer

No database has ready texts we could show. Write our own short sentences and check every fact against a source. EU law is the best source: it defines additives, sugars, cocoa, honey, juices, milk products, olive oils and flavourings, it says what each class of additive does, and it may be reused commercially.

## The sample

Open Food Facts products of DE, PL, FR, ES and IT, counted with a Python copy of the app's rules. This count has 600 products, 4725 uses and 1138 different ingredients. The 50 most common cover 45% of the uses, 100: 58%, 200: 72%, 300: 79%. Of the first 300, 58 have an E-number as id; 4 are not known to the taxonomy.

## What each source gives

| Source | Covers, of the 300 (measured) | May we reuse it? | Useful for us |
|---|---|---|---|
| EU law, additives: Regulation 231/2012 (consolidated 2026-08-18) | 29 of 58 E-numbers have a written definition. The rest only have a chemical name (for example potassium sorbate) | Yes, see below | What it is. Citric acid: "produced from lemon or pineapple juice, by fermentation of carbohydrate solutions ..." |
| EU law, classes: Regulation 1333/2008, Annex I | 26 classes with one sentence each in the text of 2008 that was read; the UK's current copy has 27 | Yes | What it does, for every additive that has a class |
| EU law, foods: 2001/111 sugars, 2000/36 cocoa, 2001/110 honey, 2001/112 juices, 1308/2013 milk, butter and olive oil, 1334/2008 flavourings, 828/2014 gluten | With the additives above 76 of 300, 32% of the uses. Read by hand from the names; buttermilk and some others are only named there and not defined | Yes | What it is |
| FDA, "Types of Food Ingredients" | Classes with "What They Do" | Yes, public domain unless marked | A second source for what it does. It is US law, so classes can differ |
| US food rules, 21 CFR parts 131, 163, 168, 170, 172, 184 | Definitions of maltodextrin, whey, wheat gluten, malt extract, cocoa mass, yeast extract and more, and for many additives the use ("pH control agent"). Found on 2026-11-24 for batch 2 | US government text | What it is and what it does, where EU law is silent. It is US law, so the EU product can differ |
| Wikidata sentences | 186 of 300, 67% of the uses | Yes, CC0 | Only for checking. Median 34 characters: "chemical compound", "species of plant", "fruit" |
| FoodOn | A text for 129 of the 242 that are not additives; 51 of these are technical notes. Some have the wrong meaning ("A salt is an assembly of cations and anions") | Yes, CC BY 4.0 | Little |
| Open Food Facts taxonomy texts | 122 of 300, 54% of the uses | Database is ODbL with share-alike; whether the taxonomy texts fall under it is not stated | No: long, encyclopedic and unverified, some with health statements |
| Wikipedia | Page for 164 of 300 | CC BY-SA: reworded text must keep the licence | Only to check a fact, never as the text |
| EUFIC | Good explanations, 2006 | No: not commercial, not modified | No |
| FAO, Codex, JECFA | Codex database: page refused to open | FAO: commercial use needs permission | No |
| BZfE (DE) | No ingredient lexicon seen | CC BY-NC-ND by a page summary | No |
| UK government, approved additives and E numbers (2026-06-25) | Which group each E-number stands in; emulsifiers, stabilisers, thickeners and gelling agents share one group, and about 120 stand in a mixed group "Others" | Open Government Licence, with credit | Second source for what it does |
| USDA FoodData Central | No descriptions seen on the start page | CC0 | No |
| EFSA FoodEx2 | Says it describes food items; files, number and licence not found | EFSA: reuse authorised with acknowledgement | Unknown |
| LanguaL, Verbraucherzentrale, FooDB | No licence found, or the page refused to open | Unknown | No |

## Reuse of EU texts

- Decision 2011/833/EU, Article 4: documents "shall be available for reuse: (a) for commercial or non-commercial purposes". Article 6: conditions may be to name the source and not to distort the meaning. It covers documents of the Commission and of the Publications Office.
- The Commission's legal notice: CC BY 4.0, with credit and changes indicated.
- The legal notice of EUR-Lex itself could not be read. The texts above came from the Publications Office (`publications.europa.eu/resource/celex/<number>`).
- The Publications Office also answered with the additive regulation in Polish, German and French (other languages not tried; the content was not compared). So later translations have an official source too.
- We write our own sentences anyway, because legal text is too dry. Facts need a source, not a licence; a copied sentence needs both.

## What is left over

- About 195 of the 300 are everyday foods, or names no law here defines: garlic, sunflower oil, wheat flour, spices, lactic ferments, skimmed milk powder, whey powder, barley malt extract, soya lecithin, spirit vinegar. Nobody asks what garlic is. The ones worth a text are those a shopper can't know. Their sources have to be found one by one, for example a national food authority.
- The 29 E-numbers without a definition are mostly simple salts and sweeteners. What they do is the class; what they are is the chemical name in plain words.
- Open Food Facts has a class for many additives (`additives_classes`), but it says what an additive can do, not what it does in this product. The label often prints the class ("emulsifier: lecithins"); then the app knows it.
- An additive with several classes (citric acid: antioxidant and sequestrant in Open Food Facts, acidity regulator on most labels) needs care.

## Not checked

EFSA's catalogue, national authorities, whether a second person would judge the matches the same way, and other laws (for example water, preserved milk, food enzymes, vitamins).
