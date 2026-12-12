# Design: Play — Pemutar Media Lokal Android Berbasis Rust

Tanggal: 2026-12-12
Status: DRAFT — menunggu persetujuan
Repo: https://github.com/Y-0JI/play- (branch `main`)

## 1. Intent & Why

MX Player versi gratis dipenuhi iklan, tracking, dan fitur OTT yang tidak dibutuhkan untuk memutar file lokal. Pengguna ingin aplikasi Android baru yang:

- memutar koleksi video/audio lokal dengan dukungan format luas,
- bebas iklan dan tracking sejak awal (bukan hasil patch/crack APK MX Player),
- memakai arsitektur Rust untuk seluruh logika domain/media,
- dibangun dan menghasilkan APK lewat GitHub Actions pada repo `Y-0JI/play-`.

Aplikasi adalah **karya baru**. Tidak ada kode, aset, nama, atau merek MX Player yang dipakai. Analisis APK MX Player hanya menjadi acuan fitur (lihat `docs/mxplayer-analysis.md`).

## 2. Goals, Non-Goals, Anti-Goals

### Goals (versi 1)

1. Library lokal: daftar video, folder, recent, pencarian, sortir, riwayat tonton. **First-run memindai seluruh shared storage** (dengan pengecualian sistem) dan menyediakan opsi menambah/menghapus folder root lewat browser folder in-app.
2. Playback hampir semua format umum lewat libmpv/FFmpeg: MKV, MP4, AVI, MOV, WEBM, TS, FLV, WMV, MP3, FLAC, AAC, OGG, OPUS, dan lainnya.
3. Subtitle: internal (embedded) dan eksternal SRT/ASS/SSA/VTT/SAMI; auto-match nama file; pilih track. **Styling kustom pengguna hanya untuk subtitle teks (SRT/VTT); ASS/SSA memakai styling internal libass** agar typesetting tidak rusak.
4. Kontrol pemutar: play/pause, seek, kecepatan 0.25–4x, pilih audio/subtitle track, rasio aspek, zoom, lock controls, sleep timer.
5. Gesture: geser kiri = brightness, kanan = volume, horizontal = seek, double-tap seek, pinch zoom.
6. PiP, background audio, notifikasi MediaSession, kontrol headset/media button.
7. Resume position otomatis + history. Tab **Recent** = media terbaru; baris **Lanjutkan** = riwayat tonton dengan posisi.
8. Settings: decoder (HW/HW+/SW), tema, gaya subtitle teks, folder root, resume.
9. APK debug terpasang dari artifact GitHub Actions, diuji pengguna di perangkat nyata tiap milestone.
10. HDR/10-bit: tone-map otomatis ke SDR. Audio multichannel (AC3/DTS/EAC3): downmix stereo; tanpa passthrough HDMI.

### Non-Goals (versi 1)

- Streaming online/OTT, live TV, downloader, langganan.
- Casting, SMB/WebDAV/FTP, cloud drive.
- MX Transfer, private folder, kids mode, theme store, widget.
- Publikasi Play Store.
- Dukungan Android TV (bisa menyusul).

### Anti-Goals

- Tidak ada iklan, analytics, pelacakan, atau SDK pihak ketiga monetisasi.
- Tidak ada izin `INTERNET` di manifest versi 1. Aplikasi sepenuhnya offline.
- Tidak memodifikasi, membajak, atau mendistribusikan ulang APK MX Player.
- Tidak menyalin aset visual/merek MX Player.

## 3. Constraints

- Build environment lokal tidak punya JDK/Android SDK/NDK/Gradle; kompilasi APK dilakukan di GitHub Actions (`ubuntu-latest`). Test Rust lokal tetap bisa.
- Rust tersedia lokal (1.99.1) untuk unit test core dan cargo check lintas target.
- Playback memakai `dev.jdtech.mpv:libmpv:0.4.1` (Maven Central, MIT wrapper) yang membawa `libmpv.so` + FFmpeg prebuilt untuk arm64-v8a, armeabi-v7a, x86, x86_64. AAR terverifikasi: minSdk 26, libass/HarfBuzz/FreeType/fontconfig statis di dalam `libmpv.so`, mendukung `fd://`, dan semua `.so` sudah 16 KB-aligned (`0x4000`).
- Rust mengontrol libmpv lewat FFI `dlopen` + C API (tanpa link saat build).
- minSdk 26 (Android 8.0), targetSdk 36, compileSdk 36.
- Repo **privat** untuk pemakaian pribadi; lisensi proyek GPL-3.0 dan notices disertakan. Aplikasi tidak didistribusikan publik pada v1.
- Semua kode didorong ke repo GitHub dan dibangun oleh Actions; tidak ada signing key produksi di repo.

## 4. Approaches (ringkasan keputusan)

| Pendekatan | Trade-off | Keputusan |
|---|---|---|
| A. Rust core + Compose shell | Dua bahasa, tetapi integrasi Android matang dan risiko paling rendah | **Dipilih pengguna** |
| B. Full Rust (Slint) | Satu bahasa, tetapi video surface/PiP/MediaSession harus dijembatani manual; waktu ke APK pertama paling lama | Ditolak |
| C. Rust + Tauri web UI | UI cepat, tetapi WebView tidak mendukung MKV/ASS dan performa video buruk | Ditolak |

Di dalam A, mesin playback yang dipilih adalah **libmpv**, bukan ExoPlayer/Media3, karena targetnya cakupan format dan subtitle ala MX Player. Rust memegang kontrol playback; Kotlin hanya menyediakan Surface dan lifecycle.

## 5. Arsitektur

```
┌──────────────────────────── Android app (Kotlin + Compose) ────────────────────────────┐
│  UI: LibraryScreen, FolderScreen, PlayerScreen, SettingsScreen                         │
│  ViewModel + StateFlow                                                                  │
│  PlaybackService (foreground, MediaSession, notifikasi, PiP)                            │
│  NativeSurfaceBridge (JNI: attach/detach Surface)                                       │
└───────────────────────────────┬────────────────────────────────────────────────────────┘
                                │ UniFFI bindings (Kotlin)
┌───────────────────────────────▼────────────────────────────────────────────────────────┐
│  play-core (Rust, cdylib + staticlib)                                                  │
│  api/        : objek & fungsi UniFFI, listener callback                                │
│  library/    : scanner folder, filter ekstensi, sortir, recent                         │
│  metadata/   : tag & durasi (lofty), cover art, pencarian                              │
│  subtitle/   : penemuan subtitle eksternal, pencocokan nama, track info                 │
│  db/         : SQLite (rusqlite bundled) — media cache, history, posisi, settings      │
│  player/     : FFI libmpv (dlopen), command/property, event loop, state machine         │
│  domain/     : model MediaItem, PlaybackState, Settings                                 │
└───────────────────────────────┬────────────────────────────────────────────────────────┘
                                │ dlopen("libmpv.so") + opsi wid=Surface
┌───────────────────────────────▼────────────────────────────────────────────────────────┐
│  libmpv + FFmpeg + libass (prebuilt AAR, .so per ABI)                                  │
└────────────────────────────────────────────────────────────────────────────────────────┘
```

### Pembagian tanggung jawab

- **Rust (`play-core`)** — semua logika: scan file, metadata, DB, penemuan subtitle, state playback, perintah ke libmpv, event mpv → state, resume, settings. Tidak ada logika media di Kotlin.
- **Kotlin** — hanya platform glue: izin, SAF/MediaStore opsional, Surface, foreground service, MediaSession, PiP, notifikasi, Compose UI.
- **libmpv** — demux/decode/render/A-V sync/libass. Tidak ada UI mpv yang dipakai (no OSC).

### Alur data playback

1. UI memilih `MediaItem` → `Player.load(item)` (UniFFI).
2. Kotlin membuat `SurfaceView`, memanggil `NativeSurfaceBridge.attach(handle, surface)` → Rust menyimpan global ref dan `mpv_set_option("wid", surface)`.
3. Rust mengirim `loadfile`, memantau properti (`time-pos`, `duration`, `pause`, `track-list`, `eof-reached`, `core-idle`).
4. Event loop Rust memperbarui state dan memanggil listener Kotlin (UniFFI callback) → StateFlow → UI.
5. Resume position ditulis ke SQLite tiap beberapa detik dan saat pause/stop.

### Pemilihan file & izin

Versi 1 (sideload) memakai **All Files Access** (`MANAGE_EXTERNAL_STORAGE`) agar folder nyata bisa dipindai Rust dan path langsung bisa dibuka libmpv — sama seperti MX Player. Alur izin:

- Android 11+: arahkan pengguna ke Settings `MANAGE_EXTERNAL_STORAGE`.
- Android 8–10: `READ/WRITE_EXTERNAL_STORAGE`.
- **First-run:** setelah izin, scan otomatis seluruh shared storage. Folder sistem yang dilewati: `Android/data`, `Android/obb`, `.thumbnails`, folder berawalan titik.
- **Tambah folder:** browser folder in-app (bukan SAF tree) untuk memilih root tambahan; root disimpan di settings dan ikut dipindai.
- Fallback tanpa izin: layar gate izin dengan penjelasan; tidak ada scan. Dukungan MediaStore/`fd://` disiapkan sebagai jalur v1.1 (AAR mendukung `fd://`).

## 6. Modul & API Core

### Model utama

```rust
struct MediaItem { id, path, title, duration_ms, size, mime, width, height, added_at, folder }
struct PlaybackState { item_id, position_ms, duration_ms, paused, buffering, eof, speed,
                       audio_tracks, subtitle_tracks, video_tracks, error }
struct Settings { decoder_mode, theme, subtitle_size, extra_roots, resume_enabled }
```

### API UniFFI (indikatif)

- `PlayCore::new(db_path, cache_dir)`
- `PlayCore::scan_roots(roots) -> ScanSummary` (streaming progres via listener)
- `PlayCore::list_recent()`, `list_folder(path)`, `search(query)`
- `PlayCore::load(item_id)`, `play_pause()`, `seek(ms)`, `set_speed(x)`
- `PlayCore::set_audio_track(id)`, `set_subtitle_track(id)`, `add_external_subtitle(path)`
- `PlayCore::set_surface(handle: u64)` lewat JNI shim (bukan UniFFI)
- `PlayCore::set_listener(listener)` untuk event state/progress/error

### FFI libmpv

- `libloading::Library::new("libmpv.so")` di runtime.
- Fungsi: `mpv_create`, `mpv_initialize`, `mpv_set_option_string`, `mpv_set_option`, `mpv_command`, `mpv_command_string`, `mpv_observe_property`, `mpv_wait_event`, `mpv_render_*` (tidak dipakai pada v1; render via `wid`), `mpv_terminate_destroy`.
- `wid` menerima global ref `jobject Surface` sebagai integer 64-bit — pola ini sudah dipakai wrapper `libmpv-android` (MIT) dan Findroid.
- Event loop di thread Rust; berhenti saat player di-destroy.

## 7. UI/UX (versi 1)

- **Library**: tab Videos / Folders / Recent; grid atau list; thumbnail; badge durasi; menu sortir (nama, tanggal, durasi); search bar; baris "Lanjutkan" dari history.
- **Folder**: breadcrumb + isi folder; hanya file yang didukung.
- **Player**: kontrol overlay Material 3, double-tap kiri/kanan ±10 detik, gesture vertikal brightness/volume, horizontal seek, pinch zoom, tombol lock, track picker, speed, PiP, rotate.
- **Settings**: decoder mode, ukuran subtitle teks, daftar folder tambahan + tambah/hapus via browser folder in-app, tema, about + lisensi.
- **Empty/error state**: jelas, berbahasa Indonesia (semua string di `strings.xml`).

## 8. Build & CI (GitHub Actions)

Repo: `Y-0JI/play-`, branch `main`.

Workflow `.github/workflows/android.yml`:

1. Trigger: push ke `main`, PR, `workflow_dispatch`, tag `v*`.
2. Runner `ubuntu-24.04`; JDK 21 Temurin; Android SDK (build-tools 36.1.0, platform 36, NDK 30.0.16248370); Rust stable + target `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`; `cargo-ndk 4.1.2`.
3. Cache: Gradle, Cargo registry/target, NDK.
4. Steps:
   - `cargo test` untuk `core/`.
   - `cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 build --release -p play-core`.
   - Generate binding UniFFI ke source set Kotlin.
   - `./gradlew :app:assembleDebug`.
   - Upload `app-debug.apk` sebagai artifact + checksum.
5. Rilis: pada tag `v*`, build `assembleRelease` dengan keystore dari GitHub Secrets (ditambahkan belakangan), upload ke GitHub Release.

Catatan: workflow tidak membutuhkan emulator. Verifikasi runtime dilakukan manual di perangkat dengan mengunduh artifact.

## 9. Risiko & Mitigasi

| Risiko | Dampak | Mitigasi |
|---|---|---|
| AAR libmpv 0.4.1 terakhir 2024 | Fitur mpv tidak sebaru build terbaru | Terverifikasi minSdk 26, libass/fontconfig statis, `fd://`, dan semua `.so` 16 KB-aligned; pin versi AAR |
| Integrasi `wid` + Surface saat reattach/rotasi/PiP | Video tidak tampil | `configChanges` mencegah recreate saat rotasi; pola tervalidasi jdtech/Findroid; fallback `Player::reload_at(position)` (recreate mpv) |
| All Files Access ditolak pengguna | Library kosong | Gate izin jelas; fallback MediaStore/`fd://` disiapkan untuk v1.1 |
| HDR/audio multichannel | Gambar washed-out/audio tidak keluar | `hwdec=auto-safe`, tone-map otomatis, downmix stereo; uji file HDR/AC3 di perangkat |
| CI menit / ukuran AAR | Build lambat | Cache Gradle/Cargo; AAR diambil dari Maven, bukan di-commit |
| Lisensi libmpv/FFmpeg | Kepatuhan | Repo privat + LICENSE GPL-3.0 + notices; pemakaian pribadi, tidak didistribusikan publik |
| Bug runtime tidak terlihat di CI | Fitur playback berisiko | Pengguna menguji APK tiap milestone di HP; checklist manual per milestone |

## 10. Struktur Repo

```
play-/
├── .github/workflows/android.yml
├── android/
│   ├── app/ (Kotlin, Compose)
│   ├── build.gradle.kts, settings.gradle.kts, gradle wrapper
├── core/                  # crate Rust play-core
│   ├── src/{api,library,metadata,subtitle,db,player,domain}
│   ├── Cargo.toml
│   └── build.rs (opsional)
├── docs/
│   ├── mxplayer-analysis.md
│   └── superpowers/specs/2026-12-12-play-rust-android-design.md
├── scripts/ (binding generation, versi)
├── LICENSE (GPL-3.0)
└── README.md
```

## 11. Milestones

1. **M0 — Walking skeleton**: scaffold repo, CI hijau, APK kosong berisi layar "Hello from Rust" (memanggil fungsi Rust via UniFFI), `cargo test` jalan.
2. **M1 — Library**: scan All Files Access, DB, daftar video/folder/recent/search, settings dasar.
3. **M2 — Playback**: libmpv, surface, kontrol dasar, subtitle, gesture, resume.
4. **M3 — Integrasi Android**: PiP, foreground service + MediaSession, notifikasi, audio focus, history.
5. **M4 — Rilis v1**: ikon, empty states, lisensi, workflow release, uji manual di perangkat.

Definisi selesai v1: APK dari Actions terpasang di HP pengguna; memutar MKV/MP4 dengan subtitle ASS/SRT; HDR tone-map dan audio multichannel downmix berfungsi; resume berfungsi; PiP dan background audio berfungsi; tidak ada iklan; manifest tanpa izin INTERNET; dokumentasi build jelas. Pengguna menguji artifact tiap milestone dan memberikan feedback.

## 12. Identitas Aplikasi (usulan, bisa dikoreksi)

- Nama tampilan: **Play**
- Package: `io.github.y0ji.play`
- Bahasa UI v1: **Bahasa Indonesia** (semua string di `strings.xml` agar mudah ditambah Inggris)
- Lisensi repo: **GPL-3.0** — konsekuensi libmpv/FFmpeg GPL. Repo tetap **privat** untuk pemakaian pribadi; notices disertakan di APK/About. Jika kelak dibagikan ke orang lain, source harus disediakan (kewajiban GPL).
- APK v1: debug APK dari Actions (installable, bukan untuk Play Store).

## 13. Yang Diserahkan ke Builder

- Versi persis dependency (AGP/Kotlin/Compose/UniFFI/mpv AAR) dan penyesuaian bila ada API berubah.
- Desain ikon dan polish visual (tanpa aset MX Player).
- Strategi thumbnail (MediaStore vs ffmpeg) selama tetap di belakang API Rust.
- Implementasi MediaSession (Media3 session vs MediaSessionCompat).
- Konfigurasi abiFilters (arm64-v8a, armeabi-v7a, x86_64) dan signing debug di CI.
- Urutan attach Surface vs `mpv_initialize`; fallback ke `libplayer.so` bila `wid` bermasalah.

## 14. Builder Check

Builder-check dijalankan reviewer subagent setelah model diganti ke `9router/coba9router`. Reviewer memverifikasi `dev.jdtech.mpv:libmpv:0.4.1` (minSdk 26, libass/HarfBuzz/FreeType/fontconfig statis, dukungan `fd://`, semua `.so` 16 KB-aligned) dan repo remote. Pertanyaan yang muncul:

1. **Model library awal** → pengguna memilih scan seluruh shared storage + opsi tambah/hapus folder tambahan via browser folder in-app.
2. **Validasi runtime** → pengguna punya HP dan akan menguji artifact tiap milestone; bug playback diperbaiki dari feedback.
3. **HDR/audio multichannel** → tone-map otomatis ke SDR dan downmix stereo; tanpa passthrough HDMI.
4. **Visibilitas repo** → tetap privat untuk pemakaian pribadi; `LICENSE` GPL-3.0 + notices disertakan. Jika APK kelak dibagikan, source harus disediakan sesuai GPL.
5. **Recent vs riwayat** → tab Recent = media terbaru; baris "Lanjutkan" = history dengan posisi tonton.
6. **Styling subtitle** → ASS/SSA memakai styling internal libass; ukuran subtitle kustom hanya untuk SRT/VTT.

Sisa keputusan implementasi ada di §12/§13 dan dapat diputuskan builder tanpa mengubah lingkup atau arsitektur.

## 15. Keputusan Pengguna yang Sudah Dikunci

- Pendekatan A: Rust core + Compose shell.
- Lingkup v1: pemutar lokal lengkap, tanpa OTT/iklan.
- First-run scan seluruh shared storage + opsi folder tambahan lewat browser folder in-app.
- HDR/10-bit tone-map ke SDR; audio multichannel downmix stereo.
- Repo privat + lisensi GPL-3.0.
- Build via GitHub Actions; pengguna menguji artifact tiap milestone.
