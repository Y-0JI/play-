# Analisis Statis: MX Player APK

Tanggal: 2026-12-12
Target: `/media/yoji/Yoji/playrust/MX Player.apk`
Ukuran: 77.472.759 byte (≈77,5 MB)
SHA-256: `3a24c115a78ac0d507b4686e9966aaa6b5a88a4c4034b6d21077ec018f981673`

## Metode & batas

- REA MCP: `inspect_artifact` (inventaris ZIP/APK), `inspect_apk_signature`.
  - Evidence inventaris: `ev_532fa7163de7211be7a7561b5a018e4cc4a6fbabc37bcd684d1c715b886314ba`
  - Evidence inventory: `ev_7a7bb1a183e8b57963237cb86c63a6a1cc9ab0f5a72332eb4a68b91a1067b616`
  - Evidence signature: `ev_6bd3f556eb605c2f787acc97f083300e787af4e2a6c96ea7ae0c2b0e48f5dc2f`
- Provider Android REA (`inspect_android_package`, class/method) **tidak tersedia**: `REA_JADX_MCP_JAR` belum diset, JDK/Java tidak terpasang, dan `third_party/jadx-headless-mcp` kosong. Karena itu tidak ada dekompilasi kode.
- Pelengkap (bukan REA): parser AXML & DEX murni Python untuk membaca `AndroidManifest.xml` dan nama kelas dari 9 `classes*.dex`.
- Cakupan: 8.458 entri arsip terbaca lengkap; 65.341 kelas DEX terdaftar. Ini analisis statis — tidak ada eksekusi aplikasi.
- Batas: nama kelas/manifest adalah observasi; perilaku runtime, alur kode, dan detail implementasi tetap unknown tanpa dekompilasi.

## Identitas APK

| Properti | Nilai |
|---|---|
| Package | `com.mxtech.videoplayer.ad` |
| Versi | 3.6.14 (versionCode 2001003603) |
| minSdk / targetSdk | 32 / 36 |
| sharedUserId | `com.mxtech` |
| Signing | APK Signature Scheme v2 + v3, 1 signer, source stamp ada; verifikasi kriptografis tidak dilakukan |
| Sertifikat signer | SHA-256 `0d9b4c778672e753d45aba4f10df31e1d10bf75b1245469131ef01b82f0f91b6` |
| Split | `requiredSplitTypes='base__abi,base__density'` → APK ini base dari App Bundle; **tidak ada `lib/`**, codec native dikirim lewat split ABI |

## Struktur

- 8.458 entri file, 7.652 node grafik, 0 kontradiksi integritas.
- 9 file DEX (`classes.dex` … `classes9.dex`), total ±57 MB; 65.341 kelas; 4.532 kelas milik `com.mxtech.*`.
- `assets/` ±16 MB: config iklan/analytics, MRAID/OMSDK JS, template endcard HTML, database Room Amazon, bundle Terraform (HBC), dll.
- 249 activity, 32 service, 30 receiver, 15 provider.

## Komponen inti pemutar lokal

| Komponen | Peran (dari nama/manifest) |
|---|---|
| `com.mxtech.videoplayer.ad.ActivityScreen` | Entry utama; menerima `VIEW`/`SEND` `video/*` dan `audio/*`; mendukung PiP; skema jaringan `rtmp/rtsp/rtp/mms/httplive/udp` |
| `com.mxtech.videoplayer.ad.ActivityPipScreen` | Mode picture-in-picture |
| `com.mxtech.media.service.FFService` | Service pemutaran berbasis FFmpeg |
| `com.mxtech.videoplayer.service.PlayService` | Service playback utama |
| `com.mxtech.media.FFPlayer` | Engine FFmpeg, termasuk track subtitle |
| `com.mxtech.media.BuiltinPlayer` | Player bawaan/MediaCodec |
| `com.mxtech.music.player.MusicPlayerService` | Pemutar musik latar |
| `com.mxtech.cast.server.CastService` | Casting (Chromecast) |
| `com.mxtech.videoplayer.smb.ActivityRemoteList` | Browse SMB/network share |
| `com.mxtech.videoplayer.localnetwork.LocalNetworkActivity` | Jaringan lokal |
| `com.mxtech.privatefolder.*` | Private folder terkunci |
| `com.mxtech.mediamanager.*` | Media manager/cleaner |
| `com.mxtech.videoplayer.list.UsbActivityMediaList` | Media dari USB |
| `com.mxtech.videoplayer.local.bin.RecycleBinActivity` | Recycle bin |
| `com.mxtech.videoplayer.drive.ui.*` | Cloud drive (Dropbox/OneDrive) |
| `com.mxtech.videoplayer.mxtransfer.*` | MX Transfer (share antar perangkat) |
| `com.mxtech.subtitle.*` | Parser SRT, ASS/SSA, SAMI, MicroDVD, PJS, PowerDivX, SubViewer, TMPlayer, MPL2 + terjemahan subtitle |
| Aktivitas kids mode, widget musik, media button receiver | Kontrol playback latar, lock screen, widget |

Protokol media yang dideklarasikan: `rtmp`, `rtmpe`, `rtmps`, `rtp`, `rtsp`, `mms`, `mmst`, `mmsh`, `httplive`, `udp`. Dukungan container/codec luas berasal dari FFmpeg + MediaCodec; APK base tidak memuat `.so`.

## Lapisan online/OTT (perlu dipisahkan dari pemutar lokal)

Streaming & monetisasi: tab online, live TV (`AllChannelsActivity`, `ExoLivePlayerActivity`), watchlist, history online, download manager, subscription/checkout (`pvcommerce`, `ManageSubscriptionActivity`, `CheckoutActivity`), MX Tube, game center, reward wall, MX Gold, theme store, news, creator, inbox, kids mode.

## Ekosistem iklan & tracking (alasan "beriklan")

Perkiraan 8.678 kelas terkait iklan/ads dari pencocokan nama kelas:

| SDK/stack | Jumlah kelas (indikatif) |
|---|---|
| Google IMA / Interactive Media Ads | 1.859 |
| Fyber (Inneractive) | 1.560 |
| IAB OMID | 297 |
| Vungle | 233 |
| Amazon Device Ads + Video SDK + APS + AVOD | ±700 |
| AppLovin MAX + adapters | ±400 |
| Facebook Audience Network | ±64 |
| MX Ads internal (`com.mxplay.monetize.*`) | ±115 |
| CleverTap, Firebase Analytics/Messaging, GMS Ads | puluhan |

- Surface iklan: banner, native ad (`BannerView`, `LocalNativeAdStyleFactory`), interstitial (`MxInterstitialAdActivity`), ads sebelum download (`AdsBeforeDownloadActivity`), `AdBreakActivity`, `ShoppingListActivity`, reward wall, theater mode, cache iklan Room (`MXAdCacheDatabase`).
- Endpoint tracking iklan: `evt.dev.mxplay.com/.../realtime/records` (event start/quartile/click/error, dll).
- Izin khusus monetisasi/tracking: `ACCESS_ADSERVICES_AD_ID/ATTRIBUTION/CUSTOM_AUDIENCE/TOPICS`, `com.google.android.gms.permission.AD_ID`, lokasi, Bluetooth scan, `READ_BASIC_PHONE_STATE`, `QUERY_ALL_PACKAGES`-style AppLovin AppHub, Amazon metrics.
- Ada IAP `AdFreeSettingsActivity` + `com.android.vending.BILLING` → MX Player sendiri menjual penghapusan iklan.

## Stack teknologi (dari manifest & nama kelas)

- Kotlin + Jetpack Compose + AndroidX; Room (`MXAdCacheDatabase`, database Amazon), WorkManager, DataStore, Firebase, Google Cast, Play Billing 8.
- Playback: FFmpeg (`FFPlayer`/`FFService`), MediaCodec/OMX, ExoPlayer2 (`com.google.android.exoplayer2.*`), sedikit `androidx.media3`.
- 87 deklarasi library AndroidX/Google di manifest; SDK pihak ketiga: AppLovin, Fyber, Vungle, Amazon, Facebook, CleverTap, Microsoft Identity (MSAL), Huawei/Samsung stores.

## Kesimpulan untuk proyek baru

Fitur yang layak ditiru untuk versi bebas iklan adalah **pemutar media lokal**: library browser, playback FFmpeg/MediaCodec, subtitle multi-format, gesture kontrol, PiP, background audio, network stream (HTTP/SMB/RTSP), casting, private folder, kids mode, media manager. Lapisan OTT/streaming + 8.700 kelas iklan tidak perlu ditiru. Aplikasi baru tidak akan memodifikasi atau membajak APK MX Player; kita membangun aplikasi baru dari nol.
