# Boora's phone test, 2.16.0 to 2.16.5 (Dec 17)

Every finding from the one-by-one review on Boora's own phone, with where it stands.
"2.16.7" = fixed in the test build already on `testing`. "fix-batch-2" = fixed on the local
branch `claude/fix-batch-2` (not pushed yet). "UI/UX" = needs the UI/UX thread to decide the design.

## Review progress

| Build | Item | Result |
|---|---|---|
| 2.16.0 | 1 Burger lettuce wrap, no mayo | not confirmed yet |
| 2.16.0 | Log vs scale | not confirmed yet |
| 2.16.0 | 2 Country | ok in Canada |
| 2.16.0 | 3 Fill missed days | needs a run on the Pixel 7 |
| 2.16.1 | 4, 5 | ok |
| 2.16.2 | 6a Your bowl | was not ok on Indian Dishes (J), ok on "Dal (lentil curry)" |
| 2.16.2 | 6b, 7 | ok |
| 2.16.3 | 9 Beer brands | ok; 9b partly (U) |
| 2.16.3 | 8 Meal ideas | show up; tapping an idea (− / +) and Undo not checked yet |
| 2.16.5 | 10 bottom bar, 11 favourites More/Edit/Hide, 12 Progress colours, 13 Nutrients card | not tested yet |

## Findings

| | Finding | Status |
|---|---|---|
| A | Outside Canada/US, Canadian menus show with no warning | fix-batch-2: "CA version" tag and a line "Plate has no menus for India yet…" |
| B | Favourites circles don't name the food | 2.16.7 |
| C | Milk search: long official names, odd milks first | order in 2.16.7; simple names / "Show more" UI/UX |
| D | "Milk, dry whole" shown as a drink in ml | 2.16.7 |
| E | "Enter exact ml/grams" should look like a button and open in place | UI/UX |
| F | Milk kinds as buttons, remember the last pick | UI/UX |
| G | Snacks named after a drink treated as drinks (Chef Kim, 1,494 kcal) | 2.16.7 |
| H | Move menu same colour as the sheet | fix-batch-2: own colour and outline (not yet seen on a screen) |
| I | "Remove from snacks" dark red on dark | fix-batch-2: theme's red, a light red in dark mode (not yet seen on a screen) |
| J | + My bowl missing on Indian Dishes | 2.16.7 |
| K | "daal" shows "Apple Turnovers Deal" first | 2.16.7 |
| L | Moong Dal says "this restaurant doesn't publish" | 2.16.7 |
| M | 15 amount choices on dal, three equal 250 g | UI/UX (one 250 g fewer in 2.16.7) |
| N | 1 cup dal 200 g vs 250 g | 2.16.7 (250 g, same calories per cup) |
| O | "+ My bowl" vanishes after the first bowl | fix-batch-2: "+ Bowl" stays (up to 4), and a new bowl no longer replaces the Katori |
| P | No way to say 2 katoris | UI/UX ("How many?") |
| Q | Add food page: one style, better order | UI/UX |
| R | "Which beer?" picker, plain Wine/Whisky/Vodka/Rum/Gin/Cooler/Cider, brands last | UI/UX; order not decided |
| S | Beer sizes: all four, open on the listed size, bottle drawn as a bottle | opening size in 2.16.7; rest UI/UX |
| T | "Did you mean melon?" though Molson was found | 2.16.7 |
| U | Label form: "Save and add" off the bottom of the screen | fix-batch-2, checked on an emulator: whole window now used; the homemade builder had the same cut-off, fixed too |
| V | Serving "per 100 g" button; clearer names | fix-batch-2: "My label says per 100 g", "Add this food", "Fix the number" |
| W | Barcode fallbacks (own labels, USDA, beer per barcode, Open Food Facts upload) | idea only |
| X | Suggestions that learn time of day and home/out | question open: next build or #justthinking |
| Y | Ideas: 2000 g dessert, "Last night's dinner: Banana", restaurant food under "dishes you already cook" | batches 2.16.7; fix-batch-2: banana alone isn't dinner, title says "From what you cook, and Plate's home recipes", favourites keep restaurant orders |

Found while testing the fixes (fix-batch-2 unless noted):

- 2.16.6 crashed on opening on every phone (step counter read too early). Fixed in 2.16.7.
- Typing a barcode that isn't found said "Try Create instead" with no button. It now opens the same "Add this food" step as a scan.
- A dal logged before 2.16.6 (counted "1 ×") would come back in ideas as 1 g. Now read as 1 cup.
- Home dishes like Moong Dal showed "CA version" for US users. Removed.
- Status bar icons were white on cream on the full-screen pages. Now dark on the light theme.
- Setup: "Check the highlighted fields" when the empty field (name) is scrolled off the top. 2.16.10: Save scrolls to the first wrong field and names it.

## Boora's retest on 2.16.8 (Dec 18)

Passed on the phone: typed barcode → "Add this food" (V); label form "Save and add" on screen and
"per 100 g / ml" (U, V); Molson opens on Bottle 341 ml, no "melon" (S, T); Moong Dal 1 cup 250 g,
Katori, "+ Bowl" stays (J, L, N, O); milk sheet; favourites named (B); Forecast maths matches the scale.
Already fixed in 2.16.9 when found: "mong dal" → "Did you mean long dal?", keyboard covering results,
"Your usual" chip on recipes, "2½ medium banana".

| | Finding | Status |
|---|---|---|
| Z | Search: "Made by you" dishes first even when the word is only an ingredient ("milk") | 2.16.10: first only when the name starts with it or has every word; otherwise after the main matches |
| AA | Home recipe sheet doesn't say what you need to cook it | 2.16.10: "What you need (for 4)" list |
| AB | Banana under "Not sure what to make?" as "your usual" | 2.16.10: fruit and raw foods on their own left out of ideas, kept in favourites |
| AC | "Not sure what to make?" looks tappable but is a heading | UI/UX (Q) |
| AD | Dal (lentil curry) "1 bowl · 200 g" next to "1 cup · 250 g" | UI/UX (M) |
| AE | Milk kinds as a drop-down on the milk sheet | #justthinking (F) |

Still to test on the phone: 4 homemade builder bottom, 6 Move menu / Remove in dark mode (H, I),
7 Nutrients card, 9 idea − / + and Undo, 10–13, burger lettuce wrap, fill missed days.

## Phone test steps for the build after 2.16.7

For whoever drives the phone. Boora's Pixel 7 is `adb -s 10.0.0.225:5555` (it also shows as
`36151FDH20008X` over USB; always pass `-s`). Install from the Update card, not adb, so the
real update path is tested. Don't log made-up food into Boora's diary: remove anything you add.

1. Open Plate. It must open with no crash.
2. Add food → barcode → close the camera → "Type the number" → 062067376191 → Look up.
   Expect: "isn't in Open Food Facts yet" with "Add this food" and "Fix the number".
3. "Add this food". Expect "Save and add" fully on screen, also with the keyboard open.
   Tap "My label says per 100 g": the serving becomes 100. Back out without saving.
4. Add food → Homemade. Scroll to the end: "Save and add 1 cup" must be fully visible. Back out.
5. Search "moong dal" → Moong Dal. Expect 1 cup · 250 g, the Katori, "+ Bowl", and no "CA version".
   "+ Bowl" suggests the name "Bowl", not "Katori". Cancel.
6. Open any food already logged today → "Move to another meal": menu has its own colour and an outline.
   In dark mode, "Remove from …" is readable. Don't move or remove anything.
7. Then the review items still open: 8 (idea − / + and Undo), 10–13, 1, log vs scale, 3.
