---
parent: "[[Mobile app]]"
order: 3
---
# General

Kotlin and Compose for Android 7 and newer. Data stays on the phone, the app asks only for the camera and the internet, and saved products open offline.

## Technology

Kotlin, Jetpack Compose, Koin, Room and DataStore, for Android 7 and newer. Every library must work with Kotlin Multiplatform, or sit behind an interface.

- Folder `mobile/`, package `app.carbpeek`.
- Each feature is split into `api`, `domain`, `data` and `ui`. The rules don't depend on Android.

## Data on the phone

History, favourites and the products looked up in a Room database; the diet, the app ID and a few hints in DataStore. Reports waiting to be sent keep their photos in a folder of their own. Updates keep all of it.

## Privacy and permissions

Only the camera and the internet. No account, no analytics, no advertising ID. Only barcode lookups and the reports a user sends leave the phone.

## Offline

History, favourites and products looked up before still open. A new lookup needs the internet, and a report waits until there is a connection.

## Next

The "please update" card, the app ID in About, and later Kotlin Multiplatform and iOS.
