# Fuzzy GTA V Trainer & OpenIV (Android / Shizuku Non-Root)

Proyek Android Studio (Kotlin + Shizuku AIDL UserService) untuk target game **`com.thegwchr.fuzzy`** pada Android 11+ (Min SDK 30, `arm64-v8a`).

## Fitur Utama
1. **Integrasi Shizuku Non-Root (`UserService` AIDL)**
   - Akses baca/tulis langsung ke `/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/game/` tanpa root.
2. **OpenIV Android Manager**
   - File explorer langsung ke folder data game.
   - **RPF7 Inspector & In-Place Replacer** (`Rpf7Archive.kt`) untuk arsip `.rpf` unencrypted (`OPEN`/`NONE`) serta deteksi enkripsi `AES`/`NG`.
   - **Replace Mobil, Skin & Aset** dengan backup otomatis ke `fuzzy_openiv_backup/` + tombol Restore.
   - **Add-on DLC Installer**: memasang `dlc.rpf` ke `update/x64/dlcpacks/<nama>/`, memperbarui `dlclist.xml`, dan mendaftarkan nama spawn kendaraan/skin ke registry Add-on Trainer.
3. **Floating Overlay Trainer**
   - **Player**: Tambah Uang, Isi Nyawa & Armor Penuh, God Mode, Never Wanted.
   - **Vehicle**: Kategori Super, Sports, Muscle, SUV & Off-Road, Motorcycles, Emergency, Planes & Helis + **Tab Add-on** (otomatis & input manual).
   - **Weather**: 15 preset cuaca GTA V.
   - **Teleport**: 9 lokasi populer + Waypoint.
   - **Skin**: Karakter bawaan, NPC, Special + **Skin Add-on**.

## Cara Build Menjadi APK
### Opsi A — Tanpa PC (GitHub Actions)
1. Upload isi folder proyek ini ke repositori GitHub baru.
2. Buka tab **Actions** -> pilih workflow **Build FuzzyTrainerOpenIV Debug APK** -> klik **Run workflow**.
3. Setelah selesai, unduh file **`app-debug.apk`** dari bagian **Artifacts**.

### Opsi B — Android Studio
1. Ekstrak ZIP lalu buka folder `FuzzyTrainerOpenIV` di Android Studio (JDK 17, Android SDK 34).
2. Tunggu Gradle Sync selesai, lalu pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Catatan Teknis Penting (Shizuku Non-Root)
- **OpenIV (Replace & Add-on)** bekerja langsung menggunakan izin Shizuku non-root (`uid=2000`).
- **Trainer Real-time** mengirim perintah JSON melalui dua jalur:
  1. Local Unix Socket (`@fuzzy_trainer_ipc`) untuk eksekusi instan jika build game memiliki script/native hook ARM64.
  2. File antrean `/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/game/fuzzy_trainer_cmd.json` via Shizuku.
  Karena Android non-root memblokir `ptrace`/injeksi memori ke proses game lain, eksekusi efek real-time di dalam game tetap memerlukan modul script/native bridge di sisi game `com.thegwchr.fuzzy`.
