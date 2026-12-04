# SLADE Mobile (Android)

Manajer arsip Doom untuk Android, terinspirasi dari [SLADE](https://github.com/sirjuddington/SLADE).
Ditulis ulang dengan Kotlin + Jetpack Compose (bukan port langsung kode C++/wxWidgets).

- Android 6.0+ (API 23)
- Lisensi: GPL v2 (sama dengan SLADE), lihat `LICENSE`

## Fitur v0.1
- Buka/simpan WAD (IWAD/PWAD) dan PK3/ZIP
- Buat arsip baru
- Daftar entri + pencarian
- Tambah entri dari file, hapus, ganti nama, ekspor, urutkan (WAD)
- Pratinjau: gambar Doom (patch), flat, PNG/JPG/GIF/BMP, teks, hex dump (palet dari PLAYPAL)

## Build
Push ke GitHub; workflow `.github/workflows/build.yml` menghasilkan APK debug
di tab **Actions > Build APK > Artifacts**.

Build lokal: `gradle assembleDebug` (butuh JDK 17 dan Android SDK 34).

## Batasan
- Seluruh arsip dibaca ke memori: file sangat besar (ratusan MB) bisa gagal.
- Belum ada: map editor, editor tekstur, konversi format gambar, pratinjau audio/musik,
  format arsip lain (GRP, PAK, 7z, dll).
