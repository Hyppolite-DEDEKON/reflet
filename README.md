<p align="center"><img src="store/en-US/banniere-1024x500.png" alt="Reflet shows your Android phone screen on a computer. A browser is enough." width="820"></p>

# Reflet

**Open source Android screen mirroring in a web browser.** Reflet shows your phone's screen, with sound, on any computer connected to the same Wi-Fi. There is nothing to install on the computer: no program, no extension, no cable, no USB debugging, no account.

[Lire en français](README.fr.md) · [Article](https://evrarts.didavie.net/blog/reflet-open-source-android-screen-mirroring-browser) · [Privacy policy](https://evrarts.didavie.net/reflet/privacy) · [License: GPL-3.0](LICENSE)

- Android 8.0 or later, sound from Android 10
- Windows, macOS, Linux or ChromeOS, through a recent browser
- Works on Wi-Fi or on the phone's own hotspot, even without internet access
- English, French, Spanish and Portuguese, light and dark themes
- Written in Java and JavaScript, with no third-party library

<p align="center">
<img src="store/en-US/capture-1.png" alt="The phone screen shown live on a computer" width="24%">
<img src="store/en-US/capture-2.png" alt="The address to type into the computer browser" width="24%">
<img src="store/en-US/capture-3.png" alt="The same number appears on the phone and the computer before sharing" width="24%">
<img src="store/en-US/capture-4.png" alt="Pause, hide, sound and dim buttons while sharing" width="24%">
</p>

## Contents

[Features](#features) · [How to use it](#how-to-use-it) · [Comparison](#how-it-compares) · [Build](#build-from-source) · [How it works](#how-it-works) · [Security and privacy](#security-and-privacy) · [Permissions](#permissions) · [Limits](#known-limits) · [Troubleshooting](#troubleshooting) · [Tests](#tests) · [Contributing](#contributing) · [License](#license)

## Features

**On the computer**
- Live view in the browser, full screen, with rotation
- Sound from your apps (Android 10+). The phone's speaker goes quiet while the computer plays the sound
- Save a PNG picture of the screen
- Draw on the image to point something out
- Up to three computers at the same time
- Automatic reconnection after a short network drop

**On the phone**
- Every new computer needs your approval, with a matching number on both devices
- Pause, hide the screen, mute the sound or stop, from the app; stop from the notification too
- Dark screen: the phone dims while the computer keeps showing the picture
- Hide notifications while sharing (optional, Android 10+; calls still get through)
- Three quality settings: automatic, smooth and sharp

| Quality | Longest side | Target frame rate | Maximum bitrate |
|---|---|---|---|
| Automatic | 1600 px | 30 fps | 5 Mbit/s, lowered when the network cannot keep up |
| Smooth | 1280 px | 60 fps | 7 Mbit/s |
| Sharp | 1920 px | 30 fps | 9 Mbit/s |

If the phone's video chip refuses a size, Reflet tries a smaller one.

## How to use it

1. Connect the phone and the computer to the same Wi-Fi. No Wi-Fi? Turn on the phone's hotspot and connect the computer to it.
2. In Reflet, tap **Share my screen**, then type the address it shows into the computer's browser.
3. Check that both devices show the same number, tap **Allow**, then accept Android's screen capture request.

To hear the sound, click **Turn on sound** on the computer: browsers only play sound after a click.

## How it compares

Reflet is an alternative to scrcpy, ScreenStream, Vysor, AirDroid Cast, ApowerMirror, LetsView and Microsoft Phone Link when you only need to **show** a phone on a computer. These tools do different jobs, so here is an honest summary (checked in December 2026).

| | Reflet | scrcpy | ScreenStream (browser modes) |
|---|---|---|---|
| License | GPL-3.0 | Apache-2.0 | MIT |
| App on the phone | Yes | No | Yes |
| Program on the computer | None, a browser | Yes | None, a browser |
| USB debugging | Not needed | Needed, except in OTG mode | Not needed |
| Works without internet | Yes | Yes | MJPEG: yes. WebRTC: no |
| Phone sound | Android 10+ | Android 11+ | MJPEG: no. WebRTC: yes |
| Control the phone | No | Yes | No |
| Viewing from another network | No | Possible with network setup | WebRTC: yes |
| Encrypted by the tool | No | Over ADB, depends on the setup | MJPEG: no. WebRTC: yes |

**Choose something else if** you want to control the phone from the keyboard and mouse (scrcpy), or share with someone who is far away (ScreenStream in WebRTC mode). Vysor, AirDroid Cast, ApowerMirror, LetsView and Phone Link are proprietary and offer extra features such as remote control or remote viewing, depending on the product and plan.

## Build from source

Reflet is not on Google Play yet, so for now you build it yourself.

**Android Studio:** open this folder, wait for the sync, then press Run.

**Command line:** you need JDK 17 or later and the Android SDK (platform 36).

```bash
git clone https://github.com/Hyppolite-DEDEKON/reflet.git
cd reflet
export ANDROID_HOME="$HOME/Android/Sdk"   # adjust to your SDK folder
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Without the Android SDK (Ubuntu):** `build-tools/build.sh OUTPUT_DIR KEY.jks` builds an APK using Ubuntu packages only, listed at the top of the script. The script expects a test key whose password is `android`. `OUTPUT_DIR` is erased at each build, so give it a folder of its own.

## How it works

```
Phone                                                     Computer (browser)
MediaProjection → MediaCodec (H.264) → LocalServer → WebSocket → MP4 fragments → <video>
Playback capture → PCM 48 kHz stereo → LocalServer → WebSocket → Web Audio
```

1. The phone runs a small HTTP and WebSocket server, bound to its local address (a random port from 7000 to 9999, different for each share).
2. The screen is encoded by the phone's hardware H.264 encoder.
3. The page wraps the raw H.264 stream in fragmented MP4 and plays it with Media Source Extensions. WebCodecs would be simpler, but browsers only allow it on secure pages, not on a local HTTP address.
4. When a computer cannot keep up, Reflet drops frames up to the next complete picture, so the delay does not build up. In automatic quality it also lowers the bitrate, then raises it again.

| File | Role |
|---|---|
| `core/LocalServer.java` | HTTP and WebSocket server, approvals, reconnection, limits. Plain Java, no Android dependency |
| `ScreenEncoder.java` | Screen capture and hardware H.264 encoding |
| `SoundCapture.java` | Sound from apps |
| `ShareService.java` | The running share and its notifications |
| `MainActivity.java`, `Ui.java`, `Scene.java` | Screens, components and the animated illustration |
| `Quiet.java` | "Do Not Disturb" rule used while sharing |
| `LocalNet.java`, `Prefs.java` | Local address and settings |
| `assets/viewer.html`, `assets/viewer.js` | The page opened on the computer |

The Java files are in `app/src/main/java/app/reflet/partage/`.

## Security and privacy

- **No picture leaves the phone before you approve the computer.** Each new request shows a number from 10 to 99 on both devices.
- No server on the internet, no account, no ads, no analytics. Video goes straight from the phone to the computer.
- The server refuses requests whose `Host` or `Origin` does not match its own address, which blocks attacks from other websites.
- After three refusals, a computer is blocked until the next share.
- When you hide the screen, frames waiting to be sent are dropped. Stopping closes the port and cancels all approvals.
- **The connection is plain HTTP: Reflet does not encrypt the video.** Someone on the same network could intercept it. Use a network you trust, not public Wi-Fi.

Found a security problem? Please write to mehahippolyte@gmail.com instead of opening a public issue.

## Permissions

| Permission | Why |
|---|---|
| Screen capture | Asked by Android at each share |
| Microphone (`RECORD_AUDIO`) | Android requires it to capture app sound. Reflet never listens to the microphone. You can refuse and share without sound |
| Notifications | Show requests from computers and let you stop sharing |
| Display over other apps (optional) | Dark screen, and reopening Reflet after unlocking |
| Do Not Disturb access (optional) | Hide notifications while sharing |
| Network, wake lock, foreground service | Reach the computer and keep the share running |

## Known limits

- View only: the computer cannot control the phone.
- Local network only, three computers at most.
- Android 15 and later stop the capture when the phone locks. Computers stay connected for 10 minutes; after unlocking, Android asks for your approval again.
- Some apps block the capture of their picture or sound, for example banking and streaming apps.
- While notifications are hidden, Android keeps its own system notifications in the shade.
- The automated tests run in Chrome. Other recent browsers that support Media Source Extensions with H.264 should work, but are not tested automatically.

## Troubleshooting

| Problem | What to try |
|---|---|
| The page does not open | Check that both devices are on the same network, and type `http://` with the port. Guest and public Wi-Fi often isolate devices: use the phone's hotspot |
| The picture is black in one app | That app blocks screen capture. Reflet cannot get around it |
| No sound | Allow the microphone permission, click **Turn on sound** on the computer, and check that you have Android 10 or later. Some apps block sound capture |
| The picture stutters | Choose **Smooth**, move closer to the router or use 5 GHz Wi-Fi |
| "Computer blocked" | Three requests were refused. Stop sharing and start again |

## Tests

The server is plain Java, so it runs on a computer with a looped video in place of the phone. The test opens the page in Chrome and checks approval, playback, rotation, pause, hiding, sound, locking, reconnection and refusals. You need Java, Chrome, Playwright for Python, and two H.264 Annex B videos with one AUD per frame: one portrait at 886 × 1920 and one landscape at 1600 × 720.

```bash
mkdir -p classes
javac -encoding UTF-8 -d classes app/src/main/java/app/reflet/partage/core/LocalServer.java test/ServerHarness.java
python3 test/browser_test.py classes portrait.h264 landscape.h264
```

## Contributing

Bug reports, translations and pull requests are welcome, in English or French.

- For a bug, give the phone model, the Android version, the browser and the steps to reproduce it.
- App texts are in `app/src/main/res/values*/strings.xml`, and the page's texts in `TEXTS` at the top of `assets/viewer.js`. Spanish and Portuguese would benefit from a native speaker's review.
- Code comments are in French. Comments in English are fine too.
- Please keep the app free of third-party libraries, trackers and remote servers.

## License

Copyright © 2026 Dèdékon Hyppolite Meha ([Evr'Arts Studio](https://evrarts.didavie.net)).

Reflet is free software under the [GNU General Public License v3.0](LICENSE): you may use, study, change and share it. If you distribute a modified version, you must share its source code under the same license.

The Schibsted Grotesk font is under the [SIL Open Font License](app/src/main/assets/fonts/OFL.txt). scrcpy, ScreenStream, Vysor, AirDroid, ApowerMirror, LetsView and Phone Link belong to their respective owners; Reflet is not affiliated with them.
