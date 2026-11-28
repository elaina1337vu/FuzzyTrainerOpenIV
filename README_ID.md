# OpenIV GTA V Mods Manager — Fuzzy target project

Source project Android Studio (Java), target package `com.thegwchr.fuzzy`.

## Target game
- Package: `com.thegwchr.fuzzy`
- Target versions requested: `1.61.1` and `1.73.0`
- The app reads the version actually installed using PackageManager. The user's screenshot showed an APK file labeled 1.73.0 in Downloads while the installed app was 1.61.1 (2); those are reported separately.

## Current source features
- GTA V Fuzzy package/version detection.
- SAF folder selection and persistent read/write permission for a user-selected workspace.
- Workspace folders `OpenIV_Mods_Enabled` and `OpenIV_Mods_Disabled`.
- Basic file import and moving files between workspace folders.
- Shizuku service detection and permission request flow.
- Read-only RPF7/OPEN archive viewer: reads header and TOC, lists directories and files, and can open nested unencrypted binary `.rpf` archives.
- Basic raw-DEFLATE extraction is implemented internally for unencrypted binary entries; the UI currently uses it only to materialize nested `.rpf` files into app cache.
- Verified backup workflow for the currently selected RPF: copies the original SAF document to a user-chosen destination, then reopens the copy and compares byte count plus SHA-256. This is a standalone backup operation; it does not modify the source archive.
- Resource candidate pre-check: for an RSC entry, the UI can select a candidate file and validate its 16-byte RSC7 wrapper plus `.yft`/`.ytd` extension match.
- Replacement staging export: after the extension/header pre-check passes, the user can export the selected candidate as a separate `.staged` document through SAF. The app reopens the staged document and compares byte count plus SHA-256. This creates a verified standalone candidate copy; it does not inject or replace bytes inside the RPF archive.
- Resource TOC metadata: RSC entries now retain their SystemFlags and GraphicsFlags from the RPF table for inspection by future resource tooling.

## RPF sample inspected for development
The uploaded `dlc.rpf` was independently parsed by the included `Rpf7Reader`:
- RPF7 header (`7FPR` byte order), 27 TOC entries, 337-byte name table.
- TOC encryption marker: `OPEN` (unencrypted TOC).
- The archive contains root `content.xml`, `setup2.xml`, a `data/` folder with five `.meta` files, and an `android/` folder.
- `android/vehiclemods/17xmax_mods.rpf` is present.
- `android/vehicles.rpf` is a nested RPF7 archive (188,739,584 bytes) with three resource entries: `17xmax.yft`, `17xmax.ytd`, and `17xmax_hi.yft`.
- The archive listing also includes language `.rpf` entries under `android/data/lang/`.

This is a source-derived listing for the supplied sample only; other DLC packs may have different structures.

## Backup workflow limitations
- Backup verification depends on the selected SAF provider allowing the destination to be reopened after writing.
- If verification fails, the destination copy should not be used; the app logs the failure but does not automatically delete user-selected documents.

## RPF viewer limitations
- Only RPF7 archives with `NONE` or `OPEN` TOC markers are currently supported by the viewer.
- AES/NG-encrypted TOCs and encrypted per-file entries are not supported.
- Resource (`RSC`) entries are listed; their SystemFlags and GraphicsFlags are retained for inspection, but page reconstruction and full RSC decoding are not implemented.
- The new YFT/YTD candidate check validates only the RSC7 wrapper signature and extension match. It is not a YFT/YTD editor and does not validate internal geometry, textures, skeletons, or game compatibility.
- No in-place archive modification or RPF rebuild has been implemented. The new staging action is a separate verified candidate export, not an RPF replacement; no archive bytes are changed.
- The viewer is read-only: it does not modify the selected source archive.

## File access and game integration limitations
- SAF operations work only within the folder explicitly selected by the user. This workspace is not assumed to be the game's live DLC folder.
- Shizuku integration currently checks service/permission state only; a Shizuku UserService for private game-folder operations is not implemented.
- The app does not patch the game APK or bypass Android protections.
- Mod compatibility with GTA V Fuzzy must be verified per game build and DLC structure. A valid PC RPF does not automatically guarantee that the Android port can load it.

## Development increment — resource pre-check
- Added `ResourceAssetInspector` to classify common RAGE asset extensions and read the 16-byte RSC7 wrapper header.
- Added a `Check` action for RSC entries in the RPF viewer. It asks for a candidate file, checks the RSC7 signature and whether `.yft`/`.ytd` matches the target extension, then displays the metadata.
- This is a safe validation step toward RPF Replacer and YFT/YTD tooling, not the completed editor/decoder.

## Build APK
1. Open this folder in Android Studio.
2. Install Android SDK Platform 35.
3. Allow Gradle to download Android Gradle Plugin 8.7.3, AndroidX, and Shizuku API dependencies.
4. Run Gradle Sync, then Build > Build Bundle(s) / APK(s) > Build APK(s).

The APK has not been compiled in this environment because Android SDK/Gradle are not available here.

## References
- Shizuku API: https://github.com/RikkaApps/Shizuku-API
- RPF7 layout and CodeWalker implementation: https://github.com/dexyfex/CodeWalker/blob/master/CodeWalker.Core/GameFiles/RpfFile.cs


## Development increment — replacement staging
- Added a `Stage verified copy` action after a candidate passes the RSC7 wrapper and YFT/YTD extension checks.
- The candidate is copied to a user-selected SAF document with a `.staged` suffix.
- The destination is reopened and checked against the source using byte count and SHA-256.
- This is a safe handoff artifact for later archive-writer work. It is not yet a functioning RPF Replacer or Builder.

## Development increment — RPF build-plan manifest
- Added an SAF export action that writes a CSV inventory of the currently opened RPF entries.
- Fields include path, type, TOC entry index, data offset, stored/unpacked sizes, encryption/compression markers, and RSC SystemFlags/GraphicsFlags.
- This is a deterministic build-planning/audit artifact for future writer validation. It is NOT an RPF Builder and does not modify or create an RPF archive.
- A real RPF writer remains blocked on verified TOC serialization, name-table rebuilding, block alignment, compression policy, RSC resource preservation, and round-trip tests against independent readers.

## Validation run — supplied sample `dlc.rpf`
- Compiled the standalone Java RPF reader and resource-header inspector with `javac` successfully.
- Opened the supplied 188,760,576-byte sample: RPF7, OPEN TOC marker, 27 raw TOC entries, 26 flattened visible entries.
- Opened nested `android/vehicles.rpf`: 4 raw TOC entries, 3 visible resource entries (`17xmax.yft`, `17xmax.ytd`, `17xmax_hi.yft`). The RPF TOC reports resource flags for those entries.
- This validates the read-only parser against this supplied sample only. It does not validate all RPF variants, resource page decompression, or write/rebuild behavior.
- Android application build was not run: Gradle and Android SDK are not installed in this environment.

## Development increment — Trainer Phase 1 (profile UI)
- Added a dedicated Trainer screen reachable from the main Mod Manager.
- Added local profile switches for player, vehicle, and world preferences. Values persist using Android SharedPreferences and can be reset.
- The Trainer screen explicitly reports that it is not connected to the running game. These switches only save configuration; they do not change gameplay yet.
- No process-memory access, game patching, or unverified offsets are used.
- Next implementation gate: identify a supported runtime interface for each exact Fuzzy build (1.61.1 / 1.73.0), then test a harmless read-only handshake before enabling any game-affecting feature.

## GitHub Actions — otomatis build Debug APK
Workflow tersedia di `.github/workflows/debug-apk.yml`.

Pemicu:
- Push ke branch `main`.
- Pull request menuju branch `main`.
- Manual melalui tab **Actions** → **Build Debug APK** → **Run workflow**.

Workflow menggunakan JDK 17, Gradle 8.9, Android SDK Platform 35 dan Build Tools 35.0.0, lalu menjalankan `:app:assembleDebug`. Jika berhasil, file APK diunggah sebagai artifact bernama `OpenIVGtaVMods-debug-apk` selama 14 hari.

Cara mengambil APK:
1. Buka repositori GitHub dan pilih tab **Actions**.
2. Buka workflow **Build Debug APK** dan pilih run terbaru yang berstatus berhasil.
3. Di bagian **Artifacts**, unduh `OpenIVGtaVMods-debug-apk`.
4. Ekstrak ZIP artifact untuk mendapatkan APK debug.

Catatan: workflow ini menghasilkan **debug APK**, bukan release APK bertanda tangan untuk distribusi. Workflow pertama kali dijalankan setelah source di-push ke GitHub. Kegagalan build akan terlihat pada log langkah **Build debug APK**.
