# Illustrations: the brief for WP-2.2

One vector drawable per row below (`res/drawable/<name>.xml`), in the style of `work_plan.md` B10:
48 × 48 viewport, front view, flat fills from the `Brand*` palette, one warm-brown outline weight,
rounded shapes, no text, no gradients. Nothing is drawn behind it: the cream rounded tile that every drawing had
went with the new look (WP-12.1), and on a dark page the app draws the outline in a lighter brown
(`ItemIllustration.kt`). Accuracy comes before decoration.

The `features` come from `catalogue.csv`; a test checks that every item key is listed here. Tick an
item once its drawing shows **every** feature named for it and has been compared with the pairs below.

## How to read the features

| Feature | Draw it as |
|---|---|
| `one_piece` / `two_piece` | One connected garment / a separate top and bottom with a visible gap. |
| `long_sleeves` / `short_sleeves` / `sleeveless` | Sleeves to the wrist / above the elbow / none. |
| `long_legs` / `calf_legs` / `short_legs` / `no_legs` | Legs to the ankle / mid-calf / above the knee / leg openings at the hip, no leg tubes. |
| `closed_feet` / `open_feet` | Rounded feet that are part of the garment / a straight hem or cuff at the end of the leg, nothing below it. |
| `crotch_poppers`, `front_poppers`, `side_poppers` | A row of small dots at the bottom edge / from neck down one leg / along the side of the wrap. |
| `envelope_neck` | Two overlapping shoulder flaps. |
| `wrap_front` | One side crosses over the other diagonally. |
| `waist_seam` / `no_waist_seam` | A line at the waist / one unbroken shape from shoulder to hem. |
| `bib_front` with `shoulder_straps` | A chest panel held by two straps, with nothing drawn under it except for `worn_over_top`. |
| `worn_over_top` | A sleeved top in another colour shows under the garment. |
| `shoulder_fastening` | One popper on each shoulder, wide straps, no bib. |
| `thin_straps` / `wide_straps` | Spaghetti straps / straps about a third of the shoulder. |
| `knitted` | A few short rib or stitch lines, ribbed edges. |
| `quilted` | Horizontal padding lines and a puffy outline. |
| `fleece` / `boiled_wool` | A softly wavy outline / a smooth matt fill with a stitched edge. |
| `sweat_fabric` | Plain fill with wide ribbed cuffs and hem. |
| `denim` | Dusty blue with contrast stitching. |
| `smooth_waterproof_fabric` | Plain mustard fill with one highlight; a few drops beside it are allowed. |
| `neck_triangle` | The small V-shaped insert below the round neck of a sweatshirt. |
| `fold_over_mitts` / `fold_over_cuffs` | The sleeve ends in a closed rounded flap / in a turned-back cuff. |
| `closed_gathered_bottom` | No legs; the hem is gathered or knotted shut. |
| `grip_dots_on_sole` / `grip_dots_on_knees` | Small dots on the sole (show one sole turned up) / on the knees. |
| `foot_loops` | An elastic band under each foot opening. |
| `pair` | Two pieces side by side. |
| `one_garment` | Both legs joined at a waistband, unlike a `pair`. |
| `wave_pattern` | A simple wave line, used only for swimwear. |
| `matching_pattern` | The same small pattern (stars, stripes) on top and bottom, used only for pyjamas. |

Other features mean what they say (`front_zip`, `hood`, `collar` …).

## Pairs that must look different

Put the two drawings of a pair next to each other at 40 dp. The difference in the last column must be
visible at a glance.

| One | Other | What tells them apart |
|---|---|---|
| Sleepsuit (footed) (`sleepsuit_footed`) | Sleepsuit (footless) (`sleepsuit_footless`) | closed rounded feet / cuffs at the ankle, nothing below |
| Sleepsuit (footed) (`sleepsuit_footed`) | Dungaree romper (sleeveless, footed) (`romper_footed`) | long sleeves and front poppers / no sleeves, shoulder poppers |
| Romper (short legs) (`romper`) | Sleepsuit (footless) (`sleepsuit_footless`) | short sleeves and short legs / long sleeves and long legs |
| Romper (short legs) (`romper`) | Playsuit (`playsuit`) | short sleeves, poppers at the crotch / thin straps, waist seam |
| Romper (short legs) (`romper`) | Bodysuit (short-sleeved) (`bodysuit_short`) | short leg tubes / no legs at all |
| Jumpsuit (`jumpsuit`) | Sleepsuit (footless) (`sleepsuit_footless`) | collar, waist seam and buttons / one soft shape with poppers and cuffs |
| Jumpsuit (`jumpsuit`) | Onesie (hooded all-in-one) (`onesie`) | collar and buttons / hood and zip |
| Bodysuit (short-sleeved) (`bodysuit_short`) | T-shirt (`t_shirt`) | pointed bottom with poppers, leg openings / straight hem |
| Bodysuit (long-sleeved) (`bodysuit_long`) | Long-sleeved top (`long_sleeved_top`) | pointed bottom with poppers / straight hem |
| Bodysuit (short-sleeved) (`bodysuit_short`) | Bodysuit (long-sleeved) (`bodysuit_long`) | sleeve length |
| Bodysuit (sleeveless) (`bodysuit_sleeveless`) | Vest (singlet) (`vest`) | pointed bottom with poppers / straight hem |
| Wrap bodysuit (kimono) (`bodysuit_wrap`) | Wrap top (kimono) (`wrap_top`) | pointed bottom with poppers / straight hem and ties |
| Vest (singlet) (`vest`) | Vest top (`vest_top`) | wide straps, white or pale / thin straps, coloured |
| Undershirt (`undershirt`) | Camisole (`camisole`) | wide ribbed straps / thin straps and a small bow |
| Leggings (`leggings`) | Footed trousers (`footed_trousers`) | open ankle / closed feet |
| Leggings (`leggings`) | Trousers (`trousers`) | tight legs, elastic waist / straight legs, button and pockets |
| Leggings (`leggings`) | Tights (`tights`) | open ankle / closed feet |
| Leggings (`leggings`) | Cropped leggings (`cropped_leggings`) | to the ankle / to mid-calf |
| Footed trousers (`footed_trousers`) | Tights (`tights`) | loose legs / tight legs |
| Tights (`tights`) | Crawling tights (non-slip) (`crawling_tights`) | plain / dots on knees and soles |
| Joggers (`joggers`) | Harem trousers (baby pull-ons) (`harem_trousers`) | drawstring, straight fit / wide band, baggy seat, wide cuffs |
| Trousers (`trousers`) | Jeans (`jeans`) | plain / blue with contrast stitching |
| Shorts (`shorts`) | Cycling shorts (`cycling_shorts`) | loose / tight |
| Shorts (`shorts`) | Swim shorts (`swim_shorts`) | side pockets / drawstring and waves |
| Swim shorts (`swim_shorts`) | Swim trunks (`swim_trunks`) | loose / tight |
| Bloomers (`bloomers`) | Swim nappy (`swim_nappy`) | plain / waves |
| Bloomers (`bloomers`) | Underpants (`underpants`) | wide, gathered / flat, brief cut |
| Underpants (`underpants`) | Training pants (`training_pants`) | thin / padded, thick leg bands |
| Dungarees (`dungarees`) | Dungaree shorts (`dungaree_shorts`) | leg length |
| Dungarees (`dungarees`) | Snow trousers (`snow_trousers`) | buckles, flat fabric / quilted |
| Dungarees (`dungarees`) | Pinafore dress (`pinafore_dress`) | legs / skirt |
| Pinafore dress (`pinafore_dress`) | Sundress (`sundress`) | bib and straps over a sleeved top / thin straps, bare shoulders |
| Dress (short-sleeved) (`dress_short_sleeved`) | Dress (long-sleeved) (`dress_long_sleeved`) | sleeve length |
| Tunic (`tunic`) | Dress (long-sleeved) (`dress_long_sleeved`) | ends at the thigh, no waist seam / knee-length skirt, waist seam |
| Nightdress (`nightdress`) | Dress (long-sleeved) (`dress_long_sleeved`) | loose, no waist seam / waist seam |
| Nightdress (`nightdress`) | Baby gown (`baby_gown`) | open hem / hem gathered shut |
| Pyjamas (long) (`pyjamas_long`) | Pyjamas (short) (`pyjamas_short`) | sleeve and leg length |
| Pyjamas (long) (`pyjamas_long`) | Tracksuit (`tracksuit`) | same pattern on both parts / zip and side stripes |
| Pyjamas (long) (`pyjamas_long`) | Thermal underwear set (`thermal_set`) | patterned, loose / plain, close-fitting |
| Snowsuit (`snowsuit`) | Pramsuit (`pramsuit`) | open legs, belted waist / closed feet, fold-over mitts, rounder |
| Snowsuit (`snowsuit`) | Rain suit (one-piece) (`rain_suit`) | quilted / smooth, with foot loops |
| Wool overall (`wool_overall`) | Fleece overall (`fleece_overall`) | buttons, turned-back cuffs / zip, ears on the hood |
| Winter jacket / coat (`winter_jacket`) | Light jacket (`light_jacket`) | quilted with hood / thin, stand collar, no hood |
| Winter jacket / coat (`winter_jacket`) | Gilet (`gilet`) | sleeves / no sleeves |
| Fleece jacket (`fleece_jacket`) | Fleece top (`fleece_top`) | zip to the hem / half zip |
| Rain jacket (`rain_jacket`) | Rain poncho (`rain_poncho`) | sleeves / cape without sleeves |
| Jumper (`jumper`) | Sweatshirt (`sweatshirt`) | knitted lines / smooth, triangle at the neck |
| Jumper (`jumper`) | Knitted vest (`knitted_vest`) | long sleeves / no sleeves |
| Hoodie (`hoodie`) | Zip-up hoodie (`zip_hoodie`) | front pouch / zip to the hem |
| Cardigan (`cardigan`) | Baby cardigan (matinée jacket) (`baby_cardigan`) | V-neck, ribbed hem / round neck, short body, tiny |
| Cardigan (`cardigan`) | Jumper (`jumper`) | open front with buttons / closed front |
| Shirt (`shirt`) | Polo shirt (`polo_shirt`) | long sleeves, buttons to the hem / short sleeves, short placket |
| Shirt (`shirt`) | Blouse (`blouse`) | pointed collar, pocket / round collar, gathered cuffs |
| Swimsuit (`swimsuit`) | Bodysuit (sleeveless) (`bodysuit_sleeveless`) | scooped neck, no poppers / poppers at the bottom |
| UV sun suit (`sun_suit`) | Romper (short legs) (`romper`) | zip, tight / poppers at the bottom, loose |
| Rash vest (UV top) (`rash_vest`) | Long-sleeved top (`long_sleeved_top`) | stand collar, waves / round neck, plain |
| Socks (`socks`) | Non-slip socks (`non_slip_socks`) | plain / dots on the sole |
| Socks (`socks`) | Knee socks (`knee_socks`) | to the ankle / to the knee |
| Socks (`socks`) | Booties (`booties`) | sock shape / knitted shoe with a tie |
| Leg warmers (`leg_warmers`) | Knee socks (`knee_socks`) | open tube / foot |
| Scratch mittens (`scratch_mittens`) | Mittens (`mittens`) | no thumb, thin / thumb, knitted |
| Mittens (`mittens`) | Gloves (`gloves`) | one rounded shape with a thumb / five fingers |
| Newborn hat (`newborn_hat`) | Beanie (`beanie`) | thin, close-fitting, small brim / knitted, cuff and bobble |
| Sun hat (`sun_hat`) | Cap (`cap`) | brim all round / peak at the front |
| Cap (`cap`) | Sun cap with neck flap (`legionnaire_hat`) | no flap / flap over the neck |
| Bonnet (`bonnet`) | Winter hat with ear flaps (`winter_hat`) | thin, ties under the chin / lined, ear flaps |
| Balaclava (`balaclava`) | Snood (`snood`) | covers the head / only a loop |
| Scarf (`scarf`) | Snood (`snood`) | long strip with fringe / closed loop |

Among the essentials: hooded towel / poncho towel (flat towel with one hooded corner / worn, with a
neck opening), bib / weaning bib (cloth / plastic with a catch pocket), infant car seat / child car seat /
booster seat (shell with handle / harness seat / seat with a high back and no harness), pram / stroller
(lying tub / upright seat), cot / travel cot (bars / fabric and mesh sides), potty / toilet training seat
(stands on the floor / ring with a hole), bottle / water bottle (teat / straw or spout).

## Categories

- [x] `ill_category_bodysuits`: Bodysuits & vests
- [x] `ill_category_one_pieces`: One-pieces
- [x] `ill_category_tops`: Tops
- [x] `ill_category_knitwear`: Knitwear & sweatshirts
- [x] `ill_category_bottoms`: Bottoms
- [x] `ill_category_dresses`: Dresses & skirts
- [x] `ill_category_sleepwear`: Sleepwear
- [x] `ill_category_outerwear`: Outerwear
- [x] `ill_category_underwear`: Underwear
- [x] `ill_category_socks`: Socks & tights
- [x] `ill_category_accessories`: Headwear & accessories
- [x] `ill_category_swimwear`: Swimwear
- [x] `ill_category_bath`: Bath time
- [x] `ill_category_sleep`: Bedtime and sleep
- [x] `ill_category_play`: Playtime
- [x] `ill_category_feeding`: Feeding
- [x] `ill_category_outings`: Travel and outings
- [x] `ill_category_care`: Healthcare and hygiene
- [x] `ill_category_shoes_first`: First shoes (two small footprints, one step ahead of the other)
- [x] `ill_category_shoes_everyday`: Everyday shoes (one large shoe with a strap)
- [x] `ill_category_shoes_outdoor`: Boots & outdoor shoes (one boot with raindrops)
- [x] `ill_category_shoes_indoor`: Slippers & indoor shoes (one slipper on a mat)
- [x] `ill_category_shoes_sport`: Sports shoes (a ball and a trainer)

A category drawing is a simple motif of its own, not a copy of one of its items. It also stands in for
the essentials items that have no drawing of their own.

- [x] `ill_custom`: a neutral clothes tag, for the parents' own items (`NEUTRAL_ILLUSTRATION`).

## Clothing items

### Bodysuits & vests

- [x] `clothing.bodysuit_short` → `ill_bodysuit_short`, Bodysuit (short-sleeved): one_piece, short_sleeves, no_legs, envelope_neck, crotch_poppers
- [x] `clothing.bodysuit_long` → `ill_bodysuit_long`, Bodysuit (long-sleeved): one_piece, long_sleeves, no_legs, envelope_neck, crotch_poppers
- [x] `clothing.bodysuit_sleeveless` → `ill_bodysuit_sleeveless`, Bodysuit (sleeveless): one_piece, sleeveless, no_legs, crotch_poppers
- [x] `clothing.bodysuit_wrap` → `ill_bodysuit_wrap`, Wrap bodysuit (kimono): one_piece, long_sleeves, no_legs, wrap_front, side_poppers, crotch_poppers
- [x] `clothing.vest` → `ill_vest`, Vest (singlet): sleeveless, wide_straps, straight_hem

### One-pieces

- [x] `clothing.sleepsuit_footed` → `ill_sleepsuit_footed`, Sleepsuit (footed): one_piece, long_sleeves, long_legs, closed_feet, front_poppers
- [x] `clothing.sleepsuit_footless` → `ill_sleepsuit_footless`, Sleepsuit (footless): one_piece, long_sleeves, long_legs, open_feet, ankle_cuffs, front_poppers
- [x] `clothing.romper` → `ill_romper`, Romper (short legs): one_piece, short_sleeves, short_legs, open_feet, crotch_poppers
- [x] `clothing.romper_footed` → `ill_romper_footed`, Dungaree romper (sleeveless, footed): one_piece, sleeveless, long_legs, closed_feet, shoulder_fastening
- [x] `clothing.jumpsuit` → `ill_jumpsuit`, Jumpsuit: one_piece, long_sleeves, long_legs, open_feet, waist_seam, front_buttons, collar
- [x] `clothing.playsuit` → `ill_playsuit`, Playsuit: one_piece, sleeveless, short_legs, open_feet, thin_straps, waist_seam
- [x] `clothing.pramsuit` → `ill_pramsuit`, Pramsuit: one_piece, long_sleeves, long_legs, closed_feet, hood, quilted, front_zip, fold_over_mitts

### Tops

- [x] `clothing.t_shirt` → `ill_t_shirt`, T-shirt: short_sleeves, round_neck, straight_hem
- [x] `clothing.long_sleeved_top` → `ill_long_sleeved_top`, Long-sleeved top: long_sleeves, round_neck, straight_hem
- [x] `clothing.wrap_top` → `ill_wrap_top`, Wrap top (kimono): long_sleeves, wrap_front, side_ties, straight_hem
- [x] `clothing.vest_top` → `ill_vest_top`, Vest top: sleeveless, thin_straps, scoop_neck, straight_hem
- [x] `clothing.polo_shirt` → `ill_polo_shirt`, Polo shirt: short_sleeves, collar, button_placket
- [x] `clothing.roll_neck_top` → `ill_roll_neck_top`, Roll-neck top: long_sleeves, roll_neck, straight_hem
- [x] `clothing.shirt` → `ill_shirt`, Shirt: long_sleeves, collar, full_button_front, chest_pocket
- [x] `clothing.blouse` → `ill_blouse`, Blouse: long_sleeves, round_collar, full_button_front, gathered_cuffs

### Knitwear & sweatshirts

- [x] `clothing.jumper` → `ill_jumper`, Jumper: long_sleeves, round_neck, knitted, ribbed_hem
- [x] `clothing.baby_cardigan` → `ill_baby_cardigan`, Baby cardigan (matinée jacket): long_sleeves, round_neck, knitted, full_button_front, short_body
- [x] `clothing.cardigan` → `ill_cardigan`, Cardigan: long_sleeves, v_neck, knitted, full_button_front, ribbed_hem
- [x] `clothing.sweatshirt` → `ill_sweatshirt`, Sweatshirt: long_sleeves, round_neck, sweat_fabric, neck_triangle, ribbed_hem
- [x] `clothing.hoodie` → `ill_hoodie`, Hoodie: long_sleeves, hood, sweat_fabric, front_pouch_pocket, drawstring
- [x] `clothing.zip_hoodie` → `ill_zip_hoodie`, Zip-up hoodie: long_sleeves, hood, sweat_fabric, front_zip, side_pockets
- [x] `clothing.fleece_top` → `ill_fleece_top`, Fleece top: long_sleeves, stand_collar, fleece, half_zip
- [x] `clothing.knitted_vest` → `ill_knitted_vest`, Knitted vest: sleeveless, v_neck, knitted, ribbed_hem
- [x] `clothing.tracksuit` → `ill_tracksuit`, Tracksuit: two_piece, long_sleeves, long_legs, open_feet, front_zip, side_stripes

### Bottoms

- [x] `clothing.trousers` → `ill_trousers`, Trousers: long_legs, open_feet, straight_legs, waistband_button, side_pockets
- [x] `clothing.footed_trousers` → `ill_footed_trousers`, Footed trousers: long_legs, closed_feet, elastic_waist
- [x] `clothing.harem_trousers` → `ill_harem_trousers`, Harem trousers (baby pull-ons): long_legs, open_feet, wide_waistband, loose_legs, wide_ankle_cuffs
- [x] `clothing.leggings` → `ill_leggings`, Leggings: long_legs, open_feet, tight_legs, elastic_waist
- [x] `clothing.cropped_leggings` → `ill_cropped_leggings`, Cropped leggings: calf_legs, open_feet, tight_legs, elastic_waist
- [x] `clothing.joggers` → `ill_joggers`, Joggers: long_legs, open_feet, drawstring, ankle_cuffs, sweat_fabric
- [x] `clothing.jeans` → `ill_jeans`, Jeans: long_legs, open_feet, straight_legs, denim, contrast_stitching, pockets
- [x] `clothing.shorts` → `ill_shorts`, Shorts: short_legs, open_feet, elastic_waist, side_pockets
- [x] `clothing.cycling_shorts` → `ill_cycling_shorts`, Cycling shorts: short_legs, open_feet, tight_legs, elastic_waist
- [x] `clothing.bloomers` → `ill_bloomers`, Bloomers: no_legs, elastic_waist, gathered_leg_openings, wide_seat
- [x] `clothing.dungarees` → `ill_dungarees`, Dungarees: bib_front, shoulder_straps, long_legs, open_feet, buckles
- [x] `clothing.dungaree_shorts` → `ill_dungaree_shorts`, Dungaree shorts: bib_front, shoulder_straps, short_legs, open_feet, buckles

### Dresses & skirts

- [x] `clothing.dress_short_sleeved` → `ill_dress_short_sleeved`, Dress (short-sleeved): one_piece, short_sleeves, skirt, waist_seam
- [x] `clothing.dress_long_sleeved` → `ill_dress_long_sleeved`, Dress (long-sleeved): one_piece, long_sleeves, skirt, waist_seam
- [x] `clothing.sundress` → `ill_sundress`, Sundress: one_piece, sleeveless, thin_straps, skirt, tiered_skirt
- [x] `clothing.pinafore_dress` → `ill_pinafore_dress`, Pinafore dress: bib_front, shoulder_straps, skirt, buckles, worn_over_top
- [x] `clothing.tunic` → `ill_tunic`, Tunic: long_sleeves, thigh_length, flared_hem, no_waist_seam
- [x] `clothing.skirt` → `ill_skirt`, Skirt: skirt, elastic_waist, knee_length
- [x] `clothing.tutu_skirt` → `ill_tutu_skirt`, Tutu: skirt, elastic_waist, layered_tulle

### Sleepwear

- [x] `clothing.pyjamas_long` → `ill_pyjamas_long`, Pyjamas (long): two_piece, long_sleeves, long_legs, open_feet, matching_pattern
- [x] `clothing.pyjamas_short` → `ill_pyjamas_short`, Pyjamas (short): two_piece, short_sleeves, short_legs, open_feet, matching_pattern
- [x] `clothing.nightdress` → `ill_nightdress`, Nightdress: one_piece, long_sleeves, knee_length, loose_cut, no_waist_seam
- [x] `clothing.baby_gown` → `ill_baby_gown`, Baby gown: one_piece, long_sleeves, closed_gathered_bottom, fold_over_mitts
- [x] `clothing.onesie` → `ill_onesie`, Onesie (hooded all-in-one): one_piece, long_sleeves, long_legs, open_feet, hood, front_zip, ribbed_cuffs

### Outerwear

- [x] `clothing.light_jacket` → `ill_light_jacket`, Light jacket: long_sleeves, front_zip, stand_collar, thin_fabric
- [x] `clothing.denim_jacket` → `ill_denim_jacket`, Denim jacket: long_sleeves, collar, denim, full_button_front, chest_pockets
- [x] `clothing.softshell_jacket` → `ill_softshell_jacket`, Softshell jacket: long_sleeves, hood, front_zip, smooth_fabric, chest_pocket
- [x] `clothing.fleece_jacket` → `ill_fleece_jacket`, Fleece jacket: long_sleeves, stand_collar, front_zip, fleece
- [x] `clothing.gilet` → `ill_gilet`, Gilet: sleeveless, front_zip, stand_collar, quilted
- [x] `clothing.winter_jacket` → `ill_winter_jacket`, Winter jacket / coat: long_sleeves, hood, front_zip, quilted, side_pockets
- [x] `clothing.snowsuit` → `ill_snowsuit`, Snowsuit: one_piece, long_sleeves, long_legs, open_feet, hood, quilted, front_zip, belted_waist
- [x] `clothing.snow_trousers` → `ill_snow_trousers`, Snow trousers: long_legs, open_feet, quilted, bib_front, shoulder_straps
- [x] `clothing.wool_overall` → `ill_wool_overall`, Wool overall: one_piece, long_sleeves, long_legs, open_feet, hood, boiled_wool, front_buttons, fold_over_cuffs
- [x] `clothing.fleece_overall` → `ill_fleece_overall`, Fleece overall: one_piece, long_sleeves, long_legs, open_feet, hood, fleece, ears_on_hood, front_zip
- [x] `clothing.rain_jacket` → `ill_rain_jacket`, Rain jacket: long_sleeves, hood, front_poppers, smooth_waterproof_fabric, thigh_length
- [x] `clothing.rain_trousers` → `ill_rain_trousers`, Rain trousers: long_legs, open_feet, smooth_waterproof_fabric, bib_front, shoulder_straps, foot_loops
- [x] `clothing.rain_suit` → `ill_rain_suit`, Rain suit (one-piece): one_piece, long_sleeves, long_legs, open_feet, hood, smooth_waterproof_fabric, front_zip, foot_loops
- [x] `clothing.rain_poncho` → `ill_rain_poncho`, Rain poncho: sleeveless, hood, cape_shape, smooth_waterproof_fabric

### Underwear

- [x] `clothing.underpants` → `ill_underpants`, Underpants: no_legs, elastic_waist, brief_cut
- [x] `clothing.boxer_shorts` → `ill_boxer_shorts`, Boxer shorts: short_legs, open_feet, elastic_waist, front_seam
- [x] `clothing.undershirt` → `ill_undershirt`, Undershirt: sleeveless, wide_straps, ribbed_fabric, scoop_neck
- [x] `clothing.camisole` → `ill_camisole`, Camisole: sleeveless, thin_straps, small_bow, straight_hem
- [x] `clothing.training_pants` → `ill_training_pants`, Training pants: no_legs, elastic_waist, padded_crotch, thick_leg_bands
- [x] `clothing.thermal_set` → `ill_thermal_set`, Thermal underwear set: two_piece, long_sleeves, long_legs, open_feet, tight_fit, round_neck
- [x] `clothing.first_bra` → `ill_first_bra`, First bra / bralette: sleeveless, thin_straps, cropped, elastic_underband

### Socks & tights

- [x] `clothing.socks` → `ill_socks`, Socks: pair, foot_shape, ankle_height, ribbed_cuff
- [x] `clothing.non_slip_socks` → `ill_non_slip_socks`, Non-slip socks: pair, foot_shape, ankle_height, ribbed_cuff, grip_dots_on_sole
- [x] `clothing.knee_socks` → `ill_knee_socks`, Knee socks: pair, foot_shape, knee_height, ribbed_cuff
- [x] `clothing.tights` → `ill_tights`, Tights: long_legs, closed_feet, tight_legs, elastic_waist, one_garment
- [x] `clothing.crawling_tights` → `ill_crawling_tights`, Crawling tights (non-slip): long_legs, closed_feet, tight_legs, elastic_waist, grip_dots_on_knees, grip_dots_on_sole
- [x] `clothing.booties` → `ill_booties`, Booties: pair, foot_shape, knitted, tie_at_ankle
- [x] `clothing.leg_warmers` → `ill_leg_warmers`, Leg warmers: pair, tube_shape, knitted, no_foot

### Headwear & accessories

- [x] `clothing.newborn_hat` → `ill_newborn_hat`, Newborn hat: close_fitting, thin_fabric, fold_up_brim
- [x] `clothing.bonnet` → `ill_bonnet`, Bonnet: covers_ears, chin_ties, thin_fabric
- [x] `clothing.sun_hat` → `ill_sun_hat`, Sun hat: wide_brim, round_crown
- [x] `clothing.legionnaire_hat` → `ill_legionnaire_hat`, Sun cap with neck flap: peak, neck_flap
- [x] `clothing.cap` → `ill_cap`, Cap: peak, round_crown, button_on_top
- [x] `clothing.beanie` → `ill_beanie`, Beanie: knitted, turned_up_cuff, bobble
- [x] `clothing.winter_hat` → `ill_winter_hat`, Winter hat with ear flaps: ear_flaps, fleece_lining, chin_ties
- [x] `clothing.balaclava` → `ill_balaclava`, Balaclava: covers_head_and_neck, face_opening
- [x] `clothing.headband` → `ill_headband`, Headband: band_shape, knitted, open_top
- [x] `clothing.scratch_mittens` → `ill_scratch_mittens`, Scratch mittens: pair, no_thumb, thin_fabric, elastic_wrist
- [x] `clothing.mittens` → `ill_mittens`, Mittens: pair, thumb, no_fingers, knitted, ribbed_cuff
- [x] `clothing.gloves` → `ill_gloves`, Gloves: pair, thumb, separate_fingers, ribbed_cuff
- [x] `clothing.scarf` → `ill_scarf`, Scarf: long_strip, knitted, fringe
- [x] `clothing.snood` → `ill_snood`, Snood: closed_loop, knitted
- [x] `clothing.belt` → `ill_belt`, Belt: long_strip, buckle, holes

### Swimwear

- [x] `clothing.swimsuit` → `ill_swimsuit`, Swimsuit: one_piece, sleeveless, no_legs, scoop_neck
- [x] `clothing.two_piece_swimsuit` → `ill_two_piece_swimsuit`, Two-piece swimsuit: two_piece, sleeveless, no_legs, cropped
- [x] `clothing.swim_shorts` → `ill_swim_shorts`, Swim shorts: short_legs, open_feet, loose_legs, drawstring, wave_pattern
- [x] `clothing.swim_trunks` → `ill_swim_trunks`, Swim trunks: short_legs, open_feet, tight_legs, drawstring, wave_pattern
- [x] `clothing.swim_nappy` → `ill_swim_nappy`, Swim nappy: no_legs, elastic_waist, gathered_leg_openings, wave_pattern
- [x] `clothing.sun_suit` → `ill_sun_suit`, UV sun suit: one_piece, short_sleeves, short_legs, open_feet, front_zip, tight_fit
- [x] `clothing.rash_vest` → `ill_rash_vest`, Rash vest (UV top): long_sleeves, tight_fit, stand_collar, wave_pattern

## Shoes

Shoes are drawn as a pair from the side, toes to the right, like the booties (WP-11.5). Their features:

| Feature | Draw it as |
|---|---|
| `low_cut` / `ankle_high` / `high_shaft` | The opening below the ankle / a collar at the ankle / a shaft halfway up the shin. |
| `hook_and_loop_strap`, `laces`, `elastic_strap` | A band across the instep / crossed laces / a thin curved band. |
| `soft_sole`, `flexible_sole`, `thin_sole`, `thick_sole` | No separate sole, stitches only / a sole with flex grooves / a thin line / a tall sole. |
| `tread_sole`, `grip_sole`, `studs`, `non_marking_sole` | A zigzag under the sole / dots and a dark sole / studs under it / a light gum sole. |
| `open_toes`, `straps` | Only a footbed and straps, nothing over the toes. |
| `warm_lining` | A fluffy cream edge at the top of the shaft. |
| `rubber`, `pull_tab` | A glossy plain fill with one highlight / a loop at the back of the shaft. |
| `felt`, `soft_upper`, `closed_heel` | A soft rounded shape with stitches, closed at the back. |
| `mesh`, `slip_on` | Small dots on the upper / no fastening, a pull cord at the back. |

Pairs that must look different:

| One | Other | What tells them apart |
|---|---|---|
| Pram shoes (`pram_shoes`) | First walking shoes (`first_walkers`) | soft, no sole, gathered ankle / ankle-high with a sole and a strap |
| Everyday shoes (`everyday_shoes`) | Indoor shoes (`indoor_shoes`) | tan, normal sole / light blue, thin sole |
| Everyday shoes (`everyday_shoes`) | Gym shoes (`gym_shoes`) | one strap, tan / two straps, white with a gum sole |
| Trainers (`trainers`) | Football boots (`football_boots`) | light, side stripe / dark, studs |
| Ankle boots (`ankle_boots`) | Hiking boots (`hiking_boots`) | blue, padded collar / green, toe cap and tread |
| Winter boots (`winter_boots`) | Wellies (`wellies`) | fluffy lining, thick sole, strap / glossy, pull tab |
| Slippers (`slippers`) | Ballet shoes (`ballet_shoes`) | puffy, closed heel / very low, elastic |

- [x] `shoes.pram_shoes` → `ill_shoe_pram`, Pram shoes (soft soles): pair, soft_sole, elastic_ankle
- [x] `shoes.first_walkers` → `ill_shoe_first_walkers`, First walking shoes: pair, ankle_high, flexible_sole, hook_and_loop_strap
- [x] `shoes.everyday_shoes` → `ill_shoe_everyday`, Everyday shoes: pair, low_cut, hook_and_loop_strap, leather
- [x] `shoes.trainers` → `ill_shoe_trainers`, Trainers: pair, low_cut, laces, side_stripe
- [x] `shoes.sandals` → `ill_shoe_sandals`, Sandals: pair, open_toes, straps, hook_and_loop_strap
- [x] `shoes.ankle_boots` → `ill_shoe_ankle_boots`, Ankle boots (spring and autumn): pair, ankle_high, laces, padded_collar
- [x] `shoes.winter_boots` → `ill_shoe_winter_boots`, Winter boots: pair, high_shaft, warm_lining, thick_sole, hook_and_loop_strap
- [x] `shoes.wellies` → `ill_shoe_wellies`, Wellies: pair, high_shaft, rubber, pull_tab
- [x] `shoes.hiking_boots` → `ill_shoe_hiking`, Hiking boots: pair, ankle_high, laces, tread_sole, toe_cap
- [x] `shoes.slippers` → `ill_shoe_slippers`, Slippers: pair, soft_upper, closed_heel, felt
- [x] `shoes.indoor_shoes` → `ill_shoe_indoor`, Indoor shoes (nursery or school): pair, low_cut, hook_and_loop_strap, thin_sole, light_fabric
- [x] `shoes.gym_shoes` → `ill_shoe_gym`, Gym shoes: pair, low_cut, hook_and_loop_strap, non_marking_sole
- [x] `shoes.football_boots` → `ill_shoe_football`, Football boots: pair, low_cut, laces, studs
- [x] `shoes.water_shoes` → `ill_shoe_water`, Water shoes: pair, slip_on, mesh, grip_sole
- [x] `shoes.ballet_shoes` → `ill_shoe_ballet`, Ballet or gymnastics shoes: pair, slip_on, soft_upper, elastic_strap

The drawings are made from shared shapes (low, ankle-high and high upper; normal, thick and thin sole) by a
script, and were checked against the features by reading their paths, not on a screen: they still need a
look at 40 dp.

## Essentials items

Essentials have no features column; draw the object in its usual form. Where no drawing is named, the
item shows its category's drawing.

### Bath time

- [x] `essential.towel` → `ill_towel`, Towels
- [x] `essential.hooded_towel` → `ill_hooded_towel`, Hooded towels
- [x] `essential.poncho_towel` → `ill_poncho_towel`, Poncho towel
- [x] `essential.washcloth` → `ill_washcloth`, Washcloths
- [x] `essential.bathrobe` → `ill_bathrobe`, Bathrobe
- [x] `essential.baby_bath` → `ill_baby_bath`, Baby bath
- `essential.bath_support`, Bath support: category drawing
- [x] `essential.bath_thermometer` → `ill_bath_thermometer`, Bath thermometer
- [x] `essential.bath_toys` → `ill_bath_toys`, Bath toys
- `essential.bath_mat`, Non-slip bath mat: category drawing
- [x] `essential.step_stool` → `ill_step_stool`, Step stool
- `essential.bath_accessories`, Bathing accessories: category drawing
- [x] `essential.toiletries` → `ill_toiletries`, Toiletries

### Bedtime and sleep

- [x] `essential.sleeping_bag` → `ill_sleeping_bag`, Sleeping bags
- [x] `essential.swaddle` → `ill_swaddle`, Swaddles
- [x] `essential.blanket` → `ill_blanket`, Blankets
- [x] `essential.fitted_sheet` → `ill_fitted_sheet`, Fitted sheets
- [x] `essential.bedding` → `ill_bedding`, Bedding sets
- [x] `essential.duvet` → `ill_duvet`, Duvet
- [x] `essential.pillow` → `ill_pillow`, Pillow
- `essential.mattress_protector`, Mattress protectors: category drawing
- [x] `essential.comforter` → `ill_comforter`, Comforters
- [x] `essential.cuddly_toy` → `ill_cuddly_toy`, Cuddly toys
- [x] `essential.dummy` → `ill_dummy`, Dummies
- [x] `essential.night_light` → `ill_night_light`, Night light
- [x] `essential.baby_monitor` → `ill_baby_monitor`, Baby monitor
- [x] `essential.moses_basket` → `ill_moses_basket`, Crib or Moses basket
- [x] `essential.cot` → `ill_cot`, Cot
- [x] `essential.bed` → `ill_bed`, Child's bed
- `essential.cot_mattress`, Mattress: category drawing
- [x] `essential.mobile` → `ill_mobile`, Mobile
- `essential.room_thermometer`, Room thermometer: category drawing
- `essential.blackout_blind`, Blackout blind: category drawing

### Playtime

- [x] `essential.toys` → `ill_toys`, Toys
- [x] `essential.rattle` → `ill_rattle`, Rattles and grasping toys
- [x] `essential.play_mat` → `ill_play_mat`, Play mat
- [x] `essential.play_gym` → `ill_play_gym`, Play gym
- [x] `essential.books` → `ill_books`, Books
- [x] `essential.building_blocks` → `ill_building_blocks`, Building blocks
- [x] `essential.puzzle` → `ill_puzzle`, Puzzles
- [x] `essential.dolls` → `ill_dolls`, Dolls and figures
- [x] `essential.toy_vehicles` → `ill_toy_vehicles`, Toy vehicles
- [x] `essential.push_along_toy` → `ill_push_along_toy`, Push-along or pull-along toy
- [x] `essential.musical_toys` → `ill_musical_toys`, Musical toys
- [x] `essential.craft_supplies` → `ill_craft_supplies`, Craft supplies
- [x] `essential.board_games` → `ill_board_games`, Games
- [x] `essential.outdoor_toys` → `ill_outdoor_toys`, Outdoor toys
- [x] `essential.ball` → `ill_ball`, Balls
- [x] `essential.sand_toys` → `ill_sand_toys`, Sand toys
- [x] `essential.ride_on` → `ill_ride_on`, Ride-on toys
- [x] `essential.balance_bike` → `ill_balance_bike`, Bike
- [x] `essential.play_equipment` → `ill_play_equipment`, Play equipment
- [x] `essential.bouncer` → `ill_bouncer`, Baby bouncer

### Feeding

- [x] `essential.bottle` → `ill_bottle`, Baby bottles
- [x] `essential.teat` → `ill_teat`, Bottle teats
- `essential.bottle_brush`, Bottle brush: category drawing
- [x] `essential.steriliser` → `ill_steriliser`, Steriliser
- `essential.bottle_warmer`, Bottle warmer: category drawing
- `essential.formula_dispenser`, Formula dispenser: category drawing
- `essential.breast_pump`, Breast pump: category drawing
- [x] `essential.nursing_pillow` → `ill_nursing_pillow`, Nursing pillow
- [x] `essential.muslin` → `ill_muslin`, Muslin cloths
- [x] `essential.bib` → `ill_bib`, Bibs
- [x] `essential.weaning_bib` → `ill_weaning_bib`, Weaning bibs
- [x] `essential.plates_bowls` → `ill_plates_bowls`, Plates and bowls
- [x] `essential.cutlery` → `ill_cutlery`, Cutlery
- [x] `essential.cup` → `ill_cup`, Cups
- [x] `essential.water_bottle` → `ill_water_bottle`, Water bottle
- [x] `essential.high_chair` → `ill_high_chair`, High chair
- `essential.food_storage`, Food storage pots: category drawing
- [x] `essential.lunch_box` → `ill_lunch_box`, Lunch box
- `essential.feeding_accessories`, Feeding accessories: category drawing

### Travel and outings

- [x] `essential.pram` → `ill_pram`, Pram
- [x] `essential.stroller` → `ill_stroller`, Stroller
- [x] `essential.baby_carrier` → `ill_baby_carrier`, Baby carrier or sling
- [x] `essential.infant_car_seat` → `ill_infant_car_seat`, Infant car seat
- [x] `essential.child_car_seat` → `ill_child_car_seat`, Child car seat
- [x] `essential.booster_seat` → `ill_booster_seat`, Booster seat
- [x] `essential.car_accessories` → `ill_car_accessories`, Car accessories
- [x] `essential.changing_bag` → `ill_changing_bag`, Changing bag
- [x] `essential.portable_changing_mat` → `ill_portable_changing_mat`, Portable changing mat
- [x] `essential.travel_cot` → `ill_travel_cot`, Travel cot
- [x] `essential.rain_cover` → `ill_rain_cover`, Rain cover
- [x] `essential.footmuff` → `ill_footmuff`, Footmuff
- `essential.stroller_sunshade`, Stroller sunshade: category drawing
- `essential.stroller_accessories`, Stroller accessories: category drawing
- [x] `essential.backpack` → `ill_backpack`, Backpack
- [x] `essential.helmet` → `ill_helmet`, Helmet
- [x] `essential.sunglasses` → `ill_sunglasses`, Sunglasses
- `essential.reins`, Walking reins: category drawing
- [x] `essential.suitcase` → `ill_suitcase`, Children's suitcase

### Healthcare and hygiene

- [x] `essential.thermometer` → `ill_thermometer`, Thermometer
- [x] `essential.grooming_kit` → `ill_grooming_kit`, Grooming kit
- [x] `essential.nail_clippers` → `ill_nail_clippers`, Nail clippers
- [x] `essential.nasal_aspirator` → `ill_nasal_aspirator`, Nasal aspirator
- [x] `essential.hairbrush` → `ill_hairbrush`, Hairbrush
- [x] `essential.toothbrush` → `ill_toothbrush`, Toothbrush
- [x] `essential.toothpaste` → `ill_toothpaste`, Toothpaste
- [x] `essential.teething_ring` → `ill_teething_ring`, Teething rings
- [x] `essential.nappies` → `ill_nappies`, Nappies
- [x] `essential.reusable_nappies` → `ill_reusable_nappies`, Reusable nappies
- [x] `essential.wipes` → `ill_wipes`, Wipes and cotton wool
- [x] `essential.nappy_cream` → `ill_nappy_cream`, Nappy cream
- [x] `essential.changing_mat` → `ill_changing_mat`, Changing mat
- `essential.nappy_bin`, Nappy bin: category drawing
- [x] `essential.potty` → `ill_potty`, Potty
- [x] `essential.toilet_seat` → `ill_toilet_seat`, Toilet training seat
- [x] `essential.sun_cream` → `ill_sun_cream`, Sun cream
- [x] `essential.first_aid_kit` → `ill_first_aid_kit`, First aid kit
- `essential.medicine_syringe`, Medicine spoon or syringe: category drawing
- `essential.saline_drops`, Saline nose drops: category drawing
