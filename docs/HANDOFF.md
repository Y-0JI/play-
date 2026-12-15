# HANDOFF — Play (pemutar media lokal Android)

Dokumen ini adalah ringkasan status, aturan, dan konteks untuk agen AI berikutnya.
Terakhir diperbarui: 2026-12-13 (setelah uji perangkat build `m2b`).

Baca dokumen ini sampai habis sebelum menyentuh kode. Urutan bacaan yang disarankan:

1. `docs/HANDOFF.md` (dokumen ini)
2. `docs/superpowers/plans/2026-12-12-play-v1.md` — rencana 16 task yang disetujui
3. `docs/superpowers/specs/2026-12-12-play-rust-android-design.md` — spesifikasi/desain
4. `README.md`

---

## 1. Ringkasan proyek

- Aplikasi: **Play** — pemutar media lokal Android tanpa iklan, tanpa tracking, **tanpa izin INTERNET**.
- Package: `io.github.y0ji.play`; nama tampilan `Play`; UI **Bahasa Indonesia**.
- Arsitektur (dipilih pengguna, jangan diubah): **Rust core (`play-core`) + Kotlin/Compose shell**.
  - Rust memegang semua logika media: scan, metadata, SQLite, subtitle discovery, state playback, perintah ke libmpv, resume, settings.
  - Kotlin hanya platform glue: izin, Surface, foreground service, MediaSession, PiP, notifikasi, Compose UI.
  - Playback engine: **libmpv/FFmpeg** (bukan ExoPlayer/Media3), dikontrol Rust lewat `dlopen` + C API.
- Repo: `github.com/Y-0JI/play-` (**privat**), branch `main`, lisensi **GPL-3.0**.
- v1 hanya sideload (debug APK); tidak untuk Play Store.

## 2. Status saat ini

| Item | Status |
|---|---|
| HEAD | `586ee9e` |
| CI terakhir | run `49503711248` — **success** |
| APK terakhir | `play-debug-m6.apk` (128 MB, sudah dipasang di tablet 2026-12-15 16:18; juga rilis `v0.1.0`) |
| SHA-256 | `244d35fc1bb2ef5d299362da3b2a41ea6dcef66369151beb8a1c9dee8d9cbcc0` |
| Task selesai | Task 1–16 |
| Task berikutnya | menunggu checklist v1 (gate M4) dari pengguna |
| Gate M0 | PASS |
| Gate M1 | PASS |
| Gate M2 | PASS (pengguna: subtitle, track, resume normal) |
| Gate M3 | PASS (pengguna: `m5d` normal; transisi PiP hitam ±1 detik diterima). `m5e` (TextureView) banyak bug → di-revert di `0834936` |
| Gate M4 | Task 16 selesai (`586ee9e`, rilis `v0.1.0`); checklist `docs/testing/v1-checklist.md` menunggu uji pengguna |

Hasil uji `play-debug-m4.apk` (Task 14): track audio/subtitle, resume dan gesture normal,
tetapi **subtitle tidak muncul**. Dua penyebab ditemukan dan diperbaiki di `36f9f5c`
(build `m4b`, lihat §5.2):

1. libmpv Android tidak punya fontconfig sehingga libass tidak punya font → teks tidak
tergambar. Kini app menyalin `Roboto-Regular.ttf` dari `/system/fonts` ke
`filesDir/subfonts` dan core meneruskan `sub-fonts-dir`/`sub-font`/`sub-ass-override=force`.
2. `find_subtitles` hanya menerima file yang namanya sama dengan video, sehingga berkas
subtitle pengguna (mis. `Avatar E01-INDOCP.srt`, `download/subtitle/*.srt`) tidak pernah
tampil. Kini semua subtitle di folder video + folder `subtitle`/`subs` didaftar, nama yang
cocok lebih dulu (maks 200).

Hasil uji perangkat `m2b` (Samsung Galaxy Tab A11+, dilaporkan pengguna):

- Video MP4/MKV/AVI **tampil + audio**; pause/play, seek, rotasi, keluar–masuk player normal.
- Video baru otomatis muncul setelah app dibuka ulang (auto-rescan saat resume).
- Slider seek tidak lagi melompat balik setelah dilepas.
- Masih ada satu bug terbuka: **thumbnail file audio (m4a dengan cover art) kosong/hitam**.

## 3. Yang sudah dikerjakan (Task 1–12)

Semua sudah di-commit dan pernah CI hijau. Ringkasan hasil:

1. **Task 1** — skeleton repo, Compose, workflow GitHub Actions yang menghasilkan APK.
2. **Task 2** — crate Rust `play-core` + UniFFI bridge ke Kotlin.
3. **Task 3** — AAR `dev.jdtech.mpv:libmpv:0.4.1`, probe `mpv_client_api_version` (hasil di perangkat: API `2003`).
4. **Task 4** — model domain + SQLite (`Db`, `MediaItem`, settings, history).
5. **Task 5** — scanner storage + metadata (lofty), melewati folder sistem/tersembunyi.
6. **Task 6** — penemuan subtitle eksternal (`find_subtitles` top-level UniFFI).
7. **Task 7** — API library + layar Library/Folder/Recent/Search (grid + thumbnail).
8. **Task 8** — gate izin **All Files Access** (`MANAGE_EXTERNAL_STORAGE`), akar storage otomatis.
9. **Task 9** — Settings persisten + tema live + folder tambahan lewat browser folder in-app.
10. **Task 10** — lapisan FFI mpv lengkap (opsi, properti, command, event, node).
11. **Task 11** — `PlayerStateMachine` + `PlaybackState` + `PlayerListener` UniFFI.
12. **Task 12** — JNI Surface + playback nyata end-to-end (mpv VO `gpu`/`gpu-context=android`, `wid` = jobject Surface global ref).

Perbaikan penting setelah Task 12 (semua sudah masuk `main`):

- `eb23d73` — perbaikan warna Compose + akses `CoreRepository.player`.
- `23d1438` — attach surface membawa ukuran (`android-surface-size`), `force-window=yes`, log mpv info, `Player.debugLogs()`/`setSurfaceSize()`, tombol **Log** (bisa **Salin**) di player, slider menahan posisi seek, auto-rescan senyap saat `ON_RESUME`.
- `5ae31df` — **akar masalah layar hitam**: `MainActivity` membungkus semua layar dengan `Surface` Compose opaque yang menutupi layer SurfaceView. Sekarang background hanya dipasang per-route non-player lewat `ScreenSurface` di `AppNav.kt`; route player sengaja transparan.
- `f3f354a` — perbaikan tipe nullable `debugLogs()`.

## 4. Yang belum selesai

### 4.0 Task 13 dan Task 14 — selesai (menunggu uji M2 akhir)

Task 13 (kontrol + gesture) lulus uji pengguna; Task 14 (track/subtitle/resume) sudah
selesai, `cargo test` 32 lulus, dan APK `play-debug-m4b.apk` sudah terpasang di tablet.
Gate M2 formal baru ditutup setelah pengguna melaporkan hasil uji (subtitle SRT/ASS,
pilih track audio/subtitle, resume, HDR10, AC3/DTS, regresi gesture/speed).

### 4.1 Task 13 — Kontrol pemutar + gesture (SELESAI)

Sesuai plan (`docs/superpowers/plans/2026-12-12-play-v1.md`, §Task 13):

- File baru: `ui/player/PlayerControls.kt`, `ui/player/GestureMath.kt`, `ui/player/GestureBox.kt`.
- Test baru: `android/app/src/test/java/io/github/y0ji/play/ui/player/GestureMathTest.kt`.
- `GestureMath.seekDelta(dxPx, widthPx, durationMs)` → `dx/width * 90_000`, clamp `[-duration, duration]`.
- `volumeDelta`/`brightnessDelta` dari `dy/height`, clamp 0..1.
- Gesture: horizontal = seek + indikator, vertikal kiri = brightness, kanan = volume, double-tap ±10 detik, long-press 2x sementara.
- Brightness via `window.attributes.screenBrightness`; volume via `AudioManager`.
- Kontrol overlay: play/pause, seek, speed, lock, rotate (PiP ditambahkan di Task 15).

### 4.2 Task 14 — Track selection, subtitle, resume (SELESAI, referensi)

- Parser `track-list` mpv → `TrackInfo` (sudah ada sebagian di `core/src/player/mpv_ffi.rs`).
- `Player.set_audio_track(id)`, `set_subtitle_track(id)`, `add_subtitle(path)`.
- UI sheet audio/subtitle; gabungkan track internal + `find_subtitles(video_path)`.
- Resume: `resume_ms` dari history, seek setelah `FileLoaded` jika >5 detik (sudah ada mekanismenya), auto-save tiap 5 detik + saat pause/stop, hormati `resume_enabled` di Settings.
- **Gate M2 formal** ada di akhir Task 14 (Step 5): uji perangkat MP4/MKV/AVI, HDR10, AC3/DTS, subtitle SRT/ASS, pilih track, gesture, speed, resume, rotasi.

### 4.3 Task 15 — Foreground service, MediaSession, PiP (SELESAI, menunggu gate M3)

Sudah dibuat di `07bd064` + `9eb0904`:

- `playback/PlaybackService.kt` — foreground service `mediaPlayback`, MediaSessionCompat,
  AudioFocus (AUDIOFOCUS_GAIN, pause saat loss), PARTIAL_WAKE_LOCK saat playing,
  notifikasi MediaStyle (mundur 10 s, play/pause, maju 10 s, hapus = berhenti).
- `playback/PlaybackNotification.kt` — channel `playback` + builder notifikasi; aksi memakai
  PendingIntent ke service sendiri (bukan MediaButtonReceiver).
- `playback/PlaybackSession.kt` — jembatan perintah/state antara layar pemutar dan service;
  logika playback tetap di `PlayerViewModel`.
- `playback/PipState.kt` + `MainActivity.onPictureInPictureModeChanged` — status PiP.
- Tombol PiP di kontrol (rasio 16:9); kontrol/gesture disembunyikan saat PiP.
- Audio latar: saat activity pause (layar mati/home) core memanggil `Player.set_audio_only(true)`
  (`vo=null`); saat surface baru datang pemutar attach ulang dan lanjut di posisi terakhir.
- Izin baru: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`,
  `WAKE_LOCK`. Tetap **tanpa** `INTERNET`.

Checklist gate M3: notifikasi muncul saat putar; tombol notifikasi berfungsi; audio lanjut saat
layar mati/home; kembali dari background video lanjut; PiP lewat tombol, kontrol tersembunyi,
kembali dari PiP video tetap; izin notifikasi diminta sekali.

Hasil uji `play-debug-m5.apk` (pengguna): poin 1–4 OK (notifikasi, tombol, audio latar, PiP).
Poin 5 temuan: di PiP layar mati video berhenti; geser bar waktu terasa jeda; transisi ke PiP
terasa jeda. Perbaikan di `d1a9820` (build `m5b`, run `49491076220`):

1. Audio latar kini dipicu di `ON_STOP`/`ON_START` (bukan `ON_PAUSE`), karena masuk PiP hanya
   memanggil `ON_PAUSE` sehingga dulu sesaat `vo=null` lalu kembali `vo=gpu` (jeda transisi).
   `onSurfaceDestroyed` saat video masih diputar juga beralih ke audio-only, tidak `stop`.
2. `Player.seek` memakai `absolute+keyframes` agar lompatan waktu cepat tanpa jeda decode;
   `pendingSeek` di UI dilepas saat posisi sudah bergerak menuju target (keyframe bisa jatuh
   sebelum target persis).

Hasil uji `m5b` (pengguna): poin 1–2 OK. Sisa temuan: saat transisi ke PiP layar PiP hitam
sesaat. Perbaikan di `11cbf23` (build `m5c`, run `49494273546`): parameter PiP kini membawa
`setSourceRectHint` (batas SurfaceView di jendela) dan `setSeamlessResizeEnabled(true)`
(API 31+).

Hasil uji `m5c`: transisi ke PiP masih hitam dengan ikon app di tengah. Log pengguna hanya
menunjukkan satu `attach surface` (tidak ada attach ulang), jadi mpv tetap berjalan dan PiP
hanya menampilkan placeholder sistem karena lapisan SurfaceView tidak ikut animasi PiP.
Perbaikan di `820a9da` (build `m5d`, run `49495829339`): sebelum masuk PiP, layar menangkap
frame video terakhir lewat `PixelCopy` dari SurfaceView dan menampilkannya sementara sebagai
`Image` di lapisan window; snapshot dihapus 500 ms setelah PiP aktif (1,5 dtk bila gagal),
lalu video langsung terlihat.

Hasil uji `m5d`: masih hitam dengan ikon app ±1 detik, lalu video normal. Snapshot
PixelCopy tidak dipakai sistem sebagai isi jendela PiP. Perbaikan di `9132b53` (build
`m5e`, run `49498236671`): video dipindah dari SurfaceView ke `TextureView` (Surface dari
SurfaceTexture). TextureView ikut hierarki view biasa, jadi ikut animasi PiP dan isi jendela
PiP tidak lagi kosong. Snapshot PixelCopy dihapus; sourceRectHint dan seamless resize tetap.
Catatan: TextureView menyalin frame lewat GPU (SDR); performa/HDR perlu dicek ulang.

Hasil uji `m5e` (pengguna): TextureView menimbulkan banyak bug. Di-revert di `0834936`
(kembali ke kode `m5d`/`820a9da`, SurfaceView + snapshot PixelCopy). Pengguna menerima
transisi PiP hitam ±1 detik sebagai perilaku v1. Gate M3 ditutup PASS.

### 4.3b Task 15 — rencana awal (referensi)

- `PlaybackService` (foreground `mediaPlayback`), `MediaSessionCompat`, notifikasi MediaStyle, audio focus, headset/media button, PiP, background audio.
- Izin baru: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `WAKE_LOCK`. **Jangan** menambah `INTERNET`.
- Ini **gate M3** (uji perangkat).

### 4.4 Task 16 — Polish, ikon, lisensi, rilis v1 (SELESAI, menunggu gate M4)

Dikerjakan di `586ee9e`:

- Ikon adaptif `mipmap-anydpi-v26/ic_launcher.xml` + vector segitiga play (`ic_launcher_foreground.xml`, background `#1B1B1F`); manifest memakai `@mipmap/ic_launcher`.
- `ui/about/AboutScreen.kt` + route `about`: nama/versi, core, "Tanpa iklan. Tanpa internet.", lisensi GPL-3.0, daftar lisensi + tautan sumber (mpv, FFmpeg, libass, UniFFI, Coil). Pengaturan punya baris **Tentang**.
- Workflow `.github/workflows/android.yml`: trigger tag `v*`, izin `contents: write`, input `workflow_dispatch.release`, langkah rename `play-v<versi>.apk` + upload GitHub Release (tag push = rilis biasa; dispatch = draft).
- `docs/testing/v1-checklist.md` dan README final (fitur, izin, unduh artifact, build, lisensi, kewajiban GPL, rilis).
- Rilis `v0.1.0` dibuat dari tag `v0.1.0`.
- Ini **gate M4**; v1 selesai setelah pengguna menyatakan checklist lulus.

### 4.5 Item gate M2 yang belum terverifikasi

- **HDR10 / 10-bit tone-map**: belum bisa diuji (pengguna belum punya file saat itu). Opsi mpv sudah dipasang: `tone-mapping=auto`, `hdr-compute-peak=yes`; di perangkat uji mpv melaporkan `Disabling HDR peak computation (... compute shaders=0)` — tone mapping tetap jalan, tapi kualitas `hdr-compute-peak` tidak aktif di GPU tersebut. Uji ulang dengan file HDR10.
- **AC3/DTS downmix**: belum diuji dengan file AC3/DTS. Namun file m4a berisi **EAC3 6ch** berhasil diputar keluar sebagai stereo (`AO: [audiotrack] 48000Hz stereo 2ch float`) — indikasi downmix bekerja untuk EAC3.
- **Subtitle/gesture/speed/resume**: sudah dibuat di Task 13/14; subtitle teks diperbaiki di `36f9f5c` dan menunggu uji perangkat.

## 5. Bug / isu terbuka

### 5.1 Thumbnail file audio (m4a) kosong/hitam — OPEN

Bukti dari pengguna (log player):

```
load /storage/emulated/0/Music/Samsung/Over_the_Horizon.m4a
mpv warn: ffmpeg/demuxer mov,mp4,m4a,...: stream 0, timescale not set
mpv info: ● Image --vid=1 (mjpeg)
mpv info: ● Audio --aid=1 (eac3 6ch 48000 Hz 768 kbps) [default]
mpv info: Displaying cover art. Use --no-audio-display to prevent this.
mpv info: VO: [gpu] 2500x2500 yuv444p
mpv info: AO: [audiotrack] 48000Hz stereo 2ch float
```

Gejala: item muncul di library, playback normal, tetapi thumbnail tile kosong/hitam.
Belum diinvestigasi. Petunjuk awal:

- Thumbnail library dibuat di pipeline Kotlin/Coil (M1: embedded thumbnail atau frame 10% + fallback ikon play).
- File audio dengan cover art kemungkinan tidak masuk jalur ekstraksi thumbnail yang sama (atau Coil gagal decode video-frame untuk audio).
- Lihat `core/src/metadata.rs`, `core/src/scanner.rs`, `core/src/db.rs` (apakah ada embedded art untuk audio), lalu `MediaGrid`/`MediaThumbnail` di `ui/library` dan pemakaian Coil (`coil-video`).
- Opsi perbaikan yang wajar: ekstrak embedded picture untuk audio (lofty), atau fallback ikon musik untuk item audio tanpa video frame.

Jangan jadikan ini alasan untuk mengubah arsitektur. Selesaikan sebagai bug kecil terpisah.

### 5.2 Peringatan mpv yang tidak berbahaya (bukan bug)

- `stream 0, timescale not set` pada m4a — kosmetik dari demuxer.
- `Disabling HDR peak computation (...)` — GPU tidak punya compute shader; tone mapping tetap berjalan.
- `osd/libass: can't find selected font provider` — libass tidak menemukan font provider (libmpv Android dibangun **tanpa fontconfig**). Sudah ditangani di `36f9f5c`: app menyalin satu font sistem ke `filesDir/subfonts` dan core meneruskan `sub-fonts-dir`, `sub-font=Roboto`, `sub-ass-override=force`. Jika kelak butuh aksara non-Latin (Korea/CJK/Arab), tambahkan font pendukung ke folder itu; **jangan** memakai `sub-fonts-dir=/system/fonts` karena libass memuat seluruh font ke memori.
- `Audio device underrun detected` — underrun sesaat saat start; tidak berulang.

## 6. Aturan proyek yang tidak boleh dilanggar (hard constraints)

1. **Tanpa iklan, analytics, tracking, atau SDK monetisasi.**
2. **Tanpa izin `INTERNET`** di manifest v1. Cek manifest setiap kali menambah dependency.
3. Jangan memodifikasi/mendistribusikan ulang APK MX Player; jangan memakai aset/merek MX Player.
4. Semua string UI di `strings.xml`, Bahasa Indonesia. Jangan hardcode teks UI baru.
5. Repo privat; lisensi GPL-3.0 + notices. Jika APK dibagikan, source wajib tersedia (GPL).
6. Arsitektur A (Rust core + Compose shell) dan libmpv **tidak boleh diganti** tanpa persetujuan pengguna.
7. First-run scan seluruh shared storage + opsi tambah/hapus folder via browser folder in-app (bukan SAF tree).
8. HDR/10-bit tone-map ke SDR; audio multichannel downmix stereo; **tanpa** HDMI passthrough.
9. APK **hanya** dibangun di GitHub Actions. Host pengembangan tidak punya JDK/SDK/NDK/Gradle.
10. Pengguna menguji APK di perangkat nyata di setiap milestone. **Jangan lanjut ke task berikutnya tanpa konfirmasi pengguna.**
11. Debug keystore CI berubah tiap build → **selalu uninstall APK lama** sebelum install baru, lalu beri ulang All Files Access (`appops set --uid io.github.y0ji.play MANAGE_EXTERNAL_STORAGE allow`) + `pm grant ... READ_MEDIA_VIDEO`.
12. Jangan commit APK, `MX Player.apk`, file ledger `.superpowers/`, atau binding UniFFI hasil generate.
13. **Setiap kali satu task selesai dibuild: agen memasang APK sendiri lewat adb (uninstall → install → izin), lalu BERHENTI.** Agen **tidak** membuka app, tidak memutar media, tidak menguji UI. Pengguna yang menguji manual dan melapor. Jangan buka kunci layar atau menyentuh UI perangkat.

## 7. Aturan cara kerja agen

### 7.1 Alur task (wajib)

Rencana disetujui: `docs/superpowers/plans/2026-12-12-play-v1.md`. Kerjakan **satu task pada satu waktu, berurutan**, langsung di `main`.

Gunakan workflow superpowers `executing-plans`:

```bash
S=~/.cache/opencode/npm/<hash>/node_modules/superpowers/skills/executing-plans/scripts
bash "$S/task-start" docs/superpowers/plans/2026-12-12-play-v1.md <N>
# ... implementasi, test, commit, push, CI hijau ...
bash "$S/task-done" docs/superpowers/plans/2026-12-12-play-v1.md <N> <BASE_SHA> -- <TEST_COMMAND>
```

- Lokasi skrip bisa berbeda; cari dengan:
  `ls ~/.cache/opencode/npm/*/node_modules/superpowers/skills/executing-plans/scripts/`
- Ledger lokal: `.superpowers/sdd/2026-12-12-play-v1/progress.md` (gitignored). Isinya ruling, commit range, hasil test, dan gate. **Baca ledger jika ada**; jika clone baru tanpa ledger, pakai dokumen ini + git log sebagai sumber kebenaran.
- `task-done` mencatat ruling/commit/test. Tambahkan ruling manual ke ledger bila ada keputusan arsitektur.

### 7.2 Verifikasi wajib sebelum klaim selesai

Lokal (bisa dilakukan):

```bash
cd core
cargo fmt --check
cargo test --quiet        # saat ini 24 test lulus
```

Android (tidak bisa lokal):

```bash
git push origin main
gh run watch "$(gh run list --limit 1 --json databaseId --jq '.[0].databaseId')" --exit-status
# unduh artifact:
gh run download <RUN_ID> -n play-debug-apk -D /tmp/opencode/artifact
sha256sum /tmp/opencode/artifact/app-debug.apk
unzip -l /tmp/opencode/artifact/app-debug.apk | grep -E 'lib/arm64-v8a/(libplay_core|libmpv)\.so'
```

Aturan bukti: **jangan pernah** mengklaim "selesai/berfungsi" tanpa output test/CI yang benar-benar dijalankan. Jika CI gagal, baca `gh run view <ID> --log-failed` sebelum mengubah kode.

### 7.3 Siklus per task

1. `task-start` → baca brief task di plan.
2. Implementasi + tulis/ubah test lebih dulu bila masuk akal.
3. `cargo fmt` + `cargo test`.
4. Commit atomik (`feat:`, `fix:`, `docs:`), push.
5. Tunggu CI hijau.
6. Unduh artifact, pasang APK di perangkat lewat adb (`adb uninstall` → `adb install` → `appops`/`pm grant`), catat SHA-256, kirim ringkasan ke pengguna + checklist uji perangkat. **Jangan** menjalankan atau menguji app sendiri.
7. Tunggu hasil pengguna sebelum task berikutnya.
8. `task-done` setelah CI hijau (dan gate perangkat bila task itu punya gate).

### 7.4 Aturan komunikasi

- Balas pengguna dalam **Bahasa Indonesia**, ringkas dan konkret.
- Sertakan path file, perintah, SHA-256 artifact, dan nomor run CI saat melaporkan hasil.
- Jika pengguna bilang "lanjut", lanjutkan task sesuai plan. Jika pengguna bilang "stop", berhenti dan jangan mulai task baru.
- Jangan menanyakan hal yang sudah diputuskan di §15 spec.

## 8. Aturan teknis / invariant arsitektur

### 8.1 Rust core

- Semua logika media di Rust. Jangan pindahkan logika playback/scan/metadata ke Kotlin.
- Error UniFFI memakai field **`detail`** (bukan `message`) karena `message` bentrok dengan `Throwable.message`. Di Kotlin menjadi `CoreException`.
- Konversi waktu: event mpv memberikan **detik** (`time-pos`, `duration`); `PlayerStateMachine` mengubahnya ke **milidetik**. Jangan mengubah konvensi ini di satu sisi saja.
- Konstanta mpv memakai ABI asli libmpv 0.38: `MPV_ERROR_COMMAND=-12`, `MPV_ERROR_LOADING_FAILED=-13`, `MPV_FORMAT_NODE=6`, `MPV_FORMAT_INT64=4`.
- `mpv_command` butuh argv yang diakhiri `NULL`.
- Semua perintah UI ke mpv harus lewat `Player::with_mpv`/`command` (mutex `inner`), dan `mpv_terminate_destroy` hanya terjadi setelah event thread di-join. Jangan memanggil API mpv langsung dari tempat lain.
- Registry player aktif: `CURRENT_PLAYER` (dipakai JNI bridge). `PlayCore` membuat `Player` dan mendaftarkannya.
- Host test hanya punya `libmpv.so.2`; test yang mengharapkan `Err` saat library Android tidak ada adalah sengaja.

### 8.2 Integrasi Android/mpv (jangan diubah tanpa alasan kuat)

- `wid` untuk mpv Android adalah **pointer jobject `Surface` (JNI global ref)**, bukan `ANativeWindow*`. mpv memanggil `ANativeWindow_fromSurface` sendiri.
- Sebelum `mpv_initialize`, panggil `av_jni_set_java_vm` dari `libavcodec.so` (sudah ada di `core/src/player/jni_bridge.rs`).
- Attach surface membawa ukuran (`android-surface-size`, format `"WxH"`) dan memakai `force-window=yes`; ukuran diperbarui di `surfaceChanged` lewat `Player.setSurfaceSize`.
- **Route player tidak boleh punya background Compose opaque.** SurfaceView berada di layer bawah window; background opaque di `MainActivity`/Box menutupi video (ini penyebab bug layar hitam di `m2`). Background hanya dipasang lewat `ScreenSurface` untuk route non-player di `AppNav.kt`.
- Tetap pakai `SurfaceView` (bukan `TextureView`) untuk performa/HDR.
- Rotasi ditangani `android:configChanges` di `MainActivity`; jangan recreate activity.
- Player mengirim state reset ke listener saat `load`, dan resume seek dilakukan setelah event `FileLoaded`.

### 8.3 Kotlin/Compose

- Nama UniFFI Kotlin: snake_case → camelCase (`list_recent` → `listRecent`, `save_settings` → `saveSettings`), `CoreError` → `CoreException`, method `debug_logs()` → `debugLogs()`, `set_surface_size(w: Long, h: Long)` → `setSurfaceSize`.
- Binding UniFFI digenerate di CI ke `android/app/src/main/java/io/github/y0ji/play/core/` dan **gitignored**. Jangan commit hasil generate.
- `SettingsStore` tunggal dipakai bersama (tema live + persistensi). `LibraryViewModel` di-scope di `AppNav` supaya Settings bisa memicu `rescan()`.
- Auto-rescan: `LibraryViewModel.refreshOnResume()` dipanggil dari `LifecycleEventEffect(ON_RESUME)` di `LibraryScreen`, debounce 10 detik, **tanpa toast** (scan manual tetap pakai toast).
- Slider: saat drag tampilkan `dragPosition`; setelah dilepas tahan `pendingSeek` sampai posisi mpv mendekat (<1500 ms) agar tidak melompat balik.
- Thumbnail: `coil-video` sudah terdaftar otomatis (service loader), jangan buat `ImageLoader` kustom tanpa alasan.
- Jangan menambah dependency baru tanpa mengecek: tidak menambah izin INTERNET, tidak ada telemetry.

## 9. Gotcha yang sudah memakan waktu (baca sebelum debug)

1. **Layar hitam + audio jalan + kontrol muncul** = ada layer opaque di atas SurfaceView (background Compose). Sudah diperbaiki; jangan mengembalikannya.
2. **Kotlin compile error hanya terlihat di CI.** Sebelum push, periksa tipe yang dihasilkan UniFFI (mis. method nullable/non-null) dan API Compose.
3. **Warna:** `android.graphics.Color.WHITE` bertipe `Int`; untuk Compose pakai `androidx.compose.ui.graphics.Color.White`. Hanya pakai `android.graphics.Color` untuk API Android (`setBackgroundColor`).
4. **UniFFI/JNI:** untuk memeriksa `jni_bridge.rs` di host, pernah dipakai feature sementara `jni-check` (memindahkan dependency `jni` keluar dari target android + melonggarkan cfg), lalu di-revert. Jangan biarkan perubahan itu ikut ter-commit.
5. **`cargo ndk` dan `uniffi-bindgen` harus dijalankan dari `core/`**, bukan root repo.
6. **`chmod +x gradlew`** diperlukan di CI karena file mode repo.
7. **AGP 9 punya Kotlin bawaan**; plugin Compose `org.jetbrains.kotlin.plugin.compose` versi 2.5.0.
8. **compileSdk 37.2** (bukan 36) diperlukan Compose BOM/Core versi sekarang; `targetSdk` tetap 36.
9. **JNI signature harus cocok**: `external fun attach(surface: Surface, width: Int, height: Int)` ↔ Rust `jint` (`i32`). Jangan memakai `i64` untuk parameter `Int` Kotlin.
10. **Jangan blokir event thread mpv** dengan operasi lambat; `debug_logs`/`log_line` memakai lock singkat.
11. **Toolbar Log player** (`Player.debugLogs()`) adalah cara tercepat minta log dari pengguna. Log berisi level `info` dari mpv dan langkah attach/load.
12. **Host tidak punya `libmpv.so` Android**; `cargo test` tetap lulus karena test memakai `Err` fallback.

## 10. Versi yang dipin (jangan ubah tanpa alasan + verifikasi CI)

| Komponen | Versi |
|---|---|
| AGP | 9.5.3 |
| Kotlin | 2.5.0 |
| Gradle wrapper | 9.9.4 |
| Compose BOM | 2026.12.00 |
| Compose plugin | 2.5.0 (sama dengan Kotlin) |
| JDK (CI) | 21 (Temurin) |
| compileSdk / targetSdk / minSdk | 37.2 / 36 / 26 |
| NDK | 30.0.16248370 |
| build-tools | 37.0.0 |
| UniFFI | 0.33.0 |
| cargo-ndk | 4.1.2 |
| libmpv | `dev.jdtech.mpv:libmpv:0.4.1` (client API 2.3 → `2003`) |
| Coil | 3.7.0 (`coil-compose`, `coil-video`) |
| jni crate | 0.22.4 (khusus target Android) |
| Rust edition | 2024 |
| Runner CI | `ubuntu-24.04` |

Catatan: `gradlew` ada di `android/`; workflow memakai `working-directory: android`.

## 11. Peta file penting

Core Rust (`core/`):

- `src/api.rs` — `PlayCore`, `Player`, lifecycle mpv, event loop, opsi mpv (`MPV_OPTIONS`), log ring buffer, `debugLogs`, `setSurfaceSize`.
- `src/player/mpv_ffi.rs` — `MpvHandle`, `MpvLib` (dlopen), `MpvEvent`, node/track parser.
- `src/player/state.rs` — `PlaybackState`, `TrackInfo`, `PlayerStateMachine`, `PlayerListener`, `Event`.
- `src/player/jni_bridge.rs` — JNI attach/detach Surface, `av_jni_set_java_vm`, global ref Surface.
- `src/db.rs`, `src/domain.rs`, `src/scanner.rs`, `src/metadata.rs`, `src/subtitle.rs`, `src/settings.rs`.

Android (`android/app/src/main/java/io/github/y0ji/play/`):

- `MainActivity.kt` — edge-to-edge, tema; **tidak lagi membungkus semua layar dengan Surface opaque**.
- `ui/AppNav.kt` — NavHost, `ScreenSurface` untuk layar non-player, route `player/{itemId}`.
- `ui/player/PlayerScreen.kt` — SurfaceView + overlay (play/pause, slider, Log dialog).
- `ui/player/PlayerViewModel.kt` — surface lifecycle, listener, seek/pause, `debugLogs`, `onSurfaceChanged`.
- `playback/NativeSurfaceBridge.kt` — `external fun attach(surface, width, height)` / `detach()`.
- `ui/library/*`, `ui/folder/*`, `ui/settings/*`, `permissions/*`, `data/CoreRepository.kt`, `data/SettingsStore.kt`.
- `res/values/strings.xml` — semua teks UI (Indonesia).

Dokumen/CI:

- `docs/superpowers/plans/2026-12-12-play-v1.md` — rencana 16 task (sumber kebenaran urutan kerja).
- `docs/superpowers/specs/2026-12-12-play-rust-android-design.md` — desain, constraint, milestone.
- `.github/workflows/android.yml` — build APK (Rust test → cargo ndk → UniFFI → Gradle → artifact).
- `.superpowers/sdd/2026-12-12-play-v1/progress.md` — ledger lokal (gitignored) berisi ruling/commit/test.

## 12. Cara menjalankan / memverifikasi

Lokal (Rust):

```bash
cd core
cargo fmt --check
cargo test --quiet
```

CI + artifact:

```bash
cd /media/yoji/Yoji/playrust
git push origin main
gh run watch "$(gh run list --limit 1 --json databaseId --jq '.[0].databaseId')" --exit-status
gh run download <RUN_ID> -n play-debug-apk -D /tmp/opencode/artifact
sha256sum /tmp/opencode/artifact/app-debug.apk
```

Log perangkat (jika perlu):

```bash
adb logcat -c && adb logcat | grep -iE 'mpv|play_core|AndroidRuntime|y0ji'
```

Lebih mudah: minta pengguna buka video → tombol **Log** → **Salin** → tempel ke chat.

## 13. Langkah berikutnya yang disarankan (menunggu izin pengguna)

1. **Jangan mulai apa pun** sampai pengguna memberi instruksi (mis. "lanjut").
2. Bila diminta lanjut: kerjakan **Task 13** sesuai plan (gesture + kontrol pemutar), dengan TDD untuk `GestureMath`, lalu kirim APK + checklist uji.
3. Bug thumbnail audio (§5.1) boleh diselipkan sebagai perbaikan kecil sebelum/bersama Task 13, tetapi konfirmasi dulu ke pengguna.
4. Setelah Task 13 lulus uji, lanjut Task 14 (track/subtitle/resume) yang menutup **gate M2 formal** dengan checklist lengkap (termasuk HDR10 dan AC3/DTS).
5. Task 15 → gate **M3**; Task 16 → gate **M4**.

## 14. Larangan (anti-goals)

- Jangan menambah izin INTERNET, iklan, analytics, crash reporting pihak ketiga, atau SDK monetisasi.
- Jangan menambahkan streaming online/OTT, casting, SMB/WebDAV/FTP, cloud, Play Store publishing.
- Jangan mengubah arsitektur ke ExoPlayer/Media3, full-Rust UI, atau Tauri/WebView.
- Jangan memakai aset visual/merek MX Player.
- Jangan membuat commit APK/binary besar.
- Jangan menandai task selesai tanpa CI hijau dan (bila ada) konfirmasi uji perangkat.

## 15. Checklist serah-terima untuk agen baru

- [ ] Baca dokumen ini + plan + spec.
- [ ] Cek `git log --oneline -10` dan pastikan HEAD/CI sesuai §2.
- [ ] Jalankan `cd core && cargo fmt --check && cargo test`.
- [ ] Cek `gh run list --limit 3` — semua run terakhir untuk `main` harus success.
- [ ] Pastikan tidak ada perubahan working tree yang belum di-commit (`git status`).
- [ ] Tunggu instruksi pengguna; jangan mulai Task 13 tanpa izin.
- [ ] Saat mulai task: `task-start`, implementasi, test, commit, push, CI, artifact, uji perangkat, `task-done`.
