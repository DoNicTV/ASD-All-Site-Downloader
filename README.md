# ASD – All Site Downloader

A simple Android app for saving public videos and audio from YouTube, Facebook, TikTok, Instagram, X and 1,000+ other sites. Paste a link, tap **Video** or **Audio**, and the file goes to `Download / All Site Download` on your phone.

Free, no ads, no account.

## Download

**[Download ASD v3.2.1 (APK, 100 MB)](https://github.com/DoNicTV/ASD-All-Site-Downloader/raw/main/download/ASD-v3.2.1.apk)**

Open the downloaded file on your phone to install. Already have ASD? It installs over the old version and keeps your downloads.

ASD is not on the Google Play Store. To install it, allow your browser or file manager to install unknown apps when Android asks.

Requires Android 8.0 or newer (arm64-v8a or armeabi-v7a phones).

## Features

- **Video:** MP4, best quality up to 1080p
- **Audio:** MP3 at 128, 192 or 320 kbps, with title and cover art
- **Download queue:** paste several links at once; downloads keep going in the background
- **Share to ASD:** share a link from any app straight into ASD
- **Full playlist:** optional, downloads every video in a playlist link
- **Update downloader:** one tap updates the download engine when a site stops working

## How to use

1. Copy a video link from any app.
2. Open ASD and tap **Paste**.
3. Tap **Video** or **Audio**.
4. Find your files in **Downloads** inside the app, or in `Download / All Site Download`.

## Build from source

Requirements: JDK 17 and the Android SDK (compileSdk 35).

```bash
./gradlew assembleDebug
```

For a signed release build, create `keystore.properties` in the project root (it is ignored by git):

```properties
storeFile=/path/to/your-release-key.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then run `./gradlew assembleRelease`. Without this file the release build is left unsigned.

## Support ASD

ASD is free and has no ads. If it saves you time, you can buy the developer a coffee. You can also donate from inside the app: **Settings → Support**.

| GCash (InstaPay) | PayPal |
|:---:|:---:|
| <img src="app/src/main/res/drawable-nodpi/donate_gcash.png" width="200" alt="GCash QR code"> | <img src="app/src/main/res/drawable-nodpi/donate_paypal.png" width="200" alt="PayPal QR code"> |

## Please use responsibly

Download only public content that you own or have permission to save, and follow each site's terms of service. ASD does not bypass DRM, paywalls or private content.

## Credits

- [yt-dlp](https://github.com/yt-dlp/yt-dlp), the download engine
- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android), yt-dlp and FFmpeg for Android (GPL-3.0)
- [FFmpeg](https://ffmpeg.org/), audio and video conversion

## License

ASD is released under the [GNU General Public License v3.0](LICENSE).

Made by **DoNic Apps**.
