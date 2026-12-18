# Fetal growth curves: source

The World Health Organization's (WHO) fetal growth charts, drawn behind the values of the check-ups in the
Growth tab of a pregnancy. The app compares no value with them and gives no percentile (`work_plan.md` PREG-12,
B11).

## File

`who_fetal_growth.csv`: for each `measure` and completed `week` of pregnancy (14 to 40) the 2.5th, 5th, 10th, 25th,
50th, 75th, 90th, 95th and 97.5th percentile.

| `measure` | Content | Unit | Table of the article |
|---|---|---|---|
| `weight` | Estimated fetal weight, girls and boys together | g | 11 |
| `biparietal` | Biparietal diameter, from the outer to the inner edge of the skull | mm | 6 |
| `head` | Head circumference | mm | 7 |
| `abdomen` | Abdominal circumference | mm | 8 |
| `femur` | Femur length | mm | 9 |

- There is no table for the crown-rump length, so that chart has no curves.
- The study followed 1,387 women with low-risk pregnancies with one baby in ten countries.

## Citation

Kiserud T, Piaggio G, Carroli G, Widmer M, Carvalho J, Neerup Jensen L, et al. (2017). The World Health
Organization Fetal Growth Charts: A Multinational Longitudinal Study of Ultrasound Biometric Measurements and
Estimated Fetal Weight. PLoS Medicine 14(1): e1002220. https://doi.org/10.1371/journal.pmed.1002220

## Licence

**Creative Commons Attribution (CC BY)**, https://creativecommons.org/licenses/by/4.0/. The article is open access
and permits unrestricted use, distribution and reproduction in any medium, provided the original authors and source
are credited. The app does so under About.

- **Changed here:** the five tables were put into one CSV file. No number was changed.
- Neither the authors nor the WHO have endorsed this app, and the WHO's name and emblem must not be used as if it
  had.

## Corrections of the article

Read on 2026-12-18. None of them concerns the tables used here:

- 24 March 2017 (https://doi.org/10.1371/journal.pmed.1002284): figure 1 and tables 12 and 13
- 20 April 2017 (https://doi.org/10.1371/journal.pmed.1002301): an image in the correction before
- 7 January 2021 (https://doi.org/10.1371/journal.pmed.1003526): the titles of tables 12 and 13

## Checks

The article has its tables as images, so the numbers were copied by reading them. Then a script checked that

- there are 27 weeks with 9 values for each measure,
- no value is smaller than the one of the week or of the percentile before (`FetalGrowthLoader` checks this again),
- the growth from week to week is even. Eight values are about 1 mm off an even line. They were read again in the
  images and are as published: the article rounds to whole mm.

## Not used

The INTERGROWTH-21st standards: no terms were found that allow passing their tables on.
