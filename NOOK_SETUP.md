# Our Little Nook: setup guide

This is a fork of **SpatialFlow** (Apache-2.0) with a new **Nook** tab: private messages, hugs and kisses,
a shared memories scrapbook, animated bunny/bear/cat characters, and a live
"what we're listening to" display that comes straight from the music player.

Based on SpatialFlow by Shubham Karande
https://github.com/MythicalSHUB/SpatialFlow

## What was added

| File | What it does |
|---|---|
| `nook/NookModels.kt` | Person, message and memory data classes |
| `nook/NookRepository.kt` | Firestore reads/writes and anonymous sign-in |
| `nook/NookViewModel.kt` | Room code, profile, messages, memories, now-playing logic |
| `nook/NowPlayingSync.kt` | Watches the player and posts the current song |
| `nook/NookScreen.kt` | All screens: pairing, header, Messages, Memories, profile dialog |
| `nook/NookCharacters.kt` | Animated characters, floating hearts, confetti |
| `nook/NookTheme.kt` | Pastel palette (light and dark) |
| `res/drawable/ic_nook.xml` | Heart icon for the bottom bar |

Changes to existing files: `MainActivity.kt` (Nook tab and sync start, upstream update check turned off),
`app/build.gradle` (Firebase, new applicationId `com.ourlittlenook.app`), `strings.xml` (app name).

## Step 1: Firebase (about 10 minutes, in a browser)

1. Go to https://console.firebase.google.com and create a project (turn Analytics off).
2. Add an **Android app** with package name `com.ourlittlenook.app`.
3. Download **google-services.json** and put it in the `app/` folder (next to `app/build.gradle`).
4. Build > **Authentication** > Get started > Sign-in method > enable **Anonymous**.
5. Build > **Firestore Database** > Create database (any region near you, production mode).
6. Firestore > **Rules** > paste the contents of `firestore.rules` > Publish.

## Step 2: Build (Android Studio)

1. Open the project folder in Android Studio and let Gradle sync.
2. Run on your phone (USB debugging) or use Build > Build APK(s), then send the APK to your love.
3. On both phones: open the app > **Nook** tab. One of you taps **Make a code** and sends it; the other types it in.

## Things to know

- The code in `rooms/{code}` is the only thing keeping strangers out. Use the generated one, don't pick "12345678".
- Reinstalling: type the same name again and you get your old profile back.
- The mini player may overlap or leave a gap near the message box. Tune `NookLayout.miniPlayerClearance` in `NookTheme.kt`.
- Song sharing can be turned off with the pill under the title.
- This was written without being able to compile it, so expect a few build errors on first sync. Paste them to Claude Code.
- If `google-services` 4.4.4 is rejected with the project's Android Gradle Plugin 9.1.0, change the version in `app/build.gradle`.

## Memories with pictures and a song (added in the 1.8.2 update)

- In the Memories tab, tap **Add pictures** (up to 3) and optionally attach a song.
  Tap **Use what's playing** to fill the song from the music player, or type any song name.
- Pictures are shrunk on the phone and saved inside the memory itself, so **no Firebase Storage
  or paid plan is needed**. Tap a picture to see it bigger; a song played from YouTube Music gets a **play** link.
- Memories made before this update still work; they just have no pictures.

## More Nook features (update 2)

- **Tap a memory picture** to play the song attached to it (and see the picture big). Songs typed by hand are searched on YouTube Music.
- **Our Playlist** tab: add what you're playing or type a song name; tap any song to play it. Both of you can add songs.
- **Hearts** on memories: tap the heart to show you love a memory.
- **Days together / next meet-up**: tap the chips at the top to set your anniversary and the next time you meet. Both phones see them.
- **Song | Video switch** in the player (online songs only): shows the video silently on the artwork while the app keeps playing the audio.

## Update 3: sharing, full-screen video, icons and new Fun tab

### Sharing a song
Share a song, then choose **Our Little Nook link** or **YouTube Music link** at the top of the Link Actions.
The old spatialflow.vercel.app links are gone.
- Nook link: `ourlittlenook://song/VIDEOID`. Tapping it on a phone with the app opens and plays the song.
  The message also includes the YouTube Music link as a backup, because some chat apps do not make custom links tappable.
- To make the Nook link tappable **everywhere** (optional, free): put `share-page/index.html` on GitHub Pages
  (new public repo > upload the file > Settings > Pages), then paste the address into `WEB_BASE` in `nook/NookLinks.kt`,
  for example `"https://yourname.github.io/ourlittlenook/"`. The page opens the app, or YouTube Music if the app is missing.

### Full-screen music video
In the full-screen player, switch to **Video**, then tap the **full-screen** button on the picture.
It turns landscape, shows the video big, and has play/pause, a seek bar and a close button. Tap the picture to hide or show them.
The sound still comes from the normal player. Video only exists for songs found on YouTube, and it can stop working if YouTube changes things.

### App icons
Settings > Appearance > App Icon now has six new designs. Tapping one changes the launcher icon straight away
(some launchers take a few seconds to refresh).

### The new Fun tab (Nook)
- **Thinking of you 💓**: tap the heart to send a heartbeat. Your love's phone buzzes (works while the app is running).
- **Today's question 💭**: a new question every day. Answers stay hidden until you both answer, then they appear together.
  Old answers are kept under "Our past answers".
- **Love jar 🫙**: write little notes. The jar wobbles when notes are waiting for you; pull one out to read it.
- **Date idea roulette 🎲**: tap the dice for a surprise date idea.

All of it uses the same Firestore room, and your existing security rules already cover it. Nothing new to set up.

## Update: customizing and new features

- **Customize (Nook tab):** tap the **🎨 Customize** pill under the title. Pick a theme (Strawberry, Lavender, Mint,
  Peach, Ocean, Cocoa, Midnight), choose Auto/Light/Dark, and set a background picture from your gallery. The cover
  slider makes the picture lighter or stronger so text stays readable. These choices are saved on your own phone only.
- **Tabs:** the tab row now scrolls sideways, so "Memories" is no longer cut off.
- **Memories:** saving can no longer hang while offline (it is kept on the phone and uploaded later), and it tells you
  when the pictures are too big or your name isn't set yet.
- **More stickers:** ☀️ morning, 🌙 goodnight and 🥺 miss you next to hug and kiss.
- **Send to our Nook:** in the player's three-dot menu, one tap adds the playing song to Our Playlist.
- **Skip silence:** Settings > Playback > Smart Listening.
- **Removed:** the music video feature (Song/Video switch, full-screen video, the "watch" button) and the
  "© 2026 Shubham Karande" line at the bottom of Settings.

Credit: this app is based on SpatialFlow by Shubham Karande (https://github.com/MythicalSHUB/SpatialFlow), Apache-2.0.
The LICENSE and NOTICE files stay in the project, which is what the license asks for.
