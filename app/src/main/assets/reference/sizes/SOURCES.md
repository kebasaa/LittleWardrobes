# Size slots: sources

`slots.csv` is the one ordered list of clothing sizes the app uses (`work_plan.md` B7). Every source
was read on 2026-12-18. Only facts (size numbers, heights, ages) were taken, in our own wording and
layout; no retailer's table is reproduced.

## Columns

| Column | Meaning |
|---|---|
| `key` | Identity stored in the database: `eu` + the EU/Swiss size. Never changes. |
| `eu_size` | EU/Swiss length-based size. |
| `height_from_cm`, `height_to_cm` | Body heights the size is for, in whole cm. Size *N* goes up to *N* cm; a child of 56.5 cm takes size 62. |
| `age_from_months`, `age_to_months` | Ages the size is for, from (included) to (not included). `eu50` has no months of its own (0 to 0), so an age of 0 months leads to `eu56`. |

The age-based sizes shown to parents ("3–6 months") are the strings `catalogue_size_<key>` in
`res/values/strings_catalogue.xml`.

## What the sources say

| Source | Covers | Heights of size *N* | Ages |
|---|---|---|---|
| C&A Switzerland, baby sizes: https://www.c-and-a.com/ch/de/shop/babygroessen | 50–104 | previous size + 1 cm to *N* | as in `slots.csv`, with 56 = 0–1 month and 50 = 0 months |
| C&A Europe, baby clothes sizes: https://www.c-and-a.com/eu/en/shop/baby-clothes-sizes | 50–104 | same | same |
| Lidl, finding the right baby size: https://www.lidl.de/c/babygroessen-so-findest-du-die-richtige-groesse/s10005720 | 38–98 | same; size 50 from 45 cm | 50: 0–1, 56: 1–2, 62: 2–3, 68: 4–6, then as in `slots.csv` (written as 7–9, 10–12, 13–18 …) |
| Lidl, baby size table: https://www.lidl.de/c/groessentabelle-baby/s10048942 | 50–92 | *N* − 3 to *N* + 3 cm | 50: 0–1, 56: 1–2, 62: 2–4, 68: 4–6, from 74 as in `slots.csv` |
| Lidl, children's size table: https://www.lidl.de/c/groessentabelle-kinder/s10048943 | 98–176 | *N* − 3 to *N* + 3 cm | as in `slots.csv`; 176 is "15+" |
| Boden Europe, children's sizes: https://eu.boden.com/pages/eu-children-sizing-chart | heights 56–164 | "up to" *N* | Newborn = up to 56 cm, 0–3 months = 62, from 68 as in `slots.csv` |
| Childrensalon: https://childrensalon.com/size-guide | heights 60–174 | one height per age | 0–3 months = 62, 3–6 = 68, 6–9 = 74, 9–12 = 80, then one age per size (1 year = 86, 2 years = 92, 3 years = 98 …) |
| familie.de: https://www.familie.de/kleinkind/entwicklung-erziehung/kindergroessen/ | 92–152 | previous size + 1 cm to *N* | one age per size, the upper end of our label (3 years = 98, 4 years = 104 …) |
| Wunschkind community: https://wunschkind-community.de/kindergroessen/ | 50–176 | same | mean ages derived from German survey data: older sizes are reached up to a year earlier than the label (110 at 4, 116 at 5, 164 at 13–14) |
| German Wikipedia, "Konfektionsgröße": https://de.wikipedia.org/wiki/Konfektionsgr%C3%B6%C3%9Fe | 56–188 | same | not used |
| Vinted: https://www.vinted.co.uk/help/516 | 50–176 | *N* to *N* + 5 cm | one size smaller for the same age: 56 = 1–3 months, 62 = 3–6 months, 92 = 24–36 months |
| Nike: https://www.nike.com/ie/size-fit/infant-toddler-clothing | 0–5 years, no EU sizes | inches | groups 0–3, 3–6, 6–9, 9–12, 12–18, 18–24, 24–36 months |
| EN 13402-3:2017, free preview (foreword to clause 5): https://preview.sist.si/sist-preview/41546/ea28192960b643708f55796efbe2408c/SIST-EN-13402-3-2017.pdf | method | a size covers half an interval below and above its body measurement | none |

## What was chosen

- **EU sizes and heights:** size *N* for heights from the previous size + 1 cm up to *N* cm. C&A,
  Lidl (article), familie.de, Wunschkind and Wikipedia agree on it, and Boden's "up to" values match.
- **Age labels from 1–3 months on:** the grouping of C&A. From 74 (6–9 months) up, both Lidl tables
  and Boden agree with it, up to the highest size each covers.
- **`eu56` = "Newborn":** Boden's name for up to 56 cm, and 0–1 month at C&A.
- **`eu50` = "Small newborn":** below most newborns' size, 0 months at C&A. Not called "premature",
  as the plan's draft had it: Lidl keeps sizes 38 and 44 for premature babies and gives 50 to
  newborns. Sizes 38 and 44 are not slots; they can be entered under `eu50`.
- **`eu50` starts at 45 cm:** Lidl's article (C&A only says "up to 50 cm").
- **Above 104:** the ages come from Lidl's children's table and, up to 164, Boden. `eu176` is
  "15–16 years": Lidl says "15+" and Vinted 16 years. The table ends there.

## Disagreements

1. **Which heights a size covers.** Lidl's size tables centre the size (56 covers 53 to 59 cm), which
   is how EN 13402-3 defines a range. Most retailers, and Lidl's own article, let the size be the
   upper limit (51 to 56 cm). Vinted makes it the lower limit (56 to 61 cm). The app follows the
   majority, so it changes size slightly earlier than a centred table would.
2. **The first months.** Size 56 is 0–1 month (C&A), 1–2 months (Lidl) or 1–3 months (Vinted); size
   62 is 1–3, 2–3, 2–4 or 3–6 months. C&A was kept, because its groups are the usual ones.
3. **Label or single age.** Some tables name one age per size. It is normally the upper end of our
   label ("3 years" = 98 = "2–3 years"), but Childrensalon's "1 year" is 86 (12–18 months).
4. **Real children vary.** The survey-based ages at Wunschkind run up to a year ahead of the labels
   for schoolchildren. The age label is approximate; the EU size and the measured height decide.

## Not verified

- The children's tables of **EN 13402-3** are in its Annex A, which the free preview does not show.
  They are examples ("informative"), so there is no binding European table to follow. The 6 cm steps
  used here are those of every retailer above.
- **H&M** and **Next** refuse automated reading, **HEMA** and **M&S** no longer have the page at the
  address tried, and **dm**'s page came without its text. They are not used.
