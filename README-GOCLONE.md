# G'Oclone (nama kerja sementara)

Aplikasi clone container Android ringan: tanpa iklan, tanpa tracker,
tanpa akun/server. UI Bahasa Indonesia, arm64-v8a saja.

## Basis

Fork dari MaxCloner (https://github.com/ashiquesheriefofficial-max/MaxCloner),
yang merupakan turunan NewBlackbox (https://github.com/ALEX5402/NewBlackbox)
dan engine BlackBox. Lisensi Apache-2.0, lihat `LICENSE` dan `NOTICE`.

Perubahan G'Oclone dari basis:

- Modul `app` diganti UI minimal (daftar clone, tambah, buka, hapus).
- `LogSender` dan seluruh jalur upload log ke server eksternal dihapus
  dari engine, bukan hanya dimatikan.
- `allowBackup=false`, arm64-v8a saja, package `go.oclone`.
- APK uji ditandatangani debug key.

## Batasan yang diketahui

- targetSdk 28 (kebutuhan engine): sideload saja, tidak bisa Play Store.
- Permission host banyak karena clone berbagi UID host.
- Aplikasi yang mendeteksi container/Play Integrity (bank, e-wallet)
  mungkin menolak jalan. Jangan pakai untuk akun utama/bank/e-wallet.
- Akun WhatsApp di lingkungan clone berisiko ditangguhkan WhatsApp.

## Build

GitHub Actions (`.github/workflows/build.yml`): JDK 21, SDK 35,
NDK 29.0.13846066, `./gradlew :app:assembleRelease`.
