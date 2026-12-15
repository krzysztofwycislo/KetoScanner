# CarbPeek

**Scan a product, see if it fits your diet.**

CarbPeek is a shopping assistant for people on a keto or low-carb diet. Point the camera at a barcode and get a
clear verdict, without reading the nutrition label in the shop aisle.

## What it does

- **Scan or type a barcode.** The product is looked up and rated against your diet profile.
- **A verdict with a reason.** Every product gets a clear verdict and the main reason behind it, for example that most
  of its energy comes from carbs.
- **Your diet.** Choose Strict keto, Keto or Low carb, or No diet to see products without a verdict. If you like,
  the product page opens right after a scan.
- **The macros at a glance.** Carbs, sugars, fibre, protein, fat and energy, per 100 g or per serving.
- **History and favourites.** Recent scans are grouped by day and searchable; favourites are grouped by food type.
- **This trip.** While you shop, the products you scanned in the last few hours stay one tap away.

## How products are rated

The rating looks at more than carbs per 100 g. It also weighs how much of the energy comes from carbs, sugars and a
realistic serving. Keto mode favours fat; low-carb mode is more relaxed.

CarbPeek is a shopping aid, not medical or dietary advice.

## Product data

Product information comes from [Open Food Facts](https://world.openfoodfacts.org), a free, collaborative database,
available under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/). Some products have
incomplete data; the app says so instead of guessing.

## Built with

Kotlin and Jetpack Compose on Android, with CameraX and ML Kit for barcode scanning. The core is kept platform-independent
for a future move to Kotlin Multiplatform. The repository also holds a Ktor server with its own copy of
the product data. The app asks this server first, and Open Food Facts directly when the server can't answer.

## Repository layout

- `mobile/` - the Android app, its own Gradle build (`./gradlew -p mobile assembleDebug`). `mobile/carbpeekapi` is the
  client for our server, `mobile/openfoodapi` the one for Open Food Facts. A debug build uses a local server when
  `mobile/local.properties` has `carbpeek.debugServerUrl`: `http://10.0.2.2:8080` on the emulator, or
  `http://localhost:8080` on a phone after `adb reverse tcp:8080 tcp:8080`.
- `server/` - the backend, a separate Ktor build (`./gradlew -p server test`).
- `shared/` - code used by both the app and the server, today the API contract (`./gradlew -p shared test`).
- `web/` - the static landing page for carbpeek.app.
