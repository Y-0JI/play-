# MX Player Style UI Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Mengubah tata letak, tema, ikon, dan panel UI Play agar terinspirasi MX Player tanpa menambah fitur atau mengubah mekanisme pemutaran.

**Architecture:** Perubahan hanya pada Compose shell, drawable, dan tema. Semua ViewModel, callback, state, gesture, service, PiP, lifecycle, dan Rust core tetap sama; dialog Material diganti dengan panel gelap reusable yang memanggil callback yang identik.

**Tech Stack:** Kotlin/Compose Material3, Compose BOM `2026.12.00`, vector drawable XML, JUnit4, GitHub Actions, adb.

**Spec:** `docs/superpowers/specs/2026-12-17-mxplayer-style-ui-redesign.md`

## Global Constraints

- UI/UX saja: jangan ubah mpv, Rust core, gesture/pinch, service, notifikasi, PiP, lifecycle, navigasi, permission flow, atau logika scan/settings.
- Jangan tambah fitur, izin, dependensi, atau jalur `INTERNET`.
- Pertahankan semua aksi dan callback yang ada; jangan sembunyikan aksi ke menu baru.
- Semua teks user-facing memakai `strings.xml` Bahasa Indonesia; jangan hardcode teks UI baru.
- Jangan pakai aset, font, ID, atau merek MX Player; semua ikon tambahan adalah vector asli.
- Aksen pemutar: `#3C8CF0`; scrim `#1A000000`; gradasi hitam atas/bawah; waktu 10–12sp; tombol kunci sekitar 44dp di tengah sisi kiri.
- Tema gelap: background `#0B0E12`, surface `#101418`, surfaceVariant `#1B222C`, outline `#39424F`; tema terang: background `#F6F8FB`, surface putih, surfaceVariant `#E9EEF5`, outline `#D3DBE5`, primary `#1E6FD9`.
- Host tidak punya Android SDK/Gradle; verifikasi Android lewat CI. Lokal jalankan `cargo fmt --check` dan `cargo test --manifest-path core/Cargo.toml`.
- APK hanya dari artifact GitHub Actions; setelah hijau, pasang dengan uninstall → install → izin, dan jangan membuka aplikasi.

## Review Focus

1. **Slider seek/drag:** `PlayerControls` tetap menerima parameter dan callback yang sama; logika `dragging`, `dragPosition`, `pendingSeek`, dan `viewModel.seekTo` di `PlayerScreen` tidak diubah. Dilindungi oleh kompilasi CI, `GestureMathTest`, dan uji manual pengguna.
2. **Kunci/rotasi/PiP:** status `locked`, `controlsVisible`, `inPip`, serta callback `onToggleLock`, `onRotate`, `onPictureInPicture` tidak berubah; hanya posisi/ikon/latar tombol yang diubah. Diverifikasi manual di perangkat.
3. **Dialog track/subtitle/speed/log:** panel baru hanya membungkus daftar dan tombol yang ada; `setSpeed`, `selectAudioTrack`, `selectSubtitleTrack`, `addSubtitle`, clipboard, dan dismiss tetap sama. Diverifikasi manual.
4. **Library/search/tab/grid:** `LibraryViewModel::search`, `scan`, tab state, `MediaGrid`, dan navigasi tidak berubah; perubahan hanya pada top bar, field, indikator tab, badge durasi, dan ikon folder. Diverifikasi manual.
5. **Folder picker/permission:** navigasi `File`, `addRoot`, `removeRoot`, launcher izin, dan `appops` tidak berubah; hanya gaya panel/tombol. Diverifikasi manual dan saat install ulang.

---

## File Structure

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/theme/Theme.kt` — skema warna gelap/terang aplikasi.
- Create: `android/app/src/main/res/drawable/ic_back.xml`, `ic_speed.xml`, `ic_subtitle.xml`, `ic_log.xml`, `ic_settings.xml`, `ic_scan.xml`, `ic_search.xml`, `ic_folder.xml`.
- Create: `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt` — panel bawah gelap reusable.
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt` — layout overlay pemutar.
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt` — posisi unlock dan panel dialog.
- Create: `android/app/src/test/java/io/github/y0ji/play/ui/player/PlayerSpeedLabelTest.kt` — tes karakterisasi format label speed.
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/MediaCard.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`

---

### Task 1: Tema dan ikon asli

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/theme/Theme.kt`
- Create: `android/app/src/main/res/drawable/ic_back.xml`
- Create: `android/app/src/main/res/drawable/ic_speed.xml`
- Create: `android/app/src/main/res/drawable/ic_subtitle.xml`
- Create: `android/app/src/main/res/drawable/ic_log.xml`
- Create: `android/app/src/main/res/drawable/ic_settings.xml`
- Create: `android/app/src/main/res/drawable/ic_scan.xml`
- Create: `android/app/src/main/res/drawable/ic_search.xml`
- Create: `android/app/src/main/res/drawable/ic_folder.xml`

**Interfaces:**

- `PlayTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)` tetap dapat dipanggil dari `MainActivity` tanpa mengubah `MainActivity`.
- Resource ID baru: `R.drawable.ic_back`, `ic_speed`, `ic_subtitle`, `ic_log`, `ic_settings`, `ic_scan`, `ic_search`, `ic_folder`.

- [x] **Step 1: Buat ikon vector asli**

Buat delapan vector 24dp dengan `viewportWidth/Height="24"`, `fillColor="@android:color/white"`, dan path sederhana buatan sendiri: panah kembali, speedometer, kotak subtitle, dokumen/log, gear, panah scan/muat ulang, kaca pembesar, dan folder. Jangan menyalin path MX Player.

- [x] **Step 2: Ganti skema warna tema**

Di `Theme.kt`, hapus ketergantungan dynamic color/wallpaper dan definisikan `MxDarkColors` serta `MxLightColors` dengan nilai Global Constraints. `PlayTheme` tetap memilih skema berdasarkan `darkTheme` dan memanggil `MaterialTheme(colorScheme = ..., content = content)`.

- [x] **Step 3: Verifikasi Rust tidak terpengaruh**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
```

Expected: format bersih dan semua test Rust hijau.

- [x] **Step 4: Commit**

```bash
git add docs/superpowers/specs/2026-12-17-mxplayer-style-ui-redesign.md \
  docs/superpowers/plans/2026-12-17-mxplayer-style-ui-redesign.md \
  android/app/src/main/java/io/github/y0ji/play/ui/theme/Theme.kt \
  android/app/src/main/res/drawable/ic_*.xml
git commit -m "feat(ui): add MX-inspired theme and icons"
```

---

### Task 2: Panel bawah gelap reusable

**Files:**

- Create: `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt`

**Interfaces:**

- Produces:

```kotlin
@Composable
fun MxBottomPanel(
    onDismissRequest: () -> Unit,
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
)
```

- `MxBottomPanel` memakai `Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false))`, `Surface` berwarna `MaterialTheme.colorScheme.surface`, sudut atas 16dp, lebar penuh, judul `titleLarge`, dan `actions` di kanan bawah.

- [x] **Step 1: Implementasikan komponen**

Buat `MxPanel.kt` dengan `Column` pembungkus `heightIn(max = 640.dp)`, padding 16dp, jarak judul 12dp, dan `Row` aksi `Arrangement.End`. Konten scroll diserahkan ke pemanggil agar tinggi panel tetap terkontrol.

- [x] **Step 2: Commit**

```bash
git add android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt
git commit -m "feat(ui): add reusable dark bottom panel"
```

---

### Task 3: Layout kontrol pemutar

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt`
- Create: `android/app/src/test/java/io/github/y0ji/play/ui/player/PlayerSpeedLabelTest.kt`

**Interfaces:**

- `PlayerControls(...)` signature dan semua parameter/callback tetap sama persis.
- `PlayerSpeedValues`, `speedLabel(value: Float): String`, dan `PlayerSpeedValues` tetap ada.
- Tambahkan `private val PlayerBlue = Color(0xFF3C8CF0)`.
- Tambahkan composable privat:

```kotlin
@Composable
private fun PlayerAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    iconContentDescription: String? = null
)
```

- [x] **Step 1: Tambah tes karakterisasi label speed**

Buat `PlayerSpeedLabelTest` yang memastikan `speedLabel(1.0f) == "1"`, `speedLabel(4.0f) == "4"`, `speedLabel(1.5f) == "1.5"`, dan `speedLabel(0.25f) == "0.25"`. Tes ini melindungi format yang dipakai ulang di tombol aksi.

- [x] **Step 2: Tulis ulang struktur `PlayerControls` sebagai overlay**

Ganti root `Column` menjadi `Box(fillMaxSize)` yang berisi:

1. Gradasi atas `Brush.verticalGradient` hitam transparan, `WindowInsets.statusBars`, padding 8–12dp: `IconButton` kembali dengan `ic_back`, judul `weight(1f)`, dan `IconButton` Log dengan `ic_log`.
2. `Box(Modifier.align(Alignment.Center).fillMaxSize())`: `IconButton` play/pause di tengah dengan ikon dan content description lama; `IconButton` lock di `Alignment.CenterStart`, padding mulai 10dp, latar `Color(0x29000000)` bentuk lingkaran.
3. Gradasi bawah `Alignment.BottomCenter`, `WindowInsets.navigationBars`, padding 12dp: error, baris `position — Slider — duration`, lalu baris aksi.

Slider memakai `SliderDefaults.colors(thumbColor = PlayerBlue, activeTrackColor = PlayerBlue, inactiveTrackColor = Color(0x4CFFFFFF))`; value, range, `onValueChange`, dan `onValueChangeFinished` tidak diubah.

Baris aksi memakai `PlayerAction` untuk speed (`ic_speed`, teks `player_speed_option`, `iconContentDescription = player_speed`), Audio (`ic_audio`, `player_audio`), Subtitle (`ic_subtitle`, `player_subtitle`), lalu `Spacer(weight=1f)`, `IconButton` rotate, dan `IconButton` PiP. Semua callback lama dipakai apa adanya.

- [x] **Step 3: Verifikasi format Rust**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
```

Expected: hijau. Kompilasi Kotlin dan tes JVM Android akan berjalan di CI setelah push.

- [x] **Step 4: Commit**

```bash
git add android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt \
  android/app/src/test/java/io/github/y0ji/play/ui/player/PlayerSpeedLabelTest.kt
git commit -m "feat(player): MX-style control overlay layout"
```

---

### Task 4: Posisi kunci dan panel dialog pemutar

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt`

**Interfaces:**

- Tidak ada perubahan signature ViewModel, state, callback, atau navigasi.
- `MxBottomPanel(onDismissRequest, title, actions, content)` dari Task 2 dipakai untuk speed, audio, subtitle, dan log.

- [x] **Step 1: Pindahkan tombol buka kunci**

Pada blok `if (locked && !inPip)`, ubah alignment dari `Alignment.BottomEnd` ke `Alignment.CenterStart`, padding mulai 24dp, dan beri latar lingkaran `Color(0x29000000)`. `onClick`, `ic_unlock`, dan `player_unlock` tetap sama.

- [x] **Step 2: Ganti empat `AlertDialog` dengan `MxBottomPanel`**

Untuk `showSpeed`, `showAudio`, `showSubtitles`, dan `showLogs`, pertahankan semua `if`, state, `forEach`, `TextButton`, selected color, `viewModel` call, string, clipboard, dan dismiss. Pindahkan daftar ke `content` scrollable dan tombol Tutup/Salin ke `actions`. Hanya wadah visual yang berubah.

- [x] **Step 3: Commit**

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
git add android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt
git commit -m "feat(player): dark panels and MX-style unlock placement"
```

---

### Task 5: Library, kartu media, dan folder

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/MediaCard.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`

**Interfaces:**

- Tidak ada perubahan pada `LibraryViewModel`, `FolderViewModel`, `MediaGrid`, `MediaItem`, atau callback navigasi.
- `MediaCard` tetap `@Composable fun MediaCard(item: MediaItem, onClick: () -> Unit)`.

- [x] **Step 1: Rapikan top bar, search, dan tab library**

Di `LibraryScreen.kt`: ganti `TextButton` Pengaturan menjadi `IconButton` `ic_settings` dengan content description `settings_open`; jadikan tombol Pindai sebagai `Button` berisi `ic_scan` + teks `Pindai`/`Memindai…`; tambahkan `leadingIcon` `ic_search` pada `OutlinedTextField` dengan bentuk 12dp dan `surfaceVariant`; set `TabRow` container transparan dan konten/indikator `primary`. Query, scan, tab, dan navigasi tetap sama.

- [x] **Step 2: Pindahkan durasi menjadi badge kartu**

Di `MediaCard.kt`, tampilkan `formatDuration(item.durationMs)` sebagai teks kecil putih di atas thumbnail pojok bawah dengan latar hitam transparan dan sudut 4dp hanya jika durasi > 0. Baris metadata bawah memakai `formatSize(item.sizeBytes)` saja; hapus `durationAndSize` yang tidak lagi dipakai. Klik, Coil, placeholder audio, dan judul tidak berubah.

- [x] **Step 3: Rapikan daftar folder dan layar folder**

Di `LibraryScreen.kt`, baris folder memakai `Row`, `ic_folder`, jarak 12dp, kolom judul/path dengan `weight(1f)`, dan `HorizontalDivider` tipis. Di `FolderScreen.kt`, ganti `TextButton` Kembali menjadi `IconButton` `ic_back`; judul, path, grid, dan empty state tetap sama.

- [x] **Step 4: Verifikasi dan commit**

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
git add android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/library/MediaCard.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt
git commit -m "feat(library): MX-style browse and folder layout"
```

---

### Task 6: Pengaturan, pemilih folder, dan izin

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`

**Interfaces:**

- Tidak ada perubahan pada `SettingsViewModel`, `FolderPickerDialog` state `current`, launcher izin, atau `onRootsChanged`.
- `FolderPickerDialog(startPath: String, onPick: (String) -> Unit, onDismiss: () -> Unit)` signature tetap sama.

- [x] **Step 1: Kelompokkan pengaturan sebagai kartu**

Di `SettingsScreen.kt`, tambahkan `SettingsCard` privat berupa `Surface` rounded 12dp, warna `surface`, padding 16dp, dan jarak vertikal 6dp. Bungkus decoder, tema, subtitle, resume, folder tambahan, dan about dalam kartu masing-masing. `SectionTitle` menjadi judul `primary` tanpa spacer atas berlebihan. Semua `RadioButton`, `Switch`, `Slider`, tombol tambah/hapus, dan callback tetap sama. Ganti tombol Kembali menjadi `IconButton` `ic_back`.

- [x] **Step 2: Ganti dialog folder dengan `MxBottomPanel`**

Pertahankan `start`, `current`, `entries`, navigasi `Naik`, daftar folder, `Batal`, dan `Pilih folder ini`. Bungkus dengan `MxBottomPanel`; `LazyColumn` memakai `heightIn(max = 360.dp)`; tombol Batal/Pilih berada di `actions`.

- [x] **Step 3: Rapikan tombol izin**

Di `PermissionGate.kt`, beri tombol izin `fillMaxWidth()`, `widthIn(max = 320.dp)`, dan `heightIn(min = 48.dp)`. Teks, launcher, `LifecycleResumeEffect`, dan alur permission tetap sama.

- [x] **Step 4: Verifikasi dan commit**

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
git add android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt
git commit -m "feat(settings): MX-style panels and settings layout"
```

---

### Task 7: Push, CI, artifact, dan pemasangan perangkat

**Files:**

- Tidak ada perubahan kode baru; hanya verifikasi dan laporan.

- [x] **Step 1: Verifikasi akhir lokal**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
git status --short
git log --oneline -8
```

Expected: Rust hijau, working tree bersih setelah commit, dan semua commit UI berada di `main`.

- [x] **Step 2: Push dan tunggu CI**

```bash
git push origin main
RUN_ID=$(gh run list --limit 1 --json databaseId --jq '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
```

Jika gagal, baca `gh run view "$RUN_ID" --log-failed`, perbaiki masalah Compose/Kotlin, jalankan ulang verifikasi, commit fix, push, dan tunggu run baru.

- [x] **Step 3: Unduh dan verifikasi artifact**

```bash
rm -rf /tmp/opencode/artifact
gh run download "$RUN_ID" -n play-debug-apk -D /tmp/opencode/artifact
sha256sum /tmp/opencode/artifact/app-debug.apk
unzip -l /tmp/opencode/artifact/app-debug.apk | grep -E 'lib/arm64-v8a/(libplay_core|libmpv)\.so'
```

Catat run ID dan SHA-256.

- [x] **Step 4: Pasang ke tablet tanpa membuka aplikasi**

```bash
export ANDROID_SERIAL=adb-RRGL300PDEF-x8qozC._adb-tls-connect._tcp
export PATH="$HOME/platform-tools:$PATH"
adb uninstall io.github.y0ji.play || true
adb push /tmp/opencode/artifact/app-debug.apk /data/local/tmp/play-debug.apk
adb shell pm install /data/local/tmp/play-debug.apk
adb shell rm /data/local/tmp/play-debug.apk
adb shell appops set --uid io.github.y0ji.play MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant io.github.y0ji.play android.permission.POST_NOTIFICATIONS
```

Jangan menjalankan `adb shell am start`, jangan membuka kunci layar, dan jangan menyentuh UI perangkat.

- [x] **Step 5: Verifikasi SHA terpasang dan lapor**

Ambil path APK terpasang dengan `adb shell pm path io.github.y0ji.play`, tarik `base.apk`, bandingkan SHA-256 dengan artifact, lalu balas dalam Bahasa Indonesia berisi ringkasan UI, run ID CI, SHA-256, dan catatan bahwa pengguna yang menguji tampilan serta kontrol secara manual.

---

## Addendum V2 (2026-12-17): Penyelarasan halus lintas layar pasca-audit

> Baseline Task 1–7 sudah terimplementasi dan terpasang dari commit `8671ed01402dbf6ddd5a11f964936c69ab64cf91` / CI run `50065297765`. Bagian ini adalah revisi UI-only setelah audit statis tambahan. Spec: `docs/superpowers/specs/2026-12-17-mxplayer-style-ui-redesign.md` §10.

### Global constraints V2

- Jangan ubah `GestureBox.kt`, `GestureMath.kt`, `PlayerViewModel.kt`, `core/` Rust, `PlaybackService`, manifest, Gradle, permission flow, navigasi, atau string resources.
- Tidak ada aset, font, ID, kode, atau branding MX Player; tidak menambah fitur online, bottom tab, ads, cast, music, transfer, exit/watch-online, multi-izin, shuffle, repeat, next, quality, atau panel online.
- Semua parameter, state, callback, dan navigasi tetap sama; perubahan hanya pada tata letak, ukuran, jarak, warna, divider, dan baris Compose.
- Jika CI Android gagal, perbaiki hanya masalah kompilasi/Kotlin/Compose yang dilaporkan; jangan mengubah mekanisme pemutaran, izin, atau penyimpanan.

### File Structure V2

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`
- Tidak ada file baru, drawable, string, dependensi, atau perubahan Rust.

---

### Task 8: Kontrol pemutar dan panel bawah

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt`

**Interfaces:**

- `PlayerControls(...)` dan `MxBottomPanel(...)` signature tetap sama.
- Tambahkan composable reusable di `MxPanel.kt`:

```kotlin
@Composable
fun MxPanelRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
)
```

`MxPanelRow` berupa `Row` full-width dengan tinggi minimum 56dp, `clickable(onClick = onClick)`, padding vertikal 8dp, teks `bodyLarge`, dan warna `primary` ketika `selected` atau `onSurface` ketika tidak.

- [ ] **Step 1: Rapikan `MxBottomPanel` dan tambahkan `MxPanelRow`**

Di `MxPanel.kt`, pertahankan scrim, `DialogProperties`, sudut atas 16dp, `actions`, `content`, dan `onDismissRequest`. Ubah judul menjadi sekitar 18sp, tambahkan `HorizontalDivider` tipis di bawah judul dengan warna `outlineVariant`, dan tambahkan `MxPanelRow` sesuai interface di atas.

- [ ] **Step 2: Selaraskan kontrol pemutar**

Di `PlayerControls.kt`: tambahkan scrim non-interaktif `Color(0x1A000000)` pada root `Box` tanpa `clickable` atau `pointerInput`; ubah ikon `PlayerAction` dari 20dp menjadi 24dp; pertahankan jarak ikon-teks 6dp dan tinggi sentuh 44dp; ubah ukuran teks waktu menjadi 10sp; hapus background lingkaran permanen pada tombol kunci dan jadikan ukuran tombol sekitar 44dp dengan start 10dp. Semua parameter dan callback `PlayerControls` tetap sama.

- [ ] **Step 3: Selaraskan unlock dan baris panel**

Di `PlayerScreen.kt`: ubah tombol unlock terkunci ke `Alignment.CenterStart`, start 10dp, ukuran sekitar 44dp, tanpa background lingkaran `0x29000000`; pertahankan `onClick`, `ic_unlock`, dan `player_unlock`. Ganti `TextButton` full-width pada daftar kecepatan, audio, subtitle, Nonaktif, track internal, dan berkas subtitle eksternal dengan `MxPanelRow`, mempertahankan `selected`, `viewModel` call, dismiss, string, dan state kosong. Tombol Tutup/Salin dan panel log tetap memakai `TextButton`/aksi yang ada.

- [ ] **Step 4: Verifikasi dan commit**

Run:

```bash
git diff --check
cargo fmt --check --manifest-path core/Cargo.toml
cargo test --manifest-path core/Cargo.toml
```

Expected: diff check bersih, format Rust bersih, dan test Rust hijau. Kompilasi Kotlin/Compose menyusul di CI.

```bash
git add docs/superpowers/specs/2026-12-17-mxplayer-style-ui-redesign.md \
  docs/superpowers/plans/2026-12-17-mxplayer-style-ui-redesign.md \
  android/app/src/main/java/io/github/y0ji/play/ui/components/MxPanel.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerControls.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/player/PlayerScreen.kt
git commit -m "refactor(player): align MX-style controls and panel rows"
```

---

### Task 9: Library, folder, pengaturan, dan izin

**Files:**

- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt`
- Modify: `android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt`

**Interfaces:**

- Tidak ada perubahan pada `LibraryViewModel`, `FolderViewModel`, `SettingsViewModel`, `FolderPickerDialog` signature, `StoragePermission`, launcher izin, atau callback navigasi.
- `FolderPickerDialog(startPath: String, onPick: (String) -> Unit, onDismiss: () -> Unit)` tetap sama.

- [ ] **Step 1: Rapikan library dan daftar folder**

Di `LibraryScreen.kt`, padatkan judul utama menjadi sekitar 18sp tanpa mengubah tombol pengaturan, pindai, search, tab, atau navigasi. Pada `FolderList`, gunakan baris dengan tinggi minimum 64dp, padding horizontal 16dp, jarak ikon-teks 16dp, judul 14sp satu baris, subteks 11sp, dan divider halus. Klik folder, `folderLabel`, `folderSearchResults`, `EmptyState`, dan `MediaGrid` tetap sama.

- [ ] **Step 2: Rapikan header folder**

Di `FolderScreen.kt`, padatkan judul menjadi sekitar 18sp dan path menjadi 11–12sp; pertahankan `onBack`, `FolderViewModel`, `MediaGrid`, `onOpenMedia`, empty state, dan seluruh navigasi.

- [ ] **Step 3: Rapikan pengaturan dan folder picker**

Di `SettingsScreen.kt`, padatkan judul header menjadi sekitar 18sp; beri `ChoiceRow` dan baris Switch tinggi sentuh minimum sekitar 56dp dengan perataan yang konsisten. Semua `RadioButton`, `Switch`, `Slider`, `TextButton`, `SettingsCard`, `SettingsViewModel`, dan `FolderPickerDialog` tetap berfungsi sama.

Di `FolderPickerDialog.kt`, gunakan `MxPanelRow` untuk baris direktori; pertahankan `current`, `entries`, navigasi `Naik`, Batal, Pilih, `onPick`, dan `onDismiss`.

- [ ] **Step 4: Rapikan layar izin**

Di `PermissionGate.kt`, gunakan judul sekitar 18sp, isi 14sp, pesan ditolak 12–13sp, dan perataan tengah. Tombol izin tetap memakai launcher dan intent yang sama, dengan shape sudut 4dp, tinggi 44–48dp, lebar maksimum 320dp, serta warna utama dari tema. Jangan menambah tombol exit, watch online, multi-izin, gambar, atau perubahan manifest.

- [ ] **Step 5: Verifikasi dan commit**

Run:

```bash
git diff --check
cargo fmt --check --manifest-path core/Cargo.toml
cargo test --manifest-path core/Cargo.toml
```

Expected: diff check bersih dan test Rust hijau.

```bash
git add android/app/src/main/java/io/github/y0ji/play/ui/library/LibraryScreen.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/folder/FolderScreen.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/settings/SettingsScreen.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/settings/FolderPickerDialog.kt \
  android/app/src/main/java/io/github/y0ji/play/ui/permission/PermissionGate.kt
git commit -m "refactor(ui): refine MX-style browse settings and permission screens"
```

---

### Task 10: Push, CI, artifact, dan pemasangan revisi

**Files:**

- Tidak ada perubahan kode baru; hanya verifikasi, CI, dan pemasangan.

- [ ] **Step 1: Verifikasi akhir lokal**

Run:

```bash
git diff --check
cargo fmt --check --manifest-path core/Cargo.toml
cargo test --manifest-path core/Cargo.toml
git status --short
git log --oneline -8
```

Expected: working tree bersih setelah commit, semua commit revisi berada di `main`, dan perintah Rust hijau.

- [ ] **Step 2: Push dan pantau CI**

```bash
git push origin main
RUN_ID=$(gh run list --limit 1 --json databaseId --jq '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
```

Jika CI gagal, baca `gh run view "$RUN_ID" --log-failed`, perbaiki hanya masalah UI/Kotlin yang dilaporkan, jalankan ulang verifikasi lokal, commit fix, push, dan tunggu run baru.

- [ ] **Step 3: Unduh dan verifikasi artifact**

```bash
rm -rf /tmp/opencode/artifact
gh run download "$RUN_ID" -n play-debug-apk -D /tmp/opencode/artifact
sha256sum /tmp/opencode/artifact/app-debug.apk
unzip -l /tmp/opencode/artifact/app-debug.apk | grep -E 'lib/arm64-v8a/(libplay_core|libmpv)\.so'
```

Catat run ID dan SHA-256 artifact.

- [ ] **Step 4: Pasang ke tablet tanpa membuka aplikasi**

```bash
export ANDROID_SERIAL=adb-RRGL300PDEF-x8qozC._adb-tls-connect._tcp
export PATH="$HOME/platform-tools:$PATH"
adb uninstall io.github.y0ji.play || true
adb push /tmp/opencode/artifact/app-debug.apk /data/local/tmp/play-debug.apk
adb shell pm install /data/local/tmp/play-debug.apk
adb shell rm /data/local/tmp/play-debug.apk
adb shell appops set --uid io.github.y0ji.play MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant io.github.y0ji.play android.permission.POST_NOTIFICATIONS
```

Jangan menjalankan `adb shell am start`, jangan membuka kunci layar, dan jangan berinteraksi dengan UI tablet.

- [ ] **Step 5: Verifikasi SHA terpasang dan lapor**

Ambil path APK terpasang dengan `adb shell pm path io.github.y0ji.play`, tarik `base.apk`, bandingkan SHA-256 dengan artifact, lalu laporkan dalam Bahasa Indonesia berisi ringkasan perubahan UI, run ID CI, SHA-256 artifact dan APK terpasang, serta catatan bahwa pengguna yang menguji tampilan dan kontrol secara manual.
