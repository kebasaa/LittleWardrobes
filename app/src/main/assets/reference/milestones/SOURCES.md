# Milestones: sources

Everything here was read on 2026-12-18. The app is published under the GPL-3.0, so values are in the files
only if they may be passed on under it or, for the WHO, by a decision of the publisher given below. The
rest is listed with the reason.

## Files

- `catalogue.csv`: the built-in milestones of `work_plan.md` B6. Keys are permanent: recorded
  milestones refer to them. `sort_order` is the display order within a domain, nothing more.
- `reference.csv`: ages in months. `source` is an ID from the table below. Three kinds that are never
  turned into each other: `WINDOW` (ages by percentile), `MOST_BY` (age at which at least the share
  `most_by_share` of children do it) and `MEDIAN_ONLY` (only `p50`). It may have no rows at all.
- Names and descriptions are our own and only in `res/values/strings_milestone_catalogue.xml`, found by
  the key. So are the name and the credit of each source.

## Decisions

| ID | Source | Terms | Decision |
|---|---|---|---|
| `cdc_ltsae_2022` | CDC, "Learn the Signs. Act Early." milestone checklists | US Government work, free to use with attribution and a notice | **Bundled** as `MOST_BY` |
| `who_mgrs_2006` | WHO Motor Development Study (MGRS), 2006 | © Taylor & Francis; WHO pages: non-commercial use only | **Bundled** as `WINDOW`: the bare numbers, by decision of the publisher |
| `ertem_2018` | Ertem et al. 2018, Lancet Global Health | CC BY 4.0 | **Bundled** as `MEDIAN_ONLY`, 19 milestones |
| `who_gsed_2023` | WHO Global Scales for Early Development, v1.0 | CC BY-NC-SA 3.0 IGO | **Not bundled**: not compatible with the GPL |
| `wordbank` | Wordbank (MacArthur-Bates CDI data) | CC BY 4.0, some datasets CC BY-NC 4.0 | **Not bundled**: no published value that fits |

## CDC: `cdc_ltsae_2022`

Centers for Disease Control and Prevention, "Learn the Signs. Act Early.", milestone checklists for 2, 4,
6, 9, 15, 18 and 30 months and 1 to 5 years, in the version of February 2022 as shown on 2026-12-18:
https://www.cdc.gov/act-early/milestones/index.html (each age has its own page there).

**Terms.** [Use of Agency Materials](https://www.cdc.gov/other/agencymaterials.html): most of the
information on the CDC website is in the public domain and may be used without permission, if the source is
named, no endorsement is implied, the content is not changed and it is said that the material is
available free of charge from the CDC. The checklist pages carry no copyright statement of a third
party. The CDC adds that US Government works can be protected outside the United States; it does not
limit its permission to the United States. We take only the age of a checklist and refer to the item;
photographs, videos and logos are not used. The article behind the checklists (Zubler et al. 2022,
Pediatrics, https://doi.org/10.1542/peds.2021-052138) belongs to the American Academy of Pediatrics and
nothing was taken from it.

**The credit and the notice** are the string `milestone_source_note_cdc_ltsae_2022`. The terms ask for
them to be shown prominently, so they belong wherever the values are shown.

**What the values mean.** The CDC placed each milestone at the well-child visit by which it expects at
least 75 % of children to do it, from published evidence and the authors' judgement
([Key points](https://www.cdc.gov/act-early/milestones/key-points.html)). So `most_by_share` is 0.75, and a
value says neither when children start nor where a normal range ends. The CDC says itself that the
checklists are not standards and not for diagnosis.

**Items used.** In the CDC's words, so that the match with our descriptions can be checked. Where an item
is on two lists in similar words (eating with the fingers), the earlier one is used.

| Key | CDC checklist (months) | CDC item |
|---|---|---|
| `gross.head_lift` | 2 | Holds head up when on tummy |
| `gross.head_steady` | 4 | Holds head steady without support when you are holding him |
| `gross.push_up_forearms` | 4 | Pushes up onto elbows/forearms when on tummy |
| `gross.push_up_arms` | 6 | Pushes up with straight arms when on tummy |
| `gross.roll_tummy_to_back` | 6 | Rolls from tummy to back |
| `gross.sit_propped` | 6 | Leans on hands to support herself when sitting |
| `gross.sit_alone` | 9 | Sits without support |
| `gross.sit_up` | 9 | Gets to a sitting position by herself |
| `gross.pull_to_stand` | 12 | Pulls up to stand |
| `gross.walk_holding` | 12 | Walks, holding on to furniture |
| `gross.first_steps` | 15 | Takes a few steps on his own |
| `gross.walk_alone` | 18 | Walks without holding on to anyone or anything |
| `gross.climb_furniture` | 18 | Climbs on and off a couch or chair without help |
| `gross.run` | 24 | Runs |
| `gross.kick_ball` | 24 | Kicks a ball |
| `gross.walk_stairs` | 24 | Walks (not climbs) up a few stairs with or without help |
| `gross.jump` | 30 | Jumps off the ground with both feet |
| `gross.catch_ball` | 48 | Catches a large ball most of the time |
| `gross.hop_one_foot` | 60 | Hops on one foot |
| `fine.open_hands` | 2 | Opens hands briefly |
| `fine.hands_to_mouth` | 4 | Brings hands to mouth |
| `fine.hold_toy` | 4 | Holds a toy when you put it in his hand |
| `fine.reach_grasp` | 6 | Reaches to grab a toy she wants |
| `fine.pass_hands` | 9 | Moves things from one hand to her other hand |
| `fine.rake` | 9 | Uses fingers to “rake” food towards himself |
| `fine.pincer_grip` | 12 | Picks things up between thumb and pointer finger, like small bits of food |
| `fine.put_in_container` | 12 | Puts something in a container, like a block in a cup |
| `fine.stack_two` | 15 | Stacks at least two small objects, like blocks |
| `fine.scribble` | 18 | Scribbles |
| `fine.turn_pages` | 30 | Turns book pages, one at a time, when you read to her |
| `fine.twist` | 30 | Uses hands to twist things, like turning doorknobs or unscrewing lids |
| `fine.draw_circle` | 36 | Draws a circle, when you show him how |
| `fine.pencil_grip` | 48 | Holds crayon or pencil between fingers and thumb (not a fist) |
| `fine.draw_person` | 48 | Draws a person with three or more body parts |
| `fine.write_letters` | 60 | Writes some letters in her name |
| `language.coo` | 4 | Makes sounds like “oooo”, “aahh” (cooing) |
| `language.turn_to_voice` | 4 | Turns head towards the sound of your voice |
| `language.sound_turns` | 6 | Takes turns making sounds with you |
| `language.raspberries` | 6 | Blows “raspberries” (sticks tongue out and blows) |
| `language.babble` | 9 | Makes a lot of different sounds like “mamamama” and “bababababa” |
| `language.responds_to_name` | 9 | Looks when you call her name |
| `language.understand_no` | 12 | Understands “no” (pauses briefly or stops when you say it) |
| `language.mama_dada` | 12 | Calls a parent “mama” or “dada” or another special name |
| `language.first_word` | 15 | Tries to say one or two words besides “mama” or “dada,” like “ba” for ball or “da” for dog |
| `language.three_words` | 18 | Tries to say three or more words besides “mama” or “dada” |
| `language.follow_request` | 18 | Follows one-step directions without any gestures, like giving you the toy when you say, “Give it to me.” |
| `language.point_in_book` | 24 | Points to things in a book when you ask, like “Where is the bear?” |
| `language.body_parts` | 24 | Points to at least two body parts when you ask him to show you |
| `language.two_words` | 24 | Says at least two words together, like “More milk.” |
| `language.fifty_words` | 30 | Says about 50 words |
| `language.two_step_request` | 30 | Follows two-step instructions like “Put the toy down and close the door.” |
| `language.ask_questions` | 36 | Asks “who,” “what,” “where,” or “why” questions, like “Where is mommy/daddy?” |
| `language.say_own_name` | 36 | Says first name, when asked |
| `language.conversation` | 36 | Talks with you in conversation using at least two back-and-forth exchanges |
| `language.sentence_four_words` | 48 | Says sentences with four or more words |
| `language.sing_rhyme` | 48 | Says some words from a song, story, or nursery rhyme |
| `language.tell_story` | 60 | Tells a story she heard or made up with at least two events. For example, a cat was stuck in a tree and a firefighter saved it |
| `language.rhymes` | 60 | Uses or recognizes simple rhymes (bat-cat, ball-tall) |
| `social.look_at_face` | 2 | Looks at your face |
| `social.first_smile` | 2 | Smiles when you talk to or smile at her |
| `social.laugh` | 6 | Laughs |
| `social.know_familiar` | 6 | Knows familiar people |
| `social.shy_with_strangers` | 9 | Is shy, clingy, or fearful around strangers |
| `social.miss_parent` | 9 | Reacts when you leave (looks, reaches for you, or cries) |
| `social.arms_up` | 9 | Lifts arms up to be picked up |
| `social.peekaboo` | 9 | Smiles or laughs when you play peek-a-boo |
| `social.wave` | 12 | Waves “bye-bye” |
| `social.clapping_games` | 12 | Plays games with you, like pat-a-cake |
| `social.clap` | 15 | Claps when excited |
| `social.show_object` | 15 | Shows you an object she likes |
| `social.affection` | 15 | Shows you affection (hugs, cuddles, or kisses you) |
| `social.point_to_ask` | 15 | Points to ask for something or to get help |
| `social.point_to_show` | 18 | Points to show you something interesting |
| `social.notice_feelings` | 24 | Notices when others are hurt or upset, like pausing or looking sad when someone is crying |
| `social.play_beside` | 30 | Plays next to other children and sometimes plays with them |
| `social.join_play` | 36 | Notices other children and joins them to play |
| `social.pretend_role` | 48 | Pretends to be something else during play (teacher, superhero, dog) |
| `social.comfort` | 48 | Comforts others who are hurt or sad, like hugging a crying friend |
| `social.take_turns` | 60 | Follows rules or takes turns when playing games with other children |
| `cognitive.follow_with_eyes` | 2 | Watches you as you move |
| `cognitive.discover_hands` | 4 | Looks at her hands with interest |
| `cognitive.explore_mouth` | 6 | Puts things in her mouth to explore them |
| `cognitive.look_for_dropped` | 9 | Looks for objects when dropped out of sight (like his spoon or toy) |
| `cognitive.find_hidden` | 12 | Looks for things he sees you hide, like a toy under a blanket |
| `cognitive.drink_held_cup` | 12 | Drinks from a cup without a lid, as you hold it |
| `cognitive.finger_feed` | 15 | Uses fingers to feed herself some food |
| `cognitive.drink_cup` | 18 | Drinks from a cup without a lid and may spill sometimes |
| `cognitive.use_spoon` | 24 | Eats with a spoon |
| `cognitive.undress` | 30 | Takes some clothes off by himself, like loose pants or an open jacket |
| `cognitive.pretend_play` | 30 | Uses things to pretend, like feeding a block to a doll as if it were food |
| `cognitive.solve_problem` | 30 | Shows simple problem-solving skills, like standing on a small stool to reach something |
| `cognitive.know_colour` | 30 | Shows he knows at least one color, like pointing to a red crayon when you ask, “Which one is red?” |
| `cognitive.dress` | 36 | Puts on some clothes by himself, like loose pants or a jacket |
| `cognitive.use_fork` | 36 | Uses a fork |
| `cognitive.name_colours` | 48 | Names a few colors of items |
| `cognitive.buttons` | 60 | Buttons some buttons |
| `cognitive.count_to_ten` | 60 | Counts to 10 |

**Without a value from any source:**
`gross.roll_back_to_tummy`, `gross.belly_crawl`, `gross.pedal`, `fine.use_scissors`, `cognitive.use_potty`, `cognitive.brush_teeth`.

## WHO Motor Development Study: `who_mgrs_2006`

WHO Multicentre Growth Reference Study Group. WHO Motor Development Study: Windows of achievement for six
gross motor development milestones. Acta Paediatrica Supplement 2006;450:86-95. Percentiles 1 to 99 are in
Table II (pages 91 and 92), also as
[WHO's own table](https://www.who.int/tools/child-growth-standards/standards/motor-development-milestones)
("Percentiles and mean in days and months").

**Terms.** The article says "© 2006 Taylor & Francis". The WHO tables carry no licence. The
[copyright notice](https://www.who.int/about/policies/copyright-notice) of the WHO website allows extracts
for research or private study, not for sale or with commercial purposes, and wants written permission for
other uses. The [dataset terms](https://www.who.int/about/policies/publishing/data-policy/terms-and-conditions)
allow use "for public health purposes" only, forbid most changes and can be withdrawn. The GPL allows any use,
selling included, so none of these terms fits. The WHO's R packages `anthro` and `anthroplus`, which are under
the GPL and from which `../growth/` is taken, do not contain the milestones.

**Decision (2026-12-18).** No permission was asked for or given. The publisher of the app decided to bundle
the bare numbers with their source, on the view that single measured facts are not protected by
copyright. Only 54 ages were taken (nine percentiles of six milestones): no text, table layout, figure or
confidence interval. To take the values out again, delete the `who_mgrs_2006` rows of `reference.csv` and
the two strings of the source; the app works without them. Permission can still be requested with the WHO's
[form](https://www.who.int/about/policies/publishing/permissions).

**What the values mean.** 816 healthy children in Ghana, India, Norway, Oman and the USA. The window from
the 1st to the 99th percentile is normal variation. The values are for boys and girls together, in months as
printed in Table II, unchanged. The table also has the 5th and 95th percentile, for which `reference.csv`
has no column. WHO's separate table of the windows rounds the 1st percentile of walking with assistance to
6.0; Table II has 5.9.

**The credit** is the string `milestone_source_note_who_mgrs_2006`.

**Milestones.** What the study asked for, in our words, from Wijnhoven et al. (2004), Assessment of gross
motor development in the WHO Multicentre Growth Reference Study, on the same WHO page:

| Key | The study's milestone |
|---|---|
| `gross.sit_alone` | Sitting without support: upright, head erect, for some seconds, arms not used for balance |
| `gross.stand_holding` | Standing with assistance: on both feet, holding a stable object with both hands, body not touching it, for some seconds |
| `gross.crawl` | Hands-and-knees crawling: stomach off the floor, at least three movements in a row, forward or backward |
| `gross.walk_holding` | Walking with assistance: at least five steps sideways or forward, holding a stable object |
| `gross.stand_alone` | Standing alone: on both feet, touching nobody and nothing, for some seconds |
| `gross.walk_alone` | Walking alone: at least five steps, touching nobody and nothing. The first three or four uncertain steps do not count; they are `gross.first_steps`. |

35 of the 816 children (4.3 %) were never seen crawling on hands and knees. Not crawling is
part of normal variation too.

## WHO Global Scales for Early Development: `who_gsed_2023`

[GSED package v1.0](https://www.who.int/publications/i/item/WHO-MSD-GSED-package-v1.0-2023.1) (2023), licence
CC BY-NC-SA 3.0 IGO, as for [all WHO publications](https://www.who.int/about/policies/publishing/copyright).
Its ban on commercial use is a restriction the GPL does not allow
([GNU licence list](https://www.gnu.org/licenses/license-list.html#CC-BY-NC)). **Option:** permission from
WHO. The package itself was not searched for ages of single items.

## Wordbank: `wordbank`

Frank, Braginsky, Yurovsky & Marchman (2017). Wordbank: An open repository for developmental vocabulary
data. Journal of Child Language 44(3), 677-694. https://wordbank.stanford.edu

**Terms.** [CC BY 4.0 unless stated otherwise](https://langcog.github.io/wordbank-datapage/faq.html), which
is compatible with the GPL; some contributed datasets are CC BY-NC 4.0 and would have to be left out.

**Why not used.** Wordbank publishes the size of the vocabulary at a given age, not the age at which a
milestone such as the first word is reached. Such an age would be our own calculation. Wordbank also
[calls its curves](https://langcog.github.io/wordbank-datapage/norms.html) a description of a convenience
sample and not norms. **Option:** a separate feature that compares the number of words.

## Ertem et al.: `ertem_2018`

Ertem IO, Krishnamurthy V, Mulaudzi MC, et al. (2018). Similarities and differences in child development from
birth to age 3 years by sex and across four countries: a cross-sectional, observational study. Lancet Global
Health 6(3), e279-e291, https://doi.org/10.1016/S2214-109X(18)30003-2. Not one of the sources planned in B6;
added on 2026-12-18 by decision of the user.

**Terms.** "Copyright © The Author(s). Published by Elsevier Ltd. This is an Open Access article under the CC BY
4.0 license." (page e279). CC BY 4.0 is
[compatible with the GPL](https://www.gnu.org/licenses/license-list.html#ccby). It asks for the authors, the
source, the licence and a note of changes: the string `milestone_source_note_ertem_2018`.

**What the values mean.** Medians of 4949 healthy children in Argentina, India, South Africa and Turkey, from
interviews with their caregivers. Half of the children do it earlier, half later. The paper gives no
percentiles for the range of children: the intervals in its Table 2 say how exact the median is. They must
not be shown as a window, so they are not in the file.

**Changed here:** a selection. Taken from Table 2 (pages e284 to e287), column "Total", unchanged, if

- the milestone means the same as ours, and
- the paper marks no difference between sexes or countries for it. With such a mark one median does not stand
  for all (taking off clothes: 9 months in South Africa, 24 in Argentina).

Left out for the meaning, for example: "one meaningful word" (may be a name for a parent, ours may not),
"stands alone momentarily" (ours is for several seconds) and "toilet trained during the day" (ours is using the
potty at all).

| Key | Median (months) | No. in Table 2 | The study's milestone, in our words |
|---|---|---|---|
| `gross.head_steady` | 2.1 | 45 | Head held steady and upright |
| `gross.sit_alone` | 6.5 | 50 | Sitting without support |
| `gross.pull_to_stand` | 8.5 | 51 | Pulling up to stand by holding on |
| `gross.walk_holding` | 9.7 | 52 | Walking while holding on |
| `gross.walk_alone` | 12.9 | 54 | Walking alone |
| `gross.kick_ball` | 13.9 | 55 | Kicking a ball or something else |
| `fine.pass_hands` | 5.6 | 63 | Moving objects from hand to hand |
| `fine.pincer_grip` | 9.4 | 65 | Picking up small things with thumb and index finger only |
| `fine.scribble` | 13.5 | 66 | Scribbling, pencil or stick held in any way |
| `language.coo` | 1.1 | 3 | Vowel sounds |
| `language.babble` | 6.3 | 7 | Repeating syllables |
| `language.two_words` | 21.1 | 17 | Two-word sentences |
| `language.first_sentence` | 24.9 | 19 | Sentences of at least three words |
| `social.first_smile` | 0.6 | 70 | Smiling back when a caregiver approaches playfully |
| `social.laugh` | 2.8 | 4 | Laughing aloud |
| `social.shy_with_strangers` | 6.0 | 75 | Recognising strangers: caution, shyness, turning away |
| `cognitive.explore_mouth` | 3.6 | 83 | Bringing toys or objects to the mouth |
| `cognitive.discover_hands` | 3.9 | 84 | Looking at their own hands |
| `cognitive.finger_feed` | 8.6 | 98 | Feeding themselves with the fingers |
