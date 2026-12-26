# Changelog

## 1.4 (in testing)

**Test 5:**
- **Fixed: "CANNOT LINK EXECUTABLE … libandroid-support.so not found".** The engine unpacks its Python files once and never checks them again, so if one went missing every download failed. Grabbit now checks those files when it starts and unpacks them again if one is missing, and if a download still hits this error it repairs the engine and retries once by itself

**Test 4:**
- **Fixed: Grabbit's YouTube token was never made.** youtube.com's page security ("Trusted Types") blocked the token script ("Evaluating a string as JavaScript violates this document's Trusted Type assignment requirements"). Grabbit now allows it in its own hidden browser. Checked on the emulator: the token is made ("POT: ok", valid 12 hours). On a connection YouTube has flagged, YouTube can still refuse even with a valid token; mobile data or the sign-in import work there

**Test 3:**
- **YouTube on flagged connections, without signing in.** When YouTube answers "Sign in to confirm you're not a bot", Grabbit now makes its own "proof of origin" token in a hidden browser on a real youtube.com page (using the open-source bgutils-js) and retries with it — the same kind of proof a normal browser sends. It's Grabbit's own token from your device, not borrowed from any other app. If YouTube still refuses, the message points to mobile data or the sign-in import

**Test 2:**
- **YouTube sign-in is now an import.** Google refuses to sign in inside any app's browser ("This browser or app may not be secure"), so Settings → Accounts → YouTube → **Import** takes a cookies.txt file saved from a computer browser where you're signed in to YouTube
- YouTube's "confirm you're not a bot" message now says what it means (YouTube is refusing that internet connection for a while) and suggests mobile data

**Test 1:**
- **Fixed: YouTube "downloads" of about 158 KB.** When YouTube refused the engine, Grabbit fell back to the page's preview, which on YouTube is a player page and the cover picture, and saved that as the video. On YouTube and other big video sites that fallback is gone; you get YouTube's real answer instead
- YouTube sign-in through Google's website (replaced in test 2: Google refuses it)
- **Download again** button on every finished download: looks the link up again so you can pick the quality and download it fresh

## 1.3 — 2026-12-15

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

### Details by test build

**Test 12:**
- **Instagram sign-in works.** Instagram's phone website won't finish a sign-in inside an app: after the robot check it sends you to the Instagram app ("Open Instagram" / "Get the full experience with the tablet app") and never signs you in. Grabbit now signs in through Instagram's computer website, and its browsers present themselves to Instagram as Chrome on a computer in every detail Instagram checks. Checked on the emulator: signed in, a private account's post and stories from two accounts were found
- Small, unchanged: the sign-in page looks like the computer site (pinch to zoom)

**Test 11:**
- **Facebook pictures work** (checked on the emulator with the post that failed). Facebook share links sent Grabbit's browser to "Web page not available" (the page tried to open the Facebook app); the browser now stays on the web page, and if a share link still won't open, Grabbit opens the post by its number. The post's pictures are read from the page with your sign-in, biggest first, without profile pictures

**Test 10:**
- **Reddit:** share links from someone's profile (`reddit.com/u/…/s/…`) and posts on profiles (`/user/…/comments/…`) now work. Before, Grabbit didn't recognise them and gave "HTTP Error 403: Blocked". Checked on the emulator with the link that failed
- **X pictures:** a post with pictures is now read from the post itself, so you get the pictures, not the author's profile picture. Age-restricted posts that X only shows to signed-in people are read from the post page with your X sign-in
- **Facebook pictures:** read from the post page with your Facebook sign-in (Facebook shows nothing to visitors who aren't signed in; Grabbit now says so and offers Sign in to Facebook)
- Sign-in pages: Google and Apple sign-in buttons (e.g. Reddit → Continue with Google) open in their own window and hand the sign-in back to the site (they ended on a white page). Back closes that window first
- Grabbit's built-in browser now introduces itself like Chrome (some sites refuse to finish a sign-in in an app's browser)

**Test 9 — every change below was checked on an Android 17 emulator (16 KB pages):**
- **Fixed: on newer phones, every download that needs FFmpeg failed** ("ffmpeg not found" / "program alignment (4096) cannot be smaller than system page size"). Phones with 16 KB memory pages (Pixel 8 and later on Android 15+, and more phones from 2025 on) couldn't start FFmpeg because five of its picture libraries were built for 4 KB pages. Grabbit now ships those libraries rebuilt for 16 KB pages (they work on every phone). Checked: YouTube 720p (video + sound joined), YouTube MP3, TikTok, X 720p, Facebook, Reddit video, Instagram video, and the file converter (video → MP3)
- **TikTok:** if the engine can't read a TikTok video, Grabbit reads it from TikTok's own page
- Downloads are named after the title Grabbit showed (a Reddit video was saved as "HLSPlaylist")
- The sign-in pages (Instagram, Reddit, X, Facebook, TikTok) no longer slide under the clock and camera, so buttons at the top (like TikTok's back arrow) can be pressed, and the keyboard no longer covers the boxes
- All five sign-in pages checked: each opens its site's normal phone login page

**Tested on an Android emulator before release (test 8):**
- **Instagram public posts, reels and carousels without signing in**, read from the post's own page in one plain request (no hidden browser). Tested: a video, a photo, a 4-picture carousel and a /reel/ link
- **Fixed: a video post could be saved as its cover picture** (a 174 KB image instead of the video). Grabbit no longer saves a "picture shown on the page" as the post, on Instagram or on other sites' video pages
- **The download engine updates itself**: right after installing and then every few days. A fresh install used to keep the old engine inside the app, and YouTube refused it (HTTP 403). If a site still refuses a download, Grabbit updates the engine and tries once more
- The keyboard closes when you press Grab
- Grabbit reads the clipboard only when it holds a link, so Android's "Grabbit pasted from your clipboard" notice no longer appears for nothing

- In the sign-in screen, a site's "Open <app>" button (Instagram uses it to confirm an unusual sign-in) now opens that site's own app; back in Grabbit the sign-in page starts again. Without the app, Grabbit follows the site's own web address for that case. No other app can be opened from there
- The sign-in screen works like 1.1 again, and signing out removes only the sign-in itself, not the cookies a site uses to recognise your phone
- When Grabbit can't get an Instagram post by itself, the message offers **Open the post in Grabbit**: the post opens in a visible browser with your sign-in, and Grabbit grabs it as soon as it shows
- Private Instagram posts (accounts you follow): Grabbit opens the post in its built-in browser and reads the answer Instagram's own web app receives; for photos it can also take the big picture shown on the page
- Settings shows the engine as "yt-dlp 2026.12.12" (the name was doubled)
- When Instagram no longer accepts the saved sign-in (it sends Grabbit to its login page), Grabbit says so, signs you out and offers **Sign in to Instagram**. The sign-in screen now always starts fresh, so an old, dead sign-in can't close it straight away
- **Public Instagram posts without signing in, and much faster:** Grabbit first asks Instagram the way instagram.com does for someone who isn't signed in: one quick request, no built-in browser. Your sign-in is only used for private posts and stories
- **Instagram posts are sturdier.** If Instagram's API refuses, Grabbit opens the post page in its built-in browser and reads it from there, then tries the public embed page (works for public posts even without a sign-in)
- If Android or an update cleared the built-in browser's cookies, Grabbit puts your saved Instagram sign-in back by itself
- "Sign in again" is shown only when the sign-in is really gone, with a **Sign in to Instagram** button; other failures say what Instagram answered at each step

## 1.2 — 2026-12-11

- **Reddit works without signing in.** Reddit blocks yt-dlp on phones ("Account authentication is required"), so Grabbit reads the post through its built-in browser: first Reddit's data feed, then the post page, and if both are refused it opens the post as a real visit so Reddit's browser check runs. Videos with sound, galleries, pictures, crossposts and share links (`/s/…`, `v.redd.it`)
- **Reddit pictures and galleries** download at full size: Grabbit finds the real original picture, and falls back to Reddit's own largest copy if the original is refused
- **Accounts:** sign in to Instagram, Reddit, X, Facebook or TikTok in Settings for things that need your account; logins stay on the phone. The Instagram sign-in carries over
- When a site wants you signed in, the message names it and offers **Sign in to …**, then retries by itself
- **Fixed:** pictures from sites whose file servers refuse plain downloads failed with *HTTP 403*. Grabbit now asks like a browser, and if still refused, downloads the file through its built-in browser
- Test builds are named *1.2 test 1, 2, 3…*; the update check knows a release is newer than any of its tests

## 1.1 — 2026-11-23

- **Faster downloads:** several connections per file (aria2c) and 8 pieces at once for streamed videos. YouTube and others limit each connection's speed, so this is much faster. If a site doesn't like it, Grabbit retries the normal way by itself. Turn it off in Settings → Download speed
- **Downloads at the same time:** choose 1 to 4
- **Convert pictures:** JPG, PNG, WebP, HEIC, AVIF… to JPG, PNG, WebP or PDF, in Tools and from Downloads (Edit → Convert)
- **Walkthrough on first launch:** a short animated tour of sharing, quality, Downloads, recording and settings. Replay it from Settings → About → *How to use Grabbit*
- Also since 1.0: record from the notification shade and a Quick Settings tile with a countdown, edit mode in Downloads, ask-or-download-right-away, download-complete notifications, Instagram stories, in-app update check

## 1.0.7 — 2026-11-23

- **Record from the notification shade:** a quiet *Screen recorder* notification stays there with a **Record** button (turn it off in Tools)
- **Quick Settings tile:** add *Grabbit Record* to your pull-down tiles; tap it to start or stop recording
- **Countdown before recording:** Off, 3, 5 or 10 seconds, shown as a big number on screen; Stop during the countdown cancels

## 1.0.6 — 2026-11-23

- **Edit downloads:** tap **Edit** (or long-press an item), select several or **Select all**, then **Convert**, **Clear** or **Delete**. *Clear* only takes items off the list; *Delete* also removes the files from your phone, after asking
- Finished items show just **Share**; tap the card to open the file
- **Ask every time or download right away:** Settings → Default download → *When I grab a link*. With *Download right away*, sharing a link starts the download with your saved quality and format (live streams still ask)
- **Download complete** notification: tap it to open the file
- **Later** on the update card hides it until the next version
- **Fixed:** the clipboard link card sometimes didn't appear on Android 10+; it also no longer offers a link you already grabbed
- **Fixed:** Paste with no link in the clipboard now says so
- **Fixed:** on Android 10, deleting files from before a reinstall said *Deleted* when it couldn't

## 1.0.5 — 2026-11-23

- **Instagram stories:** a link to one story is now fetched directly by its id; for a whole story, Grabbit finds the account from its profile or its story page
- If Instagram still refuses, the message says which step failed and what Instagram answered

## 1.0.4 — 2026-11-23

- **Fixed:** Instagram stories said *You need to log in* even when signed in. Instagram refuses story requests that don't come from a real browser, so Grabbit now asks through the same built-in browser you signed in with
- Clearer Instagram messages: no story right now, sign in again, Instagram busy, post not available
- Sign-in waits a moment for Instagram to finish before closing, so the saved login is complete

## 1.0.3 — 2026-11-23

- **Fixed:** 1.0.2 couldn't be installed on some phones ("App not installed"). Grabbit no longer asks for the *install other apps* permission: **Update** now downloads the new version through your browser, and you tap the download to install it

## 1.0.2 — 2026-11-23

- **App updates:** Grabbit checks GitHub for a new version when it starts and shows a card with an **Update** button that downloads it and opens the installer. *Check for updates* is in Settings too
- **Tap a finished download to open it**, anywhere on its card
- **Video previews:** screen recordings and other videos without a thumbnail show a frame from the video
- **Fixed:** the big gradient buttons (Sign in to Instagram, Start recording, Grab, Download, Convert) only reacted when you tapped the words in the middle. Now the whole button works

## 1.0.0 — 2026-11-23

First release.

- Paste a link or **Share → Grabbit** from any app: YouTube, Instagram, TikTok, X, Facebook, Snapchat, Reddit, Twitch, Vimeo, Pinterest, SoundCloud and 1,000+ more sites
- Pick the **quality** (144p to 4K) and the **format** (MP4, MKV, WEBM), or **audio only** as MP3, M4A or OPUS
- **Photos:** Instagram posts and carousels, X photo posts, direct image links and any page with a preview picture
- **Instagram stories and private posts** you can see, after signing in once inside the app
- **Record live streams** at full quality, stop and save whenever you like
- **Screen recorder** with app sound (Android 10+) and a floating stop bubble
- **Converter:** any video or audio on your phone to MP3, M4A, OPUS, MP4, MKV, WEBM or GIF
- Downloads queue with progress, cancel, retry, open and share; files go to `Download/Grabbit`
- Arabic and English, dark design, **Update engine** button for when a site changes
