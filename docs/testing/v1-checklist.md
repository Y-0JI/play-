# Checklist Uji v1 — Play

Uji manual di perangkat nyata. Tandai tiap butir: LULUS / GAGAL (catat gejala + kirim Log player bila ada).

## Instal & izin

- [ ] Uninstall versi lama, pasang APK baru, buka app.
- [ ] Izin Akses semua file diminta dan bisa diberikan; setelah izin diberikan library muncul.
- [ ] Izin notifikasi (Android 13+) diminta sekali.
- [ ] Ikon aplikasi adaptif tampil (segitiga play), label "Play".

## Library & scan

- [ ] Pindai seluruh penyimpanan; media muncul di tab Video/Folder/Terbaru.
- [ ] Scan ±10.000 file selesai tanpa crash; UI tetap responsif.
- [ ] Tambah folder tambahan lewat browser folder in-app, folder ikut dipindai; hapus folder tambahan.
- [ ] Cari judul/folder; nama file non-ASCII tampil benar.
- [ ] File rusak (bukan media valid) dilewati tanpa crash.
- [ ] Thumbnail video tampil; file audio dengan cover art tampil benar.

## Pemutaran

- [ ] Putar MP4, MKV, AVI.
- [ ] Putar video HDR10: warna tone-map ke SDR, tidak hitam/pudar.
- [ ] Audio AC3/DTS multichannel: keluar stereo, tanpa suara pecah.
- [ ] Subtitle SRT dan ASS tampil; ganti ukuran subtitle; pilih subtitle internal/eksternal/Nonaktif.
- [ ] Pilih track audio.
- [ ] Speed 0,5×–2×; gesture seek/kecerahan/volume/double-tap/tahan 2×.
- [ ] Kunci kontrol dan rotasi layar.
- [ ] Resume setelah keluar-masuk player; matikan "Lanjutkan dari posisi terakhir" lalu cek mulai dari awal.

## Latar, notifikasi, PiP

- [ ] Notifikasi pemutaran muncul; tombol mundur 10 s, play/pause, maju 10 s, hapus berfungsi.
- [ ] Audio lanjut saat layar mati dan saat app di background; video lanjut saat kembali.
- [ ] PiP lewat tombol: video tampil, kontrol tersembunyi; keluar-masuk PiP beberapa kali.
- [ ] PiP + layar mati tetap bunyi; kembali dari PiP video tetap normal.
- [ ] (Catatan) transisi PiP hitam + ikon app ±1 detik diterima untuk v1.

## Tentang & lisensi

- [ ] Pengaturan → Tentang: nama, versi, "Tanpa iklan. Tanpa internet.", daftar lisensi + tautan sumber terbuka di browser.
- [ ] Tidak ada iklan, analytics, atau permintaan izin INTERNET (cek Pengaturan → Aplikasi → Play → Izin).

## Hasil

Isi di sini atau di issue/ledger proyek:

- Tanggal uji:
- Perangkat / Android:
- APK (sha256):
- LULUS / GAGAL:
- Catatan:
