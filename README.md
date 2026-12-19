# OPD Drug Directory

A fast, offline Android app for quickly looking up drugs, diseases and symptoms during outpatient clinic work, and for linking them together in your own personal notes.

## What it does

You type a disease, drug or symptom and the app instantly shows what you have linked to it, plus second-level connections grouped by the item that links them. It also ships with a built-in reference list of drug-disease indications so you can look things up without entering anything first. Everything works without an internet connection.

## Key features

- Instant search across diseases, drugs and symptoms, with recent searches
- Personal keyword links you create yourself (for example a brand name linked to a generic or a disease)
- Built-in reference of drug-disease indications from PharmacotherapyDB (public domain, CC0): class 1 = disease-modifying, class 2 = symptomatic (not a first/second-line ranking; mostly US data on chronic diseases)
- Custom tags such as Pedia, ENT or Cardiology to group your keywords
- Photos of drug packs, taken with the phone camera
- Backup and restore: a quick backup (keywords and links, `.json`) or a full backup with photos (`.zip`), saved wherever you choose, such as Google Drive
- Light and dark themes

## Download and install

Download the latest APK from the [latest release](https://github.com/drajaytripathi/opd-drug-directory/releases/latest) (currently version 1.004) and open it on your phone. Requires Android 8.0 (API 26) or newer. You may need to allow installs from your browser or file manager.

## Tech stack

- Kotlin, a thin native Android shell around a WebView
- The user interface and logic are a single HTML/JavaScript page bundled in the app assets
- Gradle (Kotlin DSL), Android Gradle Plugin, compile/target SDK 37

## How to build

Requires JDK 17 and the Android SDK.

```
./gradlew assembleDebug
```

The APK is produced under `app/build/outputs/apk/debug/`. To regenerate the bundled reference data from the public-domain source file in `tools/data`:

```
node tools/make_reference.js
```

## Project structure

```
app/src/main/java/.../MainActivity.kt   WebView shell: file storage, camera, backups
app/src/main/java/.../CameraProvider.kt Hands the camera app a file for the photo
app/src/main/assets/index.html          The whole app interface and logic
app/src/main/assets/reference.js        Generated drug-disease reference data
tools/                                  Script and source data for the reference list
```

## Privacy and data

Your keywords, links, tags and photos are stored only in the app's private storage on your phone (`data.json` and a `photos` folder). The app declares no internet permission and does not send data anywhere. Backups are files you create and save yourself. This is a memory aid and reference tool, not a substitute for clinical judgement or prescribing information.

## License

All rights reserved.
