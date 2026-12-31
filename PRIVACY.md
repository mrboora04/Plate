# Plate privacy

Plate has no account and no analytics. Your food diary, weight, water, workouts, steps, goals, and profile stay on your phone.

## What never leaves your phone

- Your diary, weight, water, workouts, and goals
- Your steps. If you allow it, Plate reads your daily steps from Health Connect and nothing else, and it never writes there. It reads them again when it needs them and doesn't keep the daily counts; it keeps only the activity level and the extra calories worked out from them
- Label pictures and order screenshots. The text is read on your phone, and the picture isn't kept
- Selfie-of-the-day photos — they are also excluded from Android cloud backups and device-transfer copies
- Your food requests list (the request itself is only sent if you choose to email it, below)

Android's own backup may copy other app data to your Google account if you have device backup turned on; that is between you and Google, and selfies are excluded from it.

## When Plate uses the network

Plate works offline. It connects only for these things:

1. **Online food search** — when you search beyond the foods already on your phone, your search words are sent to [Open Food Facts](https://world.openfoodfacts.org) and [USDA FoodData Central](https://fdc.nal.usda.gov) to find matching products.
2. **Barcode lookup** — when you scan a barcode, the barcode number is sent to Open Food Facts to fetch that product. The scan itself happens on your phone, with Google's barcode reader.
3. **Menu updates and food lists** — about once a day (hourly while a food request of yours is waiting), Plate checks this GitHub repository for an updated restaurant-menu file and downloads it if it changed. If you add a country or state under Your foods, its food list is downloaded from here too. No personal data is sent; GitHub sees the request like any file download.
4. **App updates** — Plate checks this repository for a newer version. If you tap Update, it downloads the installer from here, verifies its SHA-256, and Android asks you to confirm the install.
5. **Food requests** — if you tap to send a request, your email app opens with the food or restaurant name and details you typed, addressed to booraparth@muse.ai. Nothing is sent until you send that email yourself, and it comes from your own email address.

6. **Crash reports**: if Plate closes unexpectedly, it asks whether to send a report. It opens in your email app with the error, the screen, and your phone model, and no food, weight, or photos. Nothing is sent until you send it.
7. **Google's text and barcode readers** are part of Google Play services on your phone. They may download their model from Google and send Google technical data about how they run, but not your pictures.

Dishes you share with a friend go through the app or code you pick, only when you share them.

As with any internet connection, the services above can see your IP address when your phone contacts them. Plate sends no advertising ID, no device fingerprint, and no usage tracking.

## Permissions

- **Internet** — the connections listed above.
- **Notifications** — to tell you when a food you requested has been added, or an update is ready. You can decline; Plate still works.
- **Camera**: to scan barcodes and nutrition labels inside Plate. Selfies use your camera app.
- **Steps (Health Connect)**: only if you turn on steps in Profile. You can turn it off there or in Health Connect.
- **Install packages** — only to install Plate's own updates from inside the app. Android asks you to confirm every install.

Plate does not ask for location, contacts, or microphone permission.

## Questions

Email [booraparth@muse.ai](mailto:booraparth@muse.ai?subject=Plate%20privacy) or open an issue in this repository.

Calorie targets in Plate are estimates, not medical advice.
