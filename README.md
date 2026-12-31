# Plate

**Track calories and macros by portion — no account, no weighing, everything stays on your phone.**

Built for Canadian foods and restaurants, plus the home food that actually gets eaten: dal, sabzi, roti meals, chai, shakes, and leftovers.

<p align="center">
  <a href="https://raw.githubusercontent.com/mrboora04/Plate/main/release/Plate.apk"><img src="https://img.shields.io/badge/Download_Plate_for_Android-brightgreen?logo=android&style=for-the-badge" width="720" alt="Download Plate for Android"></a>
</p>

<p align="center">
  Android 8.0+ · Works offline · Light and dark themes · <a href="https://mrboora04.github.io/Plate/">Share page</a>
</p>

<p>
  <img src="docs/screenshots/today.png" width="24%" alt="Today screen">
  <img src="docs/screenshots/add_food.png" width="24%" alt="Add food screen">
  <img src="docs/screenshots/progress.png" width="24%" alt="Progress screen">
  <img src="docs/screenshots/profile.png" width="24%" alt="Profile screen">
</p>

## What you can do

### Log food fast

- Daily calorie and macro target, set to your goal
- Food diary with a portion helper — spoons, cups, glasses, or your hand
- Search 6,000+ Canadian foods, or scan a barcode
- Scan a nutrition label, or share a screenshot of a delivery order; the text is read on your phone
- Browse 16 Canadian restaurant menus (3,300+ items)

### Build what you made

- Make-it-yourself builders: shake, pizza, chai & coffee, roti meal, sandwich, eggs, and rice bowl
- Type what went in — for example, "party size cheese pizza with paneer and onion" or "1 banana, 30 g berries, a spoon of peanut butter, 400 ml milk" — or pick it, and see the math
- Builders save as one item, so logging it again is one tap

### Track the rest of the day

- Water by your own bottle, glass, or cup — one tap each, also from the home-screen widget
- Weight, with a progress chart
- A step-by-step weight forecast on Profile from the days you logged and how active you are
- Your usual steps from Health Connect, if you allow it, to set your daily target
- Selfie of the day (camera only): blurred until you tap it, before/after compare, optional screen lock

## Install

Plate is not on the Play Store yet, so Android will warn you — that warning appears for every app installed outside a store, not just Plate.

1. Tap the download button above to get `Plate.apk` (Android 8.0+). It comes from this repository, and the app's source code is here to read.
2. Open the file. If Android asks, allow your browser or Files app to install unknown apps, then tap **Install**. Play Protect may ask you to confirm — choose **Install anyway** only if you downloaded Plate from this page.
3. Updates keep your diary: Plate checks this repository for a new version, verifies the download's SHA-256 before installing, and Android asks you to confirm every update. The installer file is deleted automatically after the update; older Plate installers in Downloads can be removed from Profile → Clean up old Plate installers.

Why Plate asks for permissions: **internet** for online food search, barcode lookup, menu and update checks; **camera** to scan barcodes and nutrition labels; **steps** (Health Connect, only if you turn it on) to see how active you usually are; **notifications** to tell you when a requested food is added or an update is ready; **install packages** only to install Plate's own updates, with Android asking you each time. See [PRIVACY.md](PRIVACY.md).

## Test Plate in 5 minutes

New tester? This is the whole ask:

1. Install Plate (above) and set your goal — about a minute.
2. Log one restaurant item from a Canadian menu.
3. Log one homemade dish (try a builder: chai, roti meal, or shake).
4. Scan one barcode from your kitchen.
5. Tell us what confused you: open a [bug report](../../issues/new?template=bug_report.yml) with your phone model, Android version, and Plate version (Profile screen), or email [booraparth@muse.ai](mailto:booraparth@muse.ai?subject=Plate%20feedback).

Screenshots above are from the current release; features in testing may look slightly different.

## Privacy

- No account. Your diary, weight, water, workouts, and steps stay on your phone.
- Selfie-of-the-day photos never leave your phone and are left out of backups.
- Labels and order screenshots are read on your phone. The pictures aren't kept or sent.
- Plate works offline. The network is used for online food search and barcode lookup, menu and update checks, and food requests you choose to send. Full details: [PRIVACY.md](PRIVACY.md).

## Request a food or restaurant

Can't find a food or a restaurant? Use **Request it** in the app, or email [booraparth@muse.ai](mailto:booraparth@muse.ai?subject=Plate%20food%20request) with the name and, if you have it, a photo of the label or menu. Restaurant requests get the whole menu added, not just one item.

## Data and licences

- Contains information licensed under the [Open Government Licence – Canada](https://open.canada.ca/en/open-government-licence-canada): Health Canada, *Canadian Nutrient File, 2026*.
- Restaurant menus come from each chain's official Canadian nutrition info, with sources in `canada_restaurants.csv`. Restaurants that publish none (e.g. Amaya) are marked as estimates and shown with ≈. Plate isn't affiliated with any restaurant.
- Also uses USDA [FoodData Central](https://fdc.nal.usda.gov) (public domain) and [Open Food Facts](https://world.openfoodfacts.org) (Open Database License).

Calorie targets are estimates, not medical advice.

## For developers

```bash
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest   # tests, and renders docs/screenshots/*.png
```

**Releasing an update:** bump `versionCode` and `versionName` in `app/build.gradle.kts`, write two or three lines in `release/next-notes.md` (each starting with `- `), and push to `main`. GitHub Actions then tests, builds and signs Plate with the release key (kept only in the repo's encrypted secrets), checks the signature against `release/signing-cert-sha256.txt`, and publishes `release/Plate.apk` and `release/latest.json`. Installed copies then show the Update badge. Pushes that don't raise the version only run the tests.

## Licence

Plate's code is licensed under the [Apache License 2.0](LICENSE). Food data keeps the licences listed above.
