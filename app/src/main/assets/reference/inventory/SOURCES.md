# Inventory catalogue: sources

Everything here was read on 2026-12-18. Only facts (item types, counts, ages) were taken, in our own
wording; no source's text or list is reproduced.

## Files

- `categories.csv`: the built-in categories of `work_plan.md` B10.
- `categories.csv` and `catalogue.csv` hold shoes too (kind `SHOES`, keys `shoes.…`); their
  `size_from`/`size_to` are keys of `../shoes/sizes.csv`.
- `catalogue.csv`: the items. `features` and `seasons` are lists separated by `;`.
  `size_from`/`size_to` are keys of `../sizes/slots.csv` (clothing only), `age_from_months` (included)
  and `age_to_months` (not included) are for essentials, empty = no limit. An essentials item without
  its own `illustration` shows its category's.
- `suggested.csv`: suggested "want" counts. A `YEAR_ROUND` row also serves the seasons that have no
  row of their own for the size. Essentials rows have no size and no season.
- Names are not here but in `res/values/strings_catalogue.xml`, found by the key.

## Suggested counts

**Rule.** A count is given only if a health service or a public authority states it, or if two
independent sources agree on it. For newborns the health services come first; otherwise the lowest
number the sources have in common is used, because it is a starting point that parents change. Where
the sources contradict each other or only one shop names a number, there is no row and the parent
starts at 0.

### Sources used

| Short name | Source |
|---|---|
| NHS | NHS (UK), what you'll need for your baby: https://www.nhs.uk/baby/caring-for-a-newborn/what-you-will-need-for-your-baby/ |
| Best Start | NHS Best Start in Life, what to buy for your newborn baby: https://www.nhs.uk/best-start-in-life/pregnancy/preparing-for-labour-and-birth/what-to-buy-for-your-newborn-baby/ |
| NHS Wales | NHS 111 Wales, newborn essentials: https://111.wales.nhs.uk/livewell/pregnancy/newbornessentialswhatyouneed/ |
| HSE | Irish health service, hospital bag: https://www.hse.ie/pregnancy-birth/labour/preparing/hospital-bag/ |
| NCT | NCT (UK parents' charity), bottles and teats: https://www.nct.org.uk/baby-toddler/feeding/practical-tips/what-bottles-and-teats-do-you-need-for-babies |
| ÖKO-TEST | German consumer magazine, first equipment checklist: https://www.oekotest.de/kinder-familie/Checkliste-Baby-Erstausstattung-Was-Sie-brauchen-und-worauf-Sie-verzichten-koennen_11235_1.html |
| C&A list | C&A Switzerland, first equipment, with lists for summer and winter babies: https://www.c-and-a.com/ch/de/shop/baby-erstausstattung-ch |
| C&A guide | C&A, how many newborn clothes: https://www.c-and-a.com/eu/en/shop/how-many-newborn-clothes-do-i-need |
| familie.de | German parents' magazine, first equipment: https://www.familie.de/schwangerschaft/erstausstattung/ |
| Babylist | US gift registry, how many baby clothes: https://www.babylist.com/articles/5/how-many-baby-clothes-do-i-need |
| Koochiching | Koochiching County (Minnesota), foster parent guide, July 2025, minimum clothing standard for children under 1, 1–11 and 12–18 years: https://www.koochiching.gov/DocumentCenter/View/3112/Foster-Care-Manual |
| Maryland | Maryland Department of Human Services, policy SSA/CW 19-16 (2019), minimum clothing guidelines: https://dhs.maryland.gov/documents/SSA%20Policy%20Directives/Child%20Welfare/SSA%2019-16%20CW%20Guidelines-for-Foster-Care-Board-Rate-and-Expenditures-1.pdf |
| Firefly | Firefly (Indiana child welfare agency), minimum wardrobe for 0–24 months, 2–5, 6–12 and 13–18 years: https://fireflyin.org/wp-content/uploads/2022/12/clothingstandard_pdf-1.pdf |

The three US lists are what a child in care must have **at least**. They are the only official
numbers found for children past the first months.

### Newborn sizes (`eu56` to `eu62`)

The lists speak of the first weeks; ÖKO-TEST and familie.de name sizes 56 and 62.

| Item | Count | Based on |
|---|---|---|
| Sleepsuit (footed) | 6 | NHS 6, Best Start at least 6, NHS Wales 6, HSE 6, C&A guide 5–6 (Babylist 4) |
| Bodysuit (short-sleeved) | 6 | NHS 6, Best Start 4–6, HSE 6, ÖKO-TEST 6, both C&A pages 6 or 5–6 (NHS Wales 4, Babylist 7). "Vests" in the UK lists. |
| Bodysuit (short-sleeved), summer | 3 | C&A list 3–6, familie.de 2–3, both beside long-sleeved ones |
| Bodysuit (long-sleeved), winter | 5 | C&A list 5–6, familie.de 4–5 |
| Dungaree romper | 5 | C&A list 5–6 (*Strampler*), ÖKO-TEST 5–6 (familie.de 2–3) |
| Baby cardigan | 2 | NHS, Best Start and NHS Wales 2 |
| Long-sleeved top, winter | 6 | ÖKO-TEST 6, C&A list and guide 5–6, familie.de 5–6 |
| Pramsuit, winter | 1 | C&A list 1, familie.de 1 |
| Socks (pairs) | 5 | C&A guide 4–6, Babylist 5 (familie.de 2–3 warm pairs, Firefly 8) |
| Newborn hat | 2 | C&A list 2, C&A guide 2–3, familie.de 1–2, Babylist 2 |

`eu50` has no counts: C&A advises keeping that size to a minimum without giving a number.

### Larger sizes

Age bands were turned into sizes through `slots.csv` (under 1 year = up to `eu80`, from 1 year =
`eu86`).

| Item | Sizes | Count | Based on |
|---|---|---|---|
| Bodysuit (short-sleeved) | 68–80 | 7 | Koochiching 7 bodysuits or T-shirts (under 1 year), Firefly 8 |
| T-shirt, summer | 86–176 | 5 | Koochiching 5 tops, Maryland 6 shirts |
| Long-sleeved top, winter | 86–176 | 5 | the same numbers: the lists do not separate sleeve lengths |
| Trousers | 86–176 | 5 | Koochiching 5 trousers or shorts, Maryland 5 |
| Jumper, winter | 86–176 | 2 | Koochiching 2 sweatshirts or jumpers, Firefly 2 |
| Pyjamas (long) | 86–176 | 2 | Koochiching, Maryland 2, Firefly 2 (4 up to 24 months) |
| Underpants | 92–176 | 7 | Koochiching 7, Maryland and Firefly 8 |
| Socks (pairs) | 86–176 | 7 | Koochiching 7, Maryland 8, Firefly 7–8 |
| Light jacket | 86–176 | 1 | Maryland, Firefly 1 |
| Winter jacket, winter | 68–176 | 1 | Koochiching, Maryland, Firefly 1 |
| Snow trousers, winter | 86–176 | 1 | Koochiching, for winter |
| Beanie, winter | 56–176 | 1 | Koochiching, Maryland, Firefly 1; C&A list 1–2 for babies |
| Mittens, winter | 56–128 | 1 | Koochiching, Firefly 1; C&A list 1 pair for babies |
| Gloves, winter | 98–176 | 1 | Maryland, Firefly 1 |
| Scarf, winter | 86–176 | 1 | Koochiching; Firefly "hat/scarf" 1 for teenagers |
| Sun hat, summer | 56–92 | 1 | C&A list 1, Firefly 1 hat up to 24 months |
| Swimsuit, swim shorts, summer | 98–176 | 1 | Maryland, Firefly 1 (from 2 years) |

### Essentials

| Item | Count | Based on |
|---|---|---|
| Sleeping bags | 2 | Best Start 2, C&A 2, ÖKO-TEST 2, familie.de 2 |
| Fitted sheets | 4 | NHS, Best Start and NHS Wales at least 4 (C&A list 2–3) |
| Blankets | 2 | HSE 2 cellular blankets |
| Hooded towels | 2 | C&A list 2–3, familie.de 1–2 |
| Bibs | 6 | HSE 6 |
| Baby bottles, teats | 6 | NCT 4–6, ÖKO-TEST 6, C&A list 5–6, for babies fed only by bottle. A breastfed baby needs fewer (ÖKO-TEST 2–3). |
| Bathrobe | 1 | Maryland 1 |

### Left without a count on purpose

- **Contradicting sources:** washcloths (5–6 or 2–3), baby trousers (6 or 2), tights (2 to 4 or more),
  shorts (Firefly 4; Koochiching counts them with the trousers), dresses.
- **One shop or one author only:** waterproof mattress protectors, wrap bodysuits, swaddles,
  summer long-sleeved bodysuits.
- **Pyjamas for newborns:** C&A and familie.de name them, but for the health services the sleepsuits
  are the nightwear, so both together would count twice.
- **Sizes 68 to 80** for everything not listed: only Firefly covers them.

### Read but not used

- Stay at Home Mum, Pulling Curls and Kidpik (blogs): wide ranges from personal experience, and the
  last two give largely the same numbers.
  https://stayathomemum.com.au/lifestyle/home/how-many-clothes-do-kids-need/,
  https://www.pullingcurls.com/how-many-clothes-do-children-really-need/,
  https://kidpik.com/blog/how-many-clothes-should-a-kid-have
- Youth In Progress (New York), a suggested list for ages 12 to 20 only, from 2006:
  https://youthinprogress.org/sites/default/assets/File/WEB_NTK_clothing.pdf
- M&S and CHOICE (Australia): only an automatic summary of the pages could be read.
- Not readable: Tommy's, Liverpool Women's Hospital, Norfolk County Council, raisingchildren.net.au,
  dm, Rossmann, Otto.

## Items and names

The list starts from the user's notes (sections 3 to 6 of `new_plan.md`) and the draft in B10, and
adds further garments and items named in the sources above, plus common ones. Names are British English;
the other names (`catalogue_aka_…`) hold American, technical and a few German or Swiss words parents may
search for.

- **Two cardigans:** the notes and B10 want cardigans suggested for older babies and children, while the
  NHS lists two for newborns. So there is a "Baby cardigan (matinée jacket)" for 50 to 68 and a
  "Cardigan" from 74 on.
- **Dungaree romper** is the German and Swiss *Strampler*, which has no common English name.
- **Footwear** was left out at first (Part F), except knitted booties. Since WP-11.5 shoes are a kind of
  their own (INV-12), see "Shoes" below.
- **Cot bumpers** are left out: the NHS advises against them (NHS page above).

## Size ranges, seasons and ages

They only decide what is suggested first; "show all" offers everything (INV-03).

- **Clothing size ranges and seasons are our own judgement** of when a garment is typical, not taken
  from a source.
- **Essentials ages with a source:**
  - Duvets, pillows (and so bedding sets) from 12 months: not safe before one year (NHS page above).
  - Cups, weaning bibs, high chair, plates and cutlery from 6 months, when solid food and cups start:
    https://www.nhs.uk/baby/weaning-and-feeding/babys-first-solid-foods/
  - Bottles and what belongs to them up to 12 months:
    https://www.nhs.uk/baby/weaning-and-feeding/drinks-and-cups-for-babies-and-young-children/
  - Stroller from about 6 months: the NHS ties it to sitting alone, and before that to a fully
    reclining seat (NHS page above).
  - Infant car seat to 18 months, booster seat from 4 to 12 years:
    https://www.bfu.ch/de/ratgeber/kindersitz (Switzerland). The child car seat between them starts at
    15 months, the earliest age for facing forward: https://www.gov.uk/child-car-seats-the-rules
  - Toothbrush and toothpaste start with the first teeth; 6 months is an approximation:
    https://www.nhs.uk/baby/babys-development/teething/looking-after-your-babys-teeth/
- **All other ages are our own judgement.** They are no safety advice; what the manufacturer states
  always comes first.

## Shoes (WP-11.5, INV-12)

Read on 2026-12-21. The shoe sizes and their sources are in `../shoes/SOURCES.md`.

- **Categories and items** are the kinds of children's shoes that shops and makers sell under their
  own names: pram shoes (soft-soled crawling shoes), first walking shoes, everyday shoes, trainers,
  sandals, ankle boots for spring and autumn, lined winter boots, wellies, hiking boots, slippers,
  indoor shoes for nursery or school, gym shoes, football boots, water shoes and ballet or gymnastics
  shoes. Examples of such ranges: Superfit (<https://www.superfit.com/en/>), Ricosta
  (<https://www.ricosta.de/>), Start-rite (<https://www.startriteshoes.com/>) and Clarks
  (<https://www.clarks.com/>). Names are British English; the other names add American and German words.
- **First shoes:** soft-soled pram or crawling shoes are for babies who do not walk yet; first walking
  shoes once a child walks outdoors. The Liechtenstein health office says barefoot or soft shoes are
  best at first and shoes are needed only for walking outside:
  <https://www.llv.li/serviceportal2/amtsstellen/amt-fuer-gesundheit/kinderfuesse.pdf>
- **Size ranges and seasons are our own judgement:** pram shoes EU 16–21, first walking shoes EU 18–24,
  hiking boots and gym and ballet shoes from EU 24, football boots from EU 28, indoor shoes to EU 36, the
  rest EU 20 (or 18) to 40. Sandals and water shoes are for summer, winter boots for winter, wellies and
  ankle boots for spring, autumn and winter, the others for the whole year.
- **No suggested counts:** no health service or authority names a number of pairs, so every shoe starts
  with "want" at 0 (`suggested.csv` has no shoe rows).
