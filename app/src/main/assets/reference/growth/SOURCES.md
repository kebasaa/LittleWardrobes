# Growth curves: sources

The World Health Organization's (WHO) growth tables, as the WHO publishes them in its own R packages.
Downloaded on 2026-12-18, the weight by length and height on 2026-12-30. The app compares with the tables
and never judges (`work_plan.md` B5, Part D).

## Files

| File | Content | WHO file |
|---|---|---|
| `who_height_for_age_<sex>_0_5y.csv` | WHO Child Growth Standards (2006), length/height-for-age, days 0 to 1826 | `lenanthro.txt` |
| `who_weight_for_age_<sex>_0_5y.csv` | WHO Child Growth Standards (2006), weight-for-age, days 0 to 1826 | `weianthro.txt` |
| `who_weight_for_length_<sex>_0_2y.csv` | WHO Child Growth Standards (2006), weight-for-length, birth to 2 years, 45 to 110 cm | `wflanthro.txt` |
| `who_weight_for_height_<sex>_2_5y.csv` | WHO Child Growth Standards (2006), weight-for-height, 2 to 5 years, 65 to 120 cm | `wfhanthro.txt` |
| `who2007_height_for_age_<sex>.csv` | WHO growth reference 2007, height-for-age, months 60 to 229 | `hfawho2007.txt` |
| `who2007_weight_for_age_<sex>.csv` | WHO growth reference 2007, weight-for-age, months 60 to 121 | `wfawho2007.txt` |

Columns: the age (`age_days` or `age_months`) or the length or height (`length_cm` or `height_cm`, in steps
of 0.1 cm), then `L` (Box-Cox power), `M` (median, in cm or kg) and `S` (coefficient of variation).

- Below day 731 the height table is for length measured lying down, from then on for standing height.
- Weight by length and by height are two tables, for lying and for standing. Which one is for a child is
  decided by the age (see "Calculation"), not by the length: they overlap from 65 to 110 cm.
- The WHO's reference ends at month 228 (19 years) for height and 120 (10 years) for weight. The WHO's
  files repeat these rows as 229 and 121, so that the last month can be interpolated like the others.

Downloaded from:

- https://github.com/WorldHealthOrganization/anthro, folder `data-raw/growthstandards`, commit
  `b776d8a12b1c97369c748b561159fd2ec4f4db58`
- https://github.com/WorldHealthOrganization/anthroplus, folder `data-raw/growthstandards`, commit
  `7cfcdb39026e9a55de55732bc3cf14c82261bcf7`

## Licence

**GNU General Public License, version 3**, the licence of this app. Copyright: World Health Organization.

- Both packages say so in `DESCRIPTION` (`anthro`: "GPL-3", `anthroplus`: "GPL (>= 3)", copyright holder
  "World Health Organization") and contain the licence text. Neither has other terms for the tables.
- The GitHub organisation is verified as belonging to `who.int`, and the WHO's page on software for the
  standards links to `anthro`: https://www.who.int/tools/child-growth-standards/software
- **Changed here:** split by sex, columns renamed, the column `loh` or `lorh` (lying or standing) left
  out, commas instead of tabs. No number was changed.
- The WHO has not endorsed this app, and its name and emblem must not be used as if it had.

**The spreadsheets on the WHO's website are not used as a source.** They hold the same numbers, but under
the website's terms, which allow extracts and no commercial use and are not compatible with the GPL:
https://www.who.int/about/policies/copyright-notice and
https://www.who.int/about/policies/publishing/copyright

## Citation

- WHO Multicentre Growth Reference Study Group (2006). WHO Child Growth Standards:
  Length/height-for-age, weight-for-age, weight-for-length, weight-for-height and body mass
  index-for-age: Methods and development. Geneva: World Health Organization.
- de Onis M, Onyango AW, Borghi E, Siyam A, Nishida C, Siekmann J (2007). Development of a WHO growth
  reference for school-aged children and adolescents. Bulletin of the World Health Organization
  85:660-667.

## Repeating the conversion

Put the six WHO files into a folder and run this with `sh`, with that folder and the folder of these
tables as its two arguments:

```sh
# Usage: sh convert.sh <folder with the six WHO files> <output folder>
split() { # file, sex code (1 = boys, 2 = girls), name of the age, length or height column, output
  awk -F '\t' -v sex="$2" -v age="$3" '
    NR == 1 { print age ",L,M,S"; next }
    $1 == sex { sub(/\r$/, "", $5); print $2 "," $3 "," $4 "," $5 }' "$1" > "$4"
}
for pair in 1:boys 2:girls; do
  code=${pair%%:*}; sex=${pair##*:}
  split "$1/lenanthro.txt" $code age_days "$2/who_height_for_age_${sex}_0_5y.csv"
  split "$1/weianthro.txt" $code age_days "$2/who_weight_for_age_${sex}_0_5y.csv"
  split "$1/wflanthro.txt" $code length_cm "$2/who_weight_for_length_${sex}_0_2y.csv"
  split "$1/wfhanthro.txt" $code height_cm "$2/who_weight_for_height_${sex}_2_5y.csv"
  split "$1/hfawho2007.txt" $code age_months "$2/who2007_height_for_age_${sex}.csv"
  split "$1/wfawho2007.txt" $code age_months "$2/who2007_weight_for_age_${sex}.csv"
done
```

## Calculation

`domain/growth/` follows the WHO's own method, from its R packages and from "Computation of centiles
and z-scores for height-for-age, weight-for-age and BMI-for-age":
https://cdn.who.int/media/docs/default-source/child-growth/growth-reference-5-19-years/computation.pdf

For weight by length and height it follows `R/z-score-weight-for-lenhei.R` and `R/z-score.R` of `anthro` (the
commit above):

- Below day 731 the table for length is used, from then on the one for height, until 5 years. Between two
  rows L, M and S are interpolated. Outside the tables and from 5 years on there is no comparison.
- The app does not ask whether a child was measured lying or standing. It assumes what the WHO's package
  assumes if it is not told: lying below 2 years, standing from then on. So the 0.7 cm, by which the WHO
  corrects a child measured the other way, are never added or subtracted.
- The chart shows both tables as they were published, with the small step between them. It is at 87 cm,
  where the WHO's package changes from lying to standing if it does not know the age, unless the child's
  own values need it to be elsewhere.

## Checks

All values were compared with the percentile and z-score tables on the WHO's website
(https://www.who.int/tools/child-growth-standards/standards and
https://www.who.int/tools/growth-reference-data-for-5to19-years/indicators) by a script with the same
formulas, for each of the 15 percentiles and 9 standard deviations at every age of the tables:

- L, M and S are identical in both publications.
- P1 to P99 and -4 to +4 SD: the largest difference is 0.0005 cm or kg, the WHO's rounding.
- P0.1 and P99.9 of weight differ by up to 0.25 kg. They lie beyond 3 SD, where the WHO's method for
  weight is restricted, but its percentile tables use the unrestricted formula (with which they match to
  0.0005 kg). The app keeps to the restricted method, like the WHO's z-scores.

The weight by length and height was compared in the same way on 2026-12-30, every 0.5 cm, with
https://www.who.int/tools/child-growth-standards/standards/weight-for-length-height:

- L, M and S are identical in both publications.
- P1 to P99 and -3 to +3 SD: the largest difference is 0.05 kg, as the WHO's tables are rounded to 0.1 kg.
- P0.1 and P99.9 differ by up to 0.071 kg, for the same reason as above.
- The table for height is the one for length, moved by 0.7 cm.

`GrowthReferenceTest` and `WeightForHeightTest` repeat this for a few ages and heights with values copied from the
WHO's tables.
