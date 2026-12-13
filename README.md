# Play

Pemutar media lokal Android tanpa iklan dan tanpa izin internet.

- Core: Rust (`play-core`) untuk scan library, metadata, subtitle, database, dan kontrol playback.
- UI: Kotlin + Jetpack Compose.
- Playback: libmpv/FFmpeg.

## Build

APK dibangun oleh GitHub Actions pada setiap push ke `main`. Unduh artifact `play-debug-apk` dari tab Actions.

## Status & serah-terima

Status pengerjaan, aturan kerja, dan konteks untuk agen berikutnya ada di [`docs/HANDOFF.md`](docs/HANDOFF.md). Rencana task ada di [`docs/superpowers/plans/2026-12-12-play-v1.md`](docs/superpowers/plans/2026-12-12-play-v1.md).

## Lisensi

Proyek ini dilisensikan di bawah GNU General Public License v3.0. Lihat `LICENSE`.
