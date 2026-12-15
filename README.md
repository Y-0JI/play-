# Play

Pemutar media lokal Android tanpa iklan dan tanpa izin internet.

- Core: Rust (`play-core`) untuk scan library, metadata, subtitle, database, dan kontrol playback.
- UI: Kotlin + Jetpack Compose.
- Playback: libmpv/FFmpeg.

## Fitur

- Pindai seluruh penyimpanan (Video, Folder, Terbaru, Cari) + folder tambahan.
- Putar MP4/MKV/AVI dan format lain yang didukung FFmpeg; HDR10 tone-map ke SDR; audio multichannel downmix ke stereo (tanpa HDMI passthrough).
- Subtitle SRT/ASS eksternal dan internal, pilih track audio/subtitle, atur kecepatan.
- Gesture: geser untuk seek, kecerahan (kiri), volume (kanan), ketuk dua kali ±10 detik, tahan untuk 2×.
- Lanjutkan dari posisi terakhir; pengaturan decoder, tema, ukuran subtitle.
- Foreground service dengan notifikasi MediaSession, audio latar, dan mode layar kecil (PiP).
- Tema gelap/terang, ikon adaptif, layar Tentang + lisensi.

## Izin

- `MANAGE_EXTERNAL_STORAGE` (Akses semua file) untuk memindai media di penyimpanan.
- `READ_EXTERNAL_STORAGE` (Android ≤ 12), `WRITE_EXTERNAL_STORAGE` (Android ≤ 9).
- `POST_NOTIFICATIONS` (Android 13+) untuk notifikasi pemutaran.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` untuk pemutaran latar.
- **Tidak ada** izin `INTERNET`; aplikasi tidak mengirim data ke mana pun.

## Unduh APK

- Build otomatis jalan di GitHub Actions pada setiap push ke `main` dan tag `v*`.
- APK debug tersedia sebagai artifact `play-debug-apk` di tab Actions (login GitHub diperlukan).
- Rilis: push tag `v*` (mis. `v0.1.0`) → workflow mengunggah `play-v0.1.0.apk` ke GitHub Release. Untuk menguji unggah tanpa tag, jalankan workflow manual dengan input `release` dicentang (rilis dibuat sebagai draft).
- Karena APK debug ditandatangani dengan debug keystore yang dibuat ulang di CI, **uninstall versi lama** sebelum memasang APK baru, lalu beri ulang izin Akses semua file dan izin notifikasi.
- Setelah pasang, beri Akses semua file lewat Pengaturan atau adb:
  `adb shell appops set --uid io.github.y0ji.play MANAGE_EXTERNAL_STORAGE allow`

## Build

APK hanya dibangun di GitHub Actions (host pengembangan tidak punya JDK/SDK/NDK/Gradle).

1. Fork/clone repo ini di GitHub.
2. Push ke `main` atau jalankan workflow `Android` secara manual.
3. Unduh artifact `play-debug-apk`, atau buat tag rilis untuk mendapatkan APK di GitHub Release.

Workflow menjalankan `cargo test`, build native library (Rust + NDK), generate binding UniFFI, `:app:testDebugUnitTest`, dan `:app:assembleDebug`.

## Lisensi

Proyek ini dilisensikan di bawah GNU General Public License v3.0. Lihat `LICENSE`.

Repo ini **privat** untuk pemakaian pribadi dan APK tidak dipublikasikan. Jika APK dibagikan, source code yang sesuai wajib tersedia sesuai ketentuan GPL-3.0. Lisensi pihak ketiga: libmpv (GPL-2.0-or-later), FFmpeg (LGPL-2.1-or-later), libass (ISC), UniFFI (MPL-2.0), Coil (Apache-2.0); daftar lengkap dengan tautan ada di layar **Tentang** di aplikasi.

## Status & serah-terima

Status pengerjaan, aturan kerja, dan konteks untuk agen berikutnya ada di [`docs/HANDOFF.md`](docs/HANDOFF.md). Rencana task ada di [`docs/superpowers/plans/2026-12-12-play-v1.md`](docs/superpowers/plans/2026-12-12-play-v1.md). Checklist uji v1 ada di [`docs/testing/v1-checklist.md`](docs/testing/v1-checklist.md).
