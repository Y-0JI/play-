# Design: Redesign UI/UX ala MX Player untuk Play

Tanggal: 2026-12-17
Status: DRAFT — menunggu persetujuan pengguna
Cakupan: **UI/UX dan penempatan tombol saja**

## 1. Tujuan dan batasan

Pengguna ingin tampilan serta penempatan tombol pada aplikasi Play lebih mirip MX Player,
tetapi **tanpa menambah fitur dan tanpa mengubah mekanisme sistem yang sudah berfungsi**.

Yang tidak disentuh:

- Rust core, pemindaian media, database, subtitle discovery, resume, dan logika playback.
- Integrasi libmpv, `SurfaceView`, JNI, lifecycle, PiP, service, notifikasi, dan audio focus.
- GestureBox, GestureMath, pinch-to-zoom, brightness/volume/seek gesture, long-press boost,
  double-tap seek, dan auto-hide kontrol.
- ViewModel, state, callback, navigasi, permission flow, dan alur install/CI.
- String Indonesia yang sudah ada; tidak ada string UI baru yang hardcoded.
- Aset, ikon, nama, warna merek, atau layout XML MX Player. Semua ikon tambahan digambar ulang
  sebagai vector asli di aplikasi ini.

Semua aksi lama harus tetap ada dan berfungsi sama:

- Pemutar: kembali, judul, log, kunci/buka kunci, putar/jeda, seek, audio, subtitle,
  kecepatan, rotasi layar, dan PiP.
- Library: pengaturan, pindai, cari, tab Video/Folder/Terbaru, buka folder/media.
- Folder: kembali, judul/path, grid media.
- Pengaturan: semua pilihan decoder, tema, ukuran subtitle, resume, folder tambahan, about.
- Dialog: kecepatan, audio, subtitle, log, dan pemilih folder tetap memakai state/callback yang ada.

## 2. Acuan visual dari inspeksi statis MX Player

Dari layout MX Player yang dibaca tanpa menyalin asetnya:

- Kontrol pemutar memakai scrim gelap tipis `#1A000000` dengan gradasi hitam di atas dan bawah.
- Warna aksen progres adalah biru `#FF3C8CF0`; waktu memakai teks putih kecil 10–12sp.
- Tombol kunci berukuran sekitar 44dp dan berada di **tengah sisi kiri**, baik saat kontrol
  tampil maupun saat terkunci.
- Tombol putar/jeda berada di tengah layar.
- Area bawah berisi baris aksi ikon + label, bar progres, waktu posisi, durasi, serta ikon
  PiP/fullscreen di sisi kanan.
- Menu pilihan MX Player berbentuk panel gelap dari bawah, bukan dialog Material terang.

Play tidak menyalin ukuran, ID, font, atau gambar MX Player; pola umum ini diterapkan dengan
komponen Compose dan ikon buatan sendiri.

## 3. Token tampilan global

### Warna

Tema tetap menghormati pengaturan **Sistem/Gelap/Terang**. Dynamic color dari wallpaper
dimatikan agar aksen dan permukaan konsisten seperti pemutar media; skema gelap menjadi gaya
utama yang terinspirasi MX Player, sedangkan skema terang tetap disediakan.

Perkiraan token:

- Aksen utama: `#3C8CF0` pada tema gelap, `#1E6FD9` pada tema terang agar kontras cukup.
- Latar pemutar: transparan terhadap video dengan scrim/gradasi hitam.
- Permukaan gelap aplikasi: `#0B0E12`, `#101418`, `#1B222C`; outline `#39424F`.
- Permukaan terang: `#F6F8FB`, kartu putih, `#E9EEF5`; outline `#D3DBE5`.
- Teks di atas video: putih dengan variasi transparansi; error tetap `#FF8A80`.

### Tipografi dan bentuk

- Memakai font default Compose; tidak menambah berkas font MX/Muli.
- Judul atas 14–16sp medium/semibold, waktu 11–12sp, label aksi 10–12sp.
- Kartu dan panel memakai sudut membulat 8–16dp; panel pilihan memakai sudut atas 16dp.
- Target sentuh minimal sekitar 40–48dp untuk tombol ikon.

### Ikon asli baru

Tambahkan vector sederhana berwarna putih yang dapat di-tint:

- `ic_back.xml` — panah kembali.
- `ic_speed.xml` — speedometer/kecepatan.
- `ic_subtitle.xml` — kotak subtitle dengan garis teks.
- `ic_log.xml` — daftar/dokumen log.
- `ic_settings.xml` — gear pengaturan.
- `ic_scan.xml` — panah pindai/muat ulang.
- `ic_search.xml` — kaca pembesar.
- `ic_folder.xml` — folder untuk daftar folder.

Ikon lama `ic_play`, `ic_pause`, `ic_lock`, `ic_unlock`, `ic_rotate`, `ic_pip`, dan `ic_audio`
tetap dipakai. `ic_rewind`/`ic_forward` tetap hanya untuk notifikasi; tidak ada tombol
mundur/maju baru di layar karena itu akan menambah kontrol UI.

## 4. Desain layar pemutar

File utama:

- `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt`

`PlayerControls` tetap memiliki parameter dan callback yang sama; perubahan hanya pada struktur
Compose, posisi, warna, dan ikon.

### Sketsa lanskap/tablet

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│ ←  Judul video yang panjang...                                   [Log]       │ gradasi atas
│                                                                              │
│                                                                              │
│ 🔒                              ▶/⏸                                          │
│ tengah-kiri                     tengah                                       │
│                                                                              │
│                                                                              │
│ Kecepatan  Audio  Subtitle                      [Rotasi] [PiP]               │
│ 00:12 ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━ 01:45           │ gradasi bawah
└──────────────────────────────────────────────────────────────────────────────┘
```

### Detail penempatan

1. **Atas**
   - Gradasi hitam dari atas ke transparan, tetap menghormati status bar/cutout.
   - Kiri: tombol kembali ikon `ic_back` dengan `contentDescription` `Kembali`.
   - Tengah: judul video satu baris dengan ellipsis.
   - Kanan: tombol ikon log `ic_log` dengan `contentDescription` `Log`; aksi dan dialog log tetap sama.

2. **Tengah**
   - Tombol putar/jeda dipindah dari baris bawah ke tengah layar, memakai ikon dan
     `contentDescription` yang sudah ada.
   - Tombol kunci kontrol dipindah dari baris atas ke **tengah sisi kiri**, ukuran sekitar 44dp,
     dengan latar bulat hitam transparan tipis.
   - Tidak menambah tombol rewind/forward, speed slider, ±, atau kontrol MX lain yang belum ada.

3. **Bawah**
   - Gradasi hitam dari transparan ke hitam pekat, menghormati navigation bar.
   - Pesan error, jika ada, tampil di atas progres dengan warna yang sama seperti sekarang.
   - Baris waktu: waktu posisi di kiri, slider di tengah dengan aksen biru, durasi di kanan.
     Nilai, `onValueChange`, `onValueChangeFinished`, dan logika drag/seek tidak diubah.
   - Baris aksi:
     - Kecepatan: ikon `ic_speed` + nilai saat ini seperti `1×`; `contentDescription`
       `Kecepatan`; membuka dialog kecepatan yang sama.
     - Audio: ikon `ic_audio` + label `Audio`.
     - Subtitle: ikon `ic_subtitle` + label `Subtitle`.
     - Sisi kanan: ikon rotasi dan PiP dengan `contentDescription` lama.
   - Label memakai `player_audio`, `player_subtitle`, `player_speed`, dan
     `player_speed_option`; tidak ada teks baru.

4. **Saat terkunci**
   - `PlayerScreen` hanya mengubah posisi tombol buka kunci dari `BottomEnd` ke tengah-kiri,
     mengikuti pola `exo_lock`.
   - Aksi buka kunci, status `locked`, penyembunyian kontrol, dan kondisi PiP tetap sama.

5. **Gesture dan indikator**
   - `GestureBox`, `GestureMath`, indikator volume/brightness/seek/pinch, auto-hide, dan
     permukaan video tidak diubah.

## 5. Panel dialog gelap

Tambah komponen UI reusable tanpa logika baru:

- `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt`

Komponen ini berupa `Dialog` Compose dengan:

- Scrim gelap.
- Panel `Surface` berwarna gelap, lebar penuh, sudut atas membulat, dan tinggi maksimum yang
  dapat di-scroll.
- Judul, konten, serta tombol aksi yang diberikan oleh pemanggil.
- Dismiss di luar/back tetap memanggil `onDismissRequest` yang sama.

Dialog yang diubah tampilannya saja:

1. **Kecepatan** (`showSpeed`): daftar pilihan `PlayerSpeedValues` tetap sama; item terpilih
   memakai aksen biru; tombol Tutup tetap ada. Tidak menambah slider/±/input angka.
2. **Audio** (`showAudio`): daftar track audio, state kosong, pilihan, dan callback
   `selectAudioTrack` tetap sama.
3. **Subtitle** (`showSubtitles`): pilihan Nonaktif, track internal, berkas eksternal, state
   kosong, dan callback tetap sama.
4. **Log** (`showLogs`): teks log, Salin ke clipboard, dan Tutup tetap sama.
5. **Pemilih folder** (`FolderPickerDialog`): navigasi `Naik`, daftar folder, `Batal`, dan
   `Pilih folder ini` tetap sama; hanya permukaan, baris, dan tombol yang dirapikan.

Semua `TextButton`/`RadioButton`/`Switch`/`Slider` memakai warna aksen yang konsisten, tetapi
state dan ViewModel tidak diubah.

## 6. Library, folder, pengaturan, dan izin

### LibraryScreen

File: `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`

- Bar atas: judul `Play`, ikon pengaturan di kanan, dan tombol pindai berupa pill beraksen biru
  dengan ikon `ic_scan` + teks `Pindai`/`Memindai…`.
- `Pengaturan` dapat berupa ikon saja dengan `contentDescription` dari
  `settings_open`; akses dan tujuannya tetap sama.
- Kolom cari memakai gaya field terisi yang lebih bulat dengan ikon `ic_search`; query,
  `onValueChange`, dan hasil pencarian tidak diubah.
- `TabRow` memakai indikator biru dan warna selected/unselected yang jelas; tiga tab serta
  perilaku simpan tab tetap sama.
- Grid dan kartu:
  - Thumbnail 16:9 dengan sudut membulat dan placeholder gelap.
  - Durasi dipindah menjadi badge kecil di atas thumbnail; judul dan ukuran tetap di bawah.
  - Klik kartu, data Coil, thumbnail audio, dan `MediaItem` tidak diubah.
- Daftar folder memakai ikon `ic_folder`, judul, path, dan divider halus; klik tetap membuka
  `FolderScreen`.
- Empty state tetap memakai string dan tombol pindai yang ada, dengan perataan dan gaya tombol
  yang dirapikan.

### FolderScreen

File: `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`

- Bar atas memakai ikon kembali yang sama, judul folder satu baris, dan path kecil di bawahnya.
- Grid media, empty state, dan navigasi kembali tetap sama.

### SettingsScreen

File: `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`

- Bar atas memakai ikon kembali + judul Pengaturan.
- Bagian decoder, tema, subtitle, resume, folder tambahan, dan about dikelompokkan sebagai
  kartu/section dengan jarak yang rapi.
- Radio, switch, slider, tombol tambah/hapus folder, dan semua callback ViewModel tetap sama.
- Tidak menambah opsi tema, decoder, atau pengaturan baru.

### PermissionGate

File: `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`

- Perataan, tipografi, dan tombol izin dirapikan dengan aksen biru.
- Alur `MANAGE_EXTERNAL_STORAGE`, launcher, resume check, dan teks izin tidak diubah.

### Tema

File: `android/app/src/main/java/io/github/y0ji/play/ui/theme/Theme.kt`

- Mengganti skema warna Material3 dynamic/default dengan skema gelap/terang buatan aplikasi.
- `PlayTheme(darkTheme = ...)` tetap dapat dipanggil dari `MainActivity`; pengaturan tema
  sistem/gelap/terang tetap hidup.
- Tidak mengubah `MainActivity`, `AppNav`, route, atau background transparan khusus player.

## 7. File yang diperkirakan berubah

Kemungkinan besar hanya:

- `android/app/src/main/java/io/github/y0ji/play/ui/theme/Theme.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/library/MediaCard.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`
- `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt` (baru)
- `android/app/src/main/res/drawable/ic_back.xml` dan ikon baru lain (baru)

Tidak ada perubahan pada `core/`, `GestureBox.kt`, `PlayerViewModel.kt`, service, manifest,
Gradle, atau string resources kecuali jika ternyata ada string yang benar-benar belum ada;
saat ini semua teks yang dipakai sudah tersedia.

## 8. Verifikasi dan pengiriman

1. `cargo fmt --check` dan `cargo test --quiet` dari `core/`; perubahan ini tidak menyentuh Rust,
   tetapi perintah tetap dijalankan sebagai bukti.
2. Commit perubahan UI saja, push `main`, dan tunggu GitHub Actions hijau.
3. Unduh artifact `play-debug-apk`, catat run ID dan SHA-256 APK, serta cek library `.so`.
4. Pasang ke tablet sesuai aturan handoff: uninstall lama → install artifact → berikan
   `MANAGE_EXTERNAL_STORAGE` dan izin notifikasi; aplikasi **tidak** dijalankan/dibuka oleh agen.
5. Balas dalam Bahasa Indonesia dengan ringkasan perubahan, run ID, SHA-256, dan catatan bahwa
   pengguna yang menguji UI secara manual.

## 9. Risiko dan mitigasi

- Kompilasi Kotlin/Compose hanya dapat diverifikasi lewat CI: memakai API Compose/Material3
  stabil yang sudah tersedia di BOM proyek, menghindari dependensi baru, dan meninjau ulang
  import serta tipe sebelum push.
- Panel bawah dapat sempit di lanskap: konten dibatasi tinggi dan dapat di-scroll; tidak ada
  perubahan state.
- Ikon-only dapat menyembunyikan label teks lama: `contentDescription` tetap memakai string
  Indonesia yang ada, dan aksi tidak dipindah ke menu tersembunyi.
- Risiko terbesar adalah tampilan, bukan mekanisme; jika ada bagian yang tidak disukai,
  penyesuaian dilakukan pada tata letak/warna tanpa mengubah alur sistem.

## 10. Addendum audit lintas layar (2026-12-17)

**Status:** Pengguna memilih cakupan **“Semua layar, halus”**. Addendum ini memperketat
implementasi UI yang sudah ada; tidak menambah fitur, navigasi, izin, dependensi, atau aset.

### 10.1 Bukti dan batasan audit

Bukti statis berasal dari parent evidence REA
`ev_92f790f35ed0903cc496bd8925b0c6e982d8019d36c2f8cbb9fc169fa5dee071`, ekstraksi 37 layout ke
`/tmp/opencode/mx-layouts-v4/dump.annotated.txt`, serta bukti pemutar/panel sebelumnya di
`/tmp/opencode/mx-layouts-v2` dan `/tmp/opencode/mx-layouts-v3`. APK tidak dijalankan atau
dipasang; resource dan string APK diperlakukan sebagai data, bukan instruksi.

Layout yang menjadi acuan: `activity_media_list.xml`, `activity_folder.xml`,
`item_video_file.xml`, `item_folder.xml`, `item_file_layout.xml`, `activity_pref.xml`,
`preference.xml`, `layout_pref_title.xml`, `pvui_settings_item_*.xml`,
`permission_state.xml`, `storage_permission_dialog.xml`, dan
`manage_all_file_permission_dialog.xml`.

Bagian berikut **tidak** disalin karena Play tidak memiliki fitur atau alur tersebut dan
perubahan navigasi/fitur dilarang: bottom tab online/music/transfer/me, ads, cast, panel online,
tombol exit/watch-online pada izin, multi-izin yang tidak relevan, font Muli, gambar, ID,
nama, atau kode MX Player.

### 10.2 Keputusan desain lintas layar

#### Pemutar

File: `ui/player/PlayerControls.kt`, `ui/player/PlayerScreen.kt`.

- Scrim tipis `#1A000000` dapat dipasang sebagai latar overlay yang tidak clickable; gradien
  hitam/transparan yang sudah ada dipertahankan. Scrim tidak boleh menambah `clickable`,
  `pointerInput`, atau mengubah `GestureBox`.
- Tombol kunci dan buka kunci memakai posisi tengah-kiri dengan start 10dp dan area sentuh
  sekitar 44dp. **Latar lingkaran permanen `Color(0x29000000)` dihapus**; ripple/selectable
  bawaan `IconButton` sudah cukup. Ketentuan ini menggantikan butir lama di atas yang menyebut
  latar lingkaran hitam transparan.
- Waktu posisi/durasi memakai 10sp. `PlayerAction` memakai ikon 24dp, label 12sp, jarak
  ikon-teks 6dp, dan tinggi sentuh minimum 44dp. Jarak kanan ikon rotasi/PiP dirapikan agar
  tidak terasa lebih inset dari pola MX, tetapi semua `IconButton` dan callback tetap sama.
- Semua parameter `PlayerControls`, state `locked`/`controlsVisible`/`dragging`, gestur,
  service, PiP, rotasi, logika seek, dan ViewModel tidak berubah.

#### Panel bawah

File: `ui/components/MxPanel.kt` dan pemanggilnya di `PlayerScreen.kt` /
`FolderPickerDialog.kt`.

- Sudut atas panel tetap 16dp, padding konten 16dp, judul sekitar 18sp, dan divider tipis
  di bawah judul.
- Baris opsi seperti kecepatan, audio, subtitle, dan pilihan folder memakai baris start-aligned
  dengan tinggi minimum sekitar 56dp, teks 14–16sp, dan warna terpilih `primary`. Tidak ada ikon
  atau aset baru yang ditambahkan ke baris ini.
- Tombol aksi seperti Tutup, Salin, Batal, dan Pilih tetap berada di area actions dan memanggil
  callback yang sama. Dismiss, state panel, `setSpeed`, `selectAudioTrack`,
  `selectSubtitleTrack`, `addSubtitle`, clipboard, dan navigasi folder tidak berubah.

#### Library dan folder

File: `ui/library/LibraryScreen.kt`, `ui/folder/FolderScreen.kt`; `MediaCard.kt` hanya jika
perlu penyesuaian jarak/tipe kecil.

- Judul app bar/halaman dipadatkan dari skala `headlineMedium`/`headlineSmall`/`titleLarge`
  yang besar menjadi sekitar 18sp; teks sekunder dan path memakai 11–12sp.
- Baris folder mengikuti pola `item_folder.xml`: tinggi minimum sekitar 64dp, ikon dan teks
  dengan padding horizontal 16dp, jarak ikon-teks 16dp, judul 14sp satu baris, subteks 11sp,
  serta divider halus. Klik folder tetap membuka `FolderScreen`.
- Grid media, kartu, thumbnail Coil, badge durasi, tab Video/Folder/Terbaru, pencarian,
  pemindaian, tombol pengaturan, dan navigasi tetap sama. Tidak menambah toggle list/grid,
  checkbox, selection mode, atau bottom navigation MX.
- Header `FolderScreen` tetap berisi back, judul, dan path; hanya ukuran, jarak, dan padding
  yang diselaraskan. Grid dan callback `onOpenMedia` tidak berubah.

#### Pengaturan dan pemilih folder

File: `ui/settings/SettingsScreen.kt`, `ui/settings/FolderPickerDialog.kt`.

- Header pengaturan memakai judul sekitar 18sp dengan back yang sama. Kartu pengaturan tetap
  memakai permukaan rounded 12dp dan padding 16dp; tidak diubah menjadi list datar agar risiko
  navigasi/state tetap kecil.
- `ChoiceRow`, baris switch, slider, dan daftar folder tambahan memakai tinggi sentuh minimum
  sekitar 56dp dengan perataan vertikal yang konsisten. RadioButton, Switch, Slider, tombol
  tambah/hapus folder, `SettingsViewModel`, dan `FolderPickerDialog` tidak berubah.
- Folder picker memakai `MxBottomPanel` dan metrik baris yang sama; navigasi `Naik`, daftar,
  Batal, Pilih, `onPick`, dan `onDismiss` tetap sama. Tidak menambah opsi decoder, tema,
  subtitle, jaringan, akun, atau fitur MX lain.

#### Izin

File: `ui/permission/PermissionGate.kt`.

- Judul dan isi dipadatkan ke sekitar 18sp dan 14sp; pesan ditolak memakai 12–13sp. Jarak
  mengikuti pola layar izin MX, tetapi Play tetap memakai satu aksi utama.
- Tombol izin tetap menjalankan launcher dan intent yang sama, dengan bentuk sudut sekitar
  4dp, warna biru utama, tinggi 44–48dp, dan lebar maksimum 320dp.
- Manifest, `StoragePermission`, `LifecycleResumeEffect`, alur `MANAGE_EXTERNAL_STORAGE`,
  permission legacy, dan teks Indonesia tidak berubah. Tidak menambah tombol exit, watch
  online, multi-izin, gambar, atau branding MX.

### 10.3 Verifikasi dan pengiriman

Setelah implementasi UI-only:

1. `git diff --check`.
2. `cargo fmt --check --manifest-path core/Cargo.toml`.
3. `cargo test --manifest-path core/Cargo.toml`.
4. Commit dan push ke `main`, pantau GitHub Actions, dan unduh artifact `play-debug-apk`.
5. Catat run ID dan SHA-256 APK, verifikasi native `.so`, pasang tanpa menjalankan aplikasi,
   bandingkan SHA `base.apk`, dan laporkan hasilnya dalam Bahasa Indonesia.

Kompilasi Kotlin/Compose tetap diverifikasi melalui CI karena SDK/Gradle/JDK Android tidak
lengkap di lingkungan lokal.
