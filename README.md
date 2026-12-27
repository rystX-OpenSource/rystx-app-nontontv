# NontonTV — rystX fork

Fork of [hariimurti/NontonTV](https://github.com/hariimurti/NontonTV) by hariimurti.
**Credit to the original author. NOT FOR SALE**, per upstream terms below.
Package id changed to `com.rystx.nontontv` so it installs side-by-side with
upstream for A/B testing on low-RAM TV boxes (Amlogic p291, 2 GB, Android 9).

Changes in this fork (2.4-rystx1):
- ExoPlayer 2.15.1 -> AndroidX Media3 1.8.0 (HLS/DASH/RTSP/RTMP kept);
  minSdk 19 -> 21 (Media3 requirement), compileSdk 35, AGP 8.7.3,
  Kotlin 2.0.21, Gradle 8.9.
- Buffer tuning: upstream 32-64 s unbounded buffer replaced by profiles
  (Low RAM / Balanced / Smooth, auto by device RAM) with byte caps
  (40 MB on 2 GB) and 4-8 s playback-after-rebuffer instead of 1 s.
- Max video quality cap setting (auto 720p on <=2.6 GB RAM), conservative
  initial ABR estimate.
- Reconnect: exponential backoff + jitter, stall detection (20 s buffering
  without progress), max 8 attempts then error dialog with retry.
- Removed trust-all TLS (HttpsTrustManager / always-true hostname verifier);
  platform default trust manager now used.
- Track selection dialog rewritten for Media3 Tracks API.

Build (fish shell):
    set -x JAVA_HOME $HOME/jdk17
    ./gradlew assembleDebug
    ./gradlew testDebugUnitTest

---

# NontonTV

Nonton siaran televisi dimana aja dan kapan aja, asalkan kuota banyak & internet kenceng. Cocok untuk dipasang ke android stb/box. Aplikasi bisa diunduh [disini](https://github.com/hariimurti/NontonTV/releases).


# PERINGATAN & LARANGAN
# DILARANG MEMPERJUAL-BELIKAN SOURCE-CODE/APLIKASI INI!!!
# HARAP MENCANTUMKAN CREDIT, BILA MANA ANDA MAU MENGEDIT/MEMPUBLISH APLIKASI INI DENGAN NAMA LAIN!!!


## Fitur
- tidak perlu langganan
- bebas iklan, bebas dari tracking, apk relatif kecil
- tampilan simpel, tdk butuh banyak interaksi
- otomatis mencoba putar kembali jika tayangan putus/error
- pin/unpin saluran favorit (pencet saluran agak lama)
- bisa pilih kualitas video, audio, maupun subtitle (bila tayangan mendukung)
- support screen mode : fit, fill, zoom, fixed witdh, fixed height
- support picture-to-picture
- support remote dpad
- support playlist json (nontontv) & m3u biasa
- support playlist kustom (lokal, maupun tautan)
- support protocol rtmp
- jalankan aplikasi saat booting
- otomatis putar terakhir dilihat saat menjalankan aplikasi
- dan lain-lain


## Navigasi Player
- DPAD PLAY-PAUSE = play / pause channel
- DPAD REWIND-FORWARD = seek back / forward
- DPAD LEFF, MEDIA PREVIOUS, SWIPE RIGHT = channel sebelumnya
- DPAD RIGHT, MEDIA NEXT, SWIPE LEFT = channel selanjutnya
- DPAD UP, PAGE UP, SWIPE DOWN = kategori sebelumnya
- DPAD DOWN, PAGE DOWN, SWIPE UP = kategori selanjutnya
- DPAD MENU = buka pengaturan
- DPAD CENTER = tampilkan kontrol player


## Screenshots
<img src="./screenshot/main_landscape.png" width=320><img src="./screenshot/player_live.jpg" width=320><img src="./screenshot/player_vod.jpg" width=320><img src="./screenshot/player_track.png" width=320>

<img src="./screenshot/main_portrait.jpg" height=180><img src="./screenshot/player_pip.jpg" height=180><img src="./screenshot/setting_source.jpg" height=180><img src="./screenshot/setting_app.jpg" height=180>


## Thanks to
- [iptv.org](https://github.com/iptv-org/iptv)
- [contributors](../../graphs/contributors)
- [user grup](https://t.me/paijemdev)
- dan lain-lain
