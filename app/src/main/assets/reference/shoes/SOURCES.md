# Children's shoe sizes: sources (INV-13, INV-14)

`sizes.csv` has one row per Continental European (EU) children's shoe size from 16 to 40
(`reference/shoes/ShoeSizes.kt` reads and checks it). Columns:

| Column | Meaning |
|---|---|
| `key` | `shoe_eu<N>`, the value stored in `InventoryLine.sizeKey` and `ShoeSizeRecord.sizeKey` |
| `eu_size` | the EU size, the label the app shows first |
| `uk` | the UK size: children's sizes up to 13.5, then the adult sizes from 1 |
| `us` | the US size: children's sizes with `C` up to 13.5C, then youth sizes with `Y` |
| `length_mm` | the inner length of a shoe of that size in mm: the last length of the EU size, rounded |

Names and labels are not in the file: "EU 24 · UK 7 · US 7.5C" comes from `strings_shoes.xml`.

## EU sizes and the Paris point

An EU size is the length of the last in Paris points, and one Paris point is 2/3 cm (6.67 mm):
"shoe size (Paris points) = 3/2 × last length (cm)". So size *N* has a last of *N* × 2/3 cm, e.g.
EU 24 = 16.0 cm. `length_mm` is that value, rounded to whole millimetres, and the loader checks it.

- Wikipedia, "Shoe size", sections "Paris point" and "Continental Europe":
  <https://en.wikipedia.org/wiki/Shoe_size>

The app takes the last length as the inner length of the shoe. That is a simplification: the inside of
a real shoe can be a few millimetres shorter or longer than its last, depending on the make.

## The growth allowance: 12 mm

A child's shoe has to be longer inside than the foot, both for the foot to roll while walking and for it
to grow. The figure most sources agree on is **at least 12 mm** for a shoe that fits now, up to about
17 mm for a new pair:

- Kinderfüße – Kinderschuhe (the project of Wieland Kinz, Austria): "12 mm sind der
  Mindest-Spielraum", 17 mm as the most for a new shoe. <https://www.kinderfuesse.com/>
- Amt für Gesundheit, Liechtenstein, leaflet "Kinderfüsse": the inside of the shoe must be at least
  12 mm longer than the foot, at most 17 mm for new shoes; a child's foot grows about 1 mm a month.
  <https://www.llv.li/serviceportal2/amtsstellen/amt-fuer-gesundheit/kinderfuesse.pdf>
- taz, 12 December 2009, on the German WMS system (Weiten-Mess-System, run under the Deutsches
  Schuhinstitut): an allowance of 12–17 mm. <https://taz.de/!521160/>
- Wikipedia, "Shoe size": the last is typically 4/3 cm (13 mm) to 5/3 cm (17 mm) longer than the
  foot, i.e. 2 to 2½ Paris points. <https://en.wikipedia.org/wiki/Shoe_size>
- The WMS system itself (sizes in three widths, developed by the Deutsches Schuhinstitut) is described
  by Superfit, without a figure in millimetres: <https://superfit.com/en/guide/wms-system>

We found no page of the Deutsches Schuhinstitut or of WMS that states the 12 mm itself; the figure
comes from the sources above. The app uses **12 mm** (`ShoeSizes.GROWTH_ALLOWANCE_MM`): the shoe size
from a foot length is the smallest size whose inner length is at least the foot length plus 12 mm.
That is the size that fits now; the parents may buy one size larger to have room to grow, which is why
the app shows it as an estimate and lets them set the size they found in the shop (INV-14).

Brand tables of foot length per EU size agree with this rule within a few millimetres: Superfit gives
a foot of 144–149 mm for EU 24 (EU 24 has a last of 160 mm, so 11–16 mm room), Ricosta 144–150 mm.

- Superfit: <https://www.superfit.com/en/guide/how-to-measure-kids-shoe-size/>
- Ricosta (as published by a retailer): <http://www.sport-conrad.com/marken/ricosta/groessentabelle/>

## UK and US equivalents

The UK children's sizes start with size 0 at a last of 4 inches; one size is 1/3 inch (a barleycorn).
Children's sizes go up to 13½, then the adult sizes start again at 1 (Wikipedia, "Shoe size",
"United Kingdom and Ireland"). The US children's sizes are counted the same way from a slightly smaller
zero; in the charts of shops and makers, a US children's size is the UK size plus ½.

Published charts, compared for EU 16, 18, 20 … 40:

| Chart | Where | Notes |
|---|---|---|
| Start-rite | <https://www.startriteshoes.com/conversion-chart> | EU and UK only; foot length per size |
| Clarks (Australia) | <https://clarks.com.au/pages/size-guide> | EU, UK, US and foot length; "approximate only" |
| Nike kids | <https://www.nike.com/sg/size-fit/kids-footwear> | EU, UK, US (C, then Y) and foot length |
| Saucony kids | <https://www.saucony.com/CA/en_CA/content?caid=kids-footwear> | EU, UK, US |
| Blitzresults | <https://www.blitzresults.com/gb/childrens-shoe-sizes/> | "UK sizes are about 0.5 smaller than US sizes" |

How much they differ: the charts agree on most sizes and differ by half a size where they do not. Nike
is half a UK size larger than the others at EU 28, 30 and 32 and half a size smaller at EU 40; Clarks
is half a size smaller at EU 24 (UK 6.5). Every chart that has a US column puts it half a size above
the UK one. Above UK 13, Nike switches to youth sizes (1Y = UK 13.5); Clarks and Saucony write plain
1, 1.5 …, and from UK 4 Clarks uses US = UK + 1, the women's adult rule.

What the app takes:

- **UK:** Start-rite, which pairs every whole EU size with one UK size; Clarks agrees except at EU 24.
  Each value is within a quarter size of the formula of Wikipedia (UK child size ≈ 0.787 × EU − 12,
  adult = child − 13), except EU 18, which comes out at 2.2 (both Start-rite and Clarks say 2.5).
  EU 16 and 17 are not in Start-rite's chart and follow Nike and the formula.
- **US:** UK + ½, as all the charts with a US column have it, with `C` up to 13.5C and `Y` after it as
  Nike writes them, so that a youth size cannot be taken for a toddler's. At EU 32 the app keeps 13.5C
  (Nike: 1Y), to stay with the UK column.

Since makers differ by up to half a size, the UK and US values are shown beside the EU size, never in
its place, and the parents can always set the size they found fits.
