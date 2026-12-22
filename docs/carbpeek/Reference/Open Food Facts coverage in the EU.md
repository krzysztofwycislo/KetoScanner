---
parent: "[[Reference]]"
order: 1
---
# Open Food Facts coverage in the EU

How many EU products in Open Food Facts have the carbs, fat and protein the rating needs, per country.

Measured from the Open Food Facts Parquet dump on Hugging Face: the whole database on 2026-11-04, the most scanned products on 2026-11-16. "Complete" means carbs, fat and protein per 100 g are present. Accuracy of the values was not checked.

**Whole database:** 2,864,830 products tagged with an EU country, 1,945,540 complete (68%). By country it runs from 28% (Romania) to 91% (Finland).

| Country | Products | Complete | Share |
|---|---:|---:|---:|
| France | 1,294,426 | 905,778 | 70% |
| Spain | 362,672 | 264,413 | 73% |
| Germany | 437,549 | 240,840 | 55% |
| Italy | 273,725 | 219,554 | 80% |
| Belgium | 103,934 | 82,623 | 79% |
| Netherlands | 115,815 | 62,728 | 54% |
| Ireland | 80,169 | 61,537 | 77% |
| Sweden | 28,645 | 25,336 | 88% |
| Poland | 39,598 | 25,334 | 64% |
| Denmark | 23,099 | 19,652 | 85% |
| Finland | 21,468 | 19,517 | 91% |
| Austria | 23,756 | 19,492 | 82% |
| Portugal | 23,811 | 16,009 | 67% |
| Czechia | 21,473 | 15,526 | 72% |
| Romania | 50,159 | 13,832 | 28% |

The other 12 EU countries each have about 12,000 complete products or fewer.

**Most scanned in 2026** (Open Food Facts popularity tags per country). The top 1,000 are 85% to 98% complete in all 27 countries: Italy 98, Germany 98, Spain 98, Portugal 97, Sweden 96, Belgium 96, Netherlands 96, France 96, Austria 95, Finland 95, Luxembourg 93, Ireland 93, Romania 93, Bulgaria 92, Poland 92, Denmark 92, Greece 92, Croatia 91, Lithuania 91, Czechia 90, Hungary 90, Slovenia 89, Estonia 88, Cyprus 88, Latvia 87, Malta 86, Slovakia 85.

The top 10,000 are 73% to 96% complete where the list is nearly full: Germany 95, France 96, Italy 93, Belgium 92, Spain 90, Netherlands 89, Sweden 87, Ireland 86, Portugal 86, Austria 84, Bulgaria 81, Poland 79, Romania 78, Greece 73. The other 13 countries have fewer than 10,000 products on the list, so their figures (80% to 89%) are not comparable.

**Limits**
- Products missing from Open Food Facts never appear, so this is not the share of scans that find a product.
- Popularity reflects Open Food Facts users, not all shoppers. A product can count in several countries.
- Filtering by the last 3 years of changes removed almost nothing, so it says nothing about how fresh the values are.
