# MX Player Style UI Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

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

- [ ] **Step 1: Buat ikon vector asli**

Buat delapan vector 24dp dengan `viewportWidth/Height="24"`, `fillColor="@android:color/white"`, dan path sederhana buatan sendiri: panah kembali, speedometer, kotak subtitle, dokumen/log, gear, panah scan/muat ulang, kaca pembesar, dan folder. Jangan menyalin path MX Player.

- [ ] **Step 2: Ganti skema warna tema**

Di `Theme.kt`, hapus ketergantungan dynamic color/wallpaper dan definisikan `MxDarkColors` serta `MxLightColors` dengan nilai Global Constraints. `PlayTheme` tetap memilih skema berdasarkan `darkTheme` dan memanggil `MaterialTheme(colorScheme = ..., content = content)`.

- [ ] **Step 3: Verifikasi Rust tidak terpengaruh**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
```

Expected: format bersih dan semua test Rust hijau.

- [ ] **Step 4: Commit**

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

- [ ] **Step 1: Implementasikan komponen**

Buat `MxPanel.kt` dengan `Column` pembungkus `heightIn(max = 640.dp)`, padding 16dp, jarak judul 12dp, dan `Row` aksi `Arrangement.End`. Konten scroll diserahkan ke pemanggil agar tinggi panel tetap terkontrol.

- [ ] **Step 2: Commit**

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

- [ ] **Step 1: Tambah tes karakterisasi label speed**

Buat `PlayerSpeedLabelTest` yang memastikan `speedLabel(1.0f) == "1"`, `speedLabel(4.0f) == "4"`, `speedLabel(1.5f) == "1.5"`, dan `speedLabel(0.25f) == "0.25"`. Tes ini melindungi format yang dipakai ulang di tombol aksi.

- [ ] **Step 2: Tulis ulang struktur `PlayerControls` sebagai overlay**

Ganti root `Column` menjadi `Box(fillMaxSize)` yang berisi:

1. Gradasi atas `Brush.verticalGradient` hitam transparan, `WindowInsets.statusBars`, padding 8–12dp: `IconButton` kembali dengan `ic_back`, judul `weight(1f)`, dan `IconButton` Log dengan `ic_log`.
2. `Box(Modifier.align(Alignment.Center).fillMaxSize())`: `IconButton` play/pause di tengah dengan ikon dan content description lama; `IconButton` lock di `Alignment.CenterStart`, padding mulai 10dp, latar `Color(0x29000000)` bentuk lingkaran.
3. Gradasi bawah `Alignment.BottomCenter`, `WindowInsets.navigationBars`, padding 12dp: error, baris `position — Slider — duration`, lalu baris aksi.

Slider memakai `SliderDefaults.colors(thumbColor = PlayerBlue, activeTrackColor = PlayerBlue, inactiveTrackColor = Color(0x4CFFFFFF))`; value, range, `onValueChange`, dan `onValueChangeFinished` tidak diubah.

Baris aksi memakai `PlayerAction` untuk speed (`ic_speed`, teks `player_speed_option`, `iconContentDescription = player_speed`), Audio (`ic_audio`, `player_audio`), Subtitle (`ic_subtitle`, `player_subtitle`), lalu `Spacer(weight=1f)`, `IconButton` rotate, dan `IconButton` PiP. Semua callback lama dipakai apa adanya.

- [ ] **Step 3: Verifikasi format Rust**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
```

Expected: hijau. Kompilasi Kotlin dan tes JVM Android akan berjalan di CI setelah push.

- [ ] **Step 4: Commit**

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

- [ ] **Step 1: Pindahkan tombol buka kunci**

Pada blok `if (locked && !inPip)`, ubah alignment dari `Alignment.BottomEnd` ke `Alignment.CenterStart`, padding mulai 24dp, dan beri latar lingkaran `Color(0x29000000)`. `onClick`, `ic_unlock`, dan `player_unlock` tetap sama.

- [ ] **Step 2: Ganti empat `AlertDialog` dengan `MxBottomPanel`**

Untuk `showSpeed`, `showAudio`, `showSubtitles`, dan `showLogs`, pertahankan semua `if`, state, `forEach`, `TextButton`, selected color, `viewModel` call, string, clipboard, dan dismiss. Pindahkan daftar ke `content` scrollable dan tombol Tutup/Salin ke `actions`. Hanya wadah visual yang berubah.

- [ ] **Step 3: Commit**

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

- [ ] **Step 1: Rapikan top bar, search, dan tab library**

Di `LibraryScreen.kt`: ganti `TextButton` Pengaturan menjadi `IconButton` `ic_settings` dengan content description `settings_open`; jadikan tombol Pindai sebagai `Button` berisi `ic_scan` + teks `Pindai`/`Memindai…`; tambahkan `leadingIcon` `ic_search` pada `OutlinedTextField` dengan bentuk 12dp dan `surfaceVariant`; set `TabRow` container transparan dan konten/indikator `primary`. Query, scan, tab, dan navigasi tetap sama.

- [ ] **Step 2: Pindahkan durasi menjadi badge kartu**

Di `MediaCard.kt`, tampilkan `formatDuration(item.durationMs)` sebagai teks kecil putih di atas thumbnail pojok bawah dengan latar hitam transparan dan sudut 4dp hanya jika durasi > 0. Baris metadata bawah memakai `formatSize(item.sizeBytes)` saja; hapus `durationAndSize` yang tidak lagi dipakai. Klik, Coil, placeholder audio, dan judul tidak berubah.

- [ ] **Step 3: Rapikan daftar folder dan layar folder**

Di `LibraryScreen.kt`, baris folder memakai `Row`, `ic_folder`, jarak 12dp, kolom judul/path dengan `weight(1f)`, dan `HorizontalDivider` tipis. Di `FolderScreen.kt`, ganti `TextButton` Kembali menjadi `IconButton` `ic_back`; judul, path, grid, dan empty state tetap sama.

- [ ] **Step 4: Verifikasi dan commit**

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

- [ ] **Step 1: Kelompokkan pengaturan sebagai kartu**

Di `SettingsScreen.kt`, tambahkan `SettingsCard` privat berupa `Surface` rounded 12dp, warna `surface`, padding 16dp, dan jarak vertikal 6dp. Bungkus decoder, tema, subtitle, resume, folder tambahan, dan about dalam kartu masing-masing. `SectionTitle` menjadi judul `primary` tanpa spacer atas berlebihan. Semua `RadioButton`, `Switch`, `Slider`, tombol tambah/hapus, dan callback tetap sama. Ganti tombol Kembali menjadi `IconButton` `ic_back`.

- [ ] **Step 2: Ganti dialog folder dengan `MxBottomPanel`**

Pertahankan `start`, `current`, `entries`, navigasi `Naik`, daftar folder, `Batal`, dan `Pilih folder ini`. Bungkus dengan `MxBottomPanel`; `LazyColumn` memakai `heightIn(max = 360.dp)`; tombol Batal/Pilih berada di `actions`.

- [ ] **Step 3: Rapikan tombol izin**

Di `PermissionGate.kt`, beri tombol izin `fillMaxWidth()`, `widthIn(max = 320.dp)`, dan `heightIn(min = 48.dp)`. Teks, launcher, `LifecycleResumeEffect`, dan alur permission tetap sama.

- [ ] **Step 4: Verifikasi dan commit**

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

- [ ] **Step 1: Verifikasi akhir lokal**

Run:

```bash
cargo fmt --check
cargo test --manifest-path core/Cargo.toml
git status --short
git log --oneline -8
```

Expected: Rust hijau, working tree bersih setelah commit, dan semua commit UI berada di `main`.

- [ ] **Step 2: Push dan tunggu CI**

```bash
git push origin main
RUN_ID=$(gh run list --limit 1 --json databaseId --jq '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
```

Jika gagal, baca `gh run view "$RUN_ID" --log-failed`, perbaiki masalah Compose/Kotlin, jalankan ulang verifikasi, commit fix, push, dan tunggu run baru.

- [ ] **Step 3: Unduh dan verifikasi artifact**

```bash
rm -rf /tmp/opencode/artifact
gh run download "$RUN_ID" -n play-debug-apk -D /tmp/opencode/artifact
sha256sum /tmp/opencode/artifact/app-debug.apk
unzip -l /tmp/opencode/artifact/app-debug.apk | grep -E 'lib/arm64-v8a/(libplay_core|libmpv)\.so'
```

Catat run ID dan SHA-256.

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

Jangan menjalankan `adb shell am start`, jangan membuka kunci layar, dan jangan menyentuh UI perangkat.

- [ ] **Step 5: Verifikasi SHA terpasang dan lapor**

Ambil path APK terpasang dengan `adb shell pm path io.github.y0ji.play`, tarik `base.apk`, bandingkan SHA-256 dengan artifact, lalu balas dalam Bahasa Indonesia berisi ringkasan UI, run ID CI, SHA-256, dan catatan bahwa pengguna yang menguji tampilan serta kontrol secara manual.
