<p align="center">
  <img src="assets/grabbit.png" width="96" alt="Grabbit icon">
</p>

<h1 align="center">Grabbit</h1>

<p align="center">
  <b>Paste a link. Pick the quality. Grab it.</b><br>
  A free, ad-free video, music and photo downloader for Android. A Snaptube alternative with nothing hidden inside.
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/github/downloads/ilukezippo/Grabbit/total?label=downloads&color=ec4899" alt="Downloads"></a>
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/ilukezippo/Grabbit?color=17151f" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-17151f" alt="Android 7.0 and newer">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-17151f" alt="MIT License"></a>
  <a href="../../stargazers"><img src="https://img.shields.io/github/stars/ilukezippo/Grabbit?style=flat&color=8b5cf6" alt="GitHub stars"></a>
</p>

<p align="center">
  <a href="https://github.com/ilukezippo/Grabbit/releases/latest"><img src="assets/download-button.svg" width="340" alt="Download Grabbit for Android"></a>
</p>

<p align="center">
  <sub>Downloads the latest APK straight away. Open it on your phone and allow <i>Install unknown apps</i> when Android asks.</sub>
</p>

<p align="center">
  <a href="https://ilukezippo.github.io/Grabbit/"><b>Website</b></a> ·
  <a href="../../releases/latest">All downloads</a> ·
  <a href="#how-to-use">How to use</a> ·
  <a href="CHANGELOG.md">What's new</a> ·
  <a href="#supported-sites">Sites</a> ·
  <a href="#build-from-source">Build</a>
</p>

![Grabbit: Instagram carousel, a YouTube video with quality choices, and the downloads list](shots/combo.png)

<p align="center"><sub>If Grabbit saves you time, a ⭐ star on this page helps other people find it.</sub></p>

---

## Why

Most "free" video downloaders for Android are stuffed with ads, trackers and pop-ups, and you can't see what they do with your data. Grabbit does the same job with none of that: it runs [yt-dlp](https://github.com/yt-dlp/yt-dlp) and FFmpeg right on your phone, so the only places your phone talks to are the site you're downloading from and, if you ask, GitHub for engine updates.

## How to use

| Do this | You get |
|---|---|
| In any app, tap **Share → Grabbit** | A quick sheet with the video, its quality choices and a **Download** button, without leaving the app you're in |
| **Copy a link** and open Grabbit | The link is waiting at the top: tap it to look it up |
| **Paste a link** and tap **Grab** | A preview with the picture, title and length, then **Video** or **Audio** |
| Pick **Best, 4K … 360p** and **MP4 / MKV / WEBM** | The video at that quality. Grabbit remembers your choice for next time |
| Pick **Audio** and **MP3 / M4A / OPUS** | Just the sound, at the best quality the site offers |
| Open a **live stream** link | **Record stream**: it keeps recording until you tap **Stop & save** |

Everything is saved to **Download/Grabbit** and listed in the **Downloads** tab, where you can open, share, retry or remove it.

## What's new in 1.3

- **Works on newer phones:** on phones with 16 KB memory pages (Pixel 8 and later on Android 15+, and more phones from 2025 on) every download that needs FFmpeg failed: YouTube HD, TikTok, MP3 and the converter. Fixed
- **Instagram sign-in works again**, through Instagram's computer website (the phone site sent you to the Instagram app and never signed you in). Private posts and stories download with your sign-in
- **Instagram posts, reels and carousels without signing in**, in one quick request
- **X pictures** are the post's own pictures, not the profile picture, including age-restricted posts when you're signed in
- **Facebook pictures** download (with your Facebook sign-in), including share links
- **Reddit share links from profiles** (`/u/…/s/…`) work
- **TikTok** has a backup reader when the engine is refused
- **The download engine updates itself** after installing and every few days, which fixes YouTube "HTTP 403"
- Sign-in pages: Google/Apple sign-in buttons work, and pages no longer sit under the status bar
- Downloads are named after the title shown in Grabbit

Everything that changed is in the [changelog](CHANGELOG.md).

<table>
  <tr>
    <td align="center"><img src="shots/home.png" width="260" alt="A YouTube video with quality and format choices"></td>
    <td align="center"><img src="shots/downloads.png" width="260" alt="The downloads list with a live recording"></td>
    <td align="center"><img src="shots/tools.png" width="260" alt="Screen recorder and converter"></td>
  </tr>
  <tr>
    <td align="center">Pick the quality and format</td>
    <td align="center">Downloads, with live recording</td>
    <td align="center">Screen recorder and converter</td>
  </tr>
  <tr>
    <td align="center"><img src="shots/instagram.png" width="260" alt="An Instagram carousel"></td>
    <td align="center"><img src="shots/settings.png" width="260" alt="Settings"></td>
    <td align="center"><img src="shots/arabic.png" width="260" alt="Arabic interface"></td>
  </tr>
  <tr>
    <td align="center">Instagram carousels and stories</td>
    <td align="center">Defaults, Instagram and engine update</td>
    <td align="center">Arabic, right to left</td>
  </tr>
</table>

## Features

- **1,000+ sites** through yt-dlp, with a one-tap **Update engine** when a site changes
- **Quality from 144p to 4K**, video in **MP4, MKV or WEBM**, audio in **MP3, M4A or OPUS**
- **Photos too:** Instagram posts and carousels, X photo posts, direct image links, and the preview picture of any page
- **Instagram stories and private posts:** sign in once inside Grabbit; the login stays on your phone and is only sent to Instagram
- **Share sheet:** Share → Grabbit from YouTube, Instagram, TikTok or any app opens a quick download sheet over it
- **Live streams:** record YouTube Live, Twitch, TikTok Live and more at full quality, saved as MP4
- **Screen recorder:** records the screen with the sound apps play (Android 10+), with a countdown, a floating bubble that shows the time and stops with a tap, a Record button in the notification shade and a Quick Settings tile
- **Converter:** turn any video or audio into MP3, M4A, OPUS, MP4, MKV, WEBM or GIF, and any picture (JPG, PNG, WebP, HEIC…) into JPG, PNG, WebP or PDF
- **Fast downloads:** several connections per file (aria2c) and parallel pieces; 1–4 downloads at the same time
- **Downloads tab:** two at a time, progress and time left, a notification when done; tap to open, share, or **Edit** to convert, clear or delete several at once
- **Ask or go:** pick the quality each time, or have shared links download straight away with your saved settings
- **Updates built in:** checks this GitHub page when it starts and offers *Update*, which downloads the new version for you to install
- **Arabic and English**, dark design
- **No ads, no account, no tracking.** See the [privacy policy](PRIVACY.md)

## Supported sites

| Kind | Sites | You get |
|---|---|---|
| **Video** | YouTube, TikTok, Facebook, X, Reddit, Vimeo, Dailymotion, Snapchat Spotlight, Pinterest, Bilibili and [1,000+ more](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md) | Video 144p–4K in MP4, MKV or WEBM, or audio |
| **Music** | SoundCloud, Bandcamp, Mixcloud, YouTube Music | MP3, M4A or OPUS |
| **Live** | YouTube Live, Twitch, TikTok Live, Kick and more | A recording at the quality you pick |
| **Instagram** | Reels, posts, carousels, stories, private posts you follow | Videos and photos at full size |
| **Photos** | X photo posts, direct image links, any page with a preview picture | The original image |

**Not supported:** anything with DRM (Netflix, Shahid, Disney+, Spotify songs).

## Install

1. **[Download the APK](https://github.com/ilukezippo/Grabbit/releases/latest)** on your phone, or pick a file on the [Releases](../../releases/latest) page.
2. Open it. Android asks to allow **Install unknown apps** for your browser or file manager once: allow it, go back and tap **Install**.
3. Open Grabbit. The first start takes a few seconds while the download engine sets itself up.

> Play Protect may say it hasn't seen the app before. Tap **More details → Install anyway**. Grabbit is built from the source code in this repository.

**Requirements:** Android 7.0 or newer. One APK works on every phone.

## Build from source

You need JDK 17+ and the Android SDK (platform 35).

```bash
git clone https://github.com/ilukezippo/Grabbit.git
cd Grabbit
./gradlew testDebugUnitTest     # unit tests
./gradlew assembleRelease       # APKs in app/build/outputs/apk/release/
```

Release builds are signed with the key named in `keystore.properties` (not in this repository).

### Project layout

```
core/         pure Kotlin: link parsing, format choice, cookies, Instagram ids, file names (unit-tested)
engine/       yt-dlp wrapper, link resolver and fallbacks (X, direct files, page previews), FFmpeg runner
download/     download queue, foreground service, saving to Download/Grabbit
instagram/    in-app sign-in and the client for posts, carousels and stories
recorder/     screen recorder: MediaProjection, app sound, floating stop bubble
ui/           Jetpack Compose screens, Arabic and English
```

## How it works

- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) bundles Python, yt-dlp, FFmpeg and aria2c inside the app, so downloading, merging and converting all happen on the phone.
- A link is tried in order: Instagram (when you're signed in), Reddit (read through the built-in browser, since Reddit blocks yt-dlp on phones), yt-dlp, X photo posts, direct files, then the page's preview picture.
- Downloads run in a foreground service so Android doesn't stop them when you switch apps; finished files are copied to `Download/Grabbit` through MediaStore.
- Live recordings are saved as MPEG-TS while recording, so stopping never breaks the file, then turned into MP4.
- *Update engine* downloads the newest yt-dlp from its GitHub releases.
- App update check: one request to `api.github.com/repos/ilukezippo/Grabbit/releases/latest` when the app starts, at most every 6 hours.

## Known limits

- DRM-protected services can't be downloaded or screen-recorded.
- Some apps block their sound from being recorded; the picture is still recorded.
- Instagram sometimes changes how its site works. If Instagram downloads stop, sign out and in again, then [open an issue](../../issues).

## Privacy

No account, no ads, no analytics. Grabbit only connects to the sites of the links you grab, `api.fxtwitter.com` for X photo posts, and GitHub to check for app updates and when you tap *Update engine*. See the [privacy policy](PRIVACY.md).

## License

[MIT](LICENSE) © ilukezippo
