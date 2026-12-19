# Nova TV

A minimal, private IPTV player for **Android TV** (also runs on Android phones).
Xtream Codes only.

## What's in it

- **Left menu:** Home, Search, Live TV, TV guide, Movies & Series, Favorites, and your profile/Settings.
- **Home:** the channel you watched last with a big Watch button, your favorites, recently watched channels,
  and movies/series you're partway through.
- **Live TV:** categories, channel list with what's on now and next.
- **TV guide:** a time grid per category or favorites; jump to 2 days ago, yesterday, tonight or tomorrow.
  Past shows play from the start when your provider records that channel (catch-up, marked ⟲).
- **Movies & Series:** poster grids with categories, detail pages, seasons and episodes, "My list",
  resume where you stopped, next episode plays automatically.
- **Search:** channels, movies and series.
- **Player:** pause, rewind live TV up to 2 hours and Go live (on channels your provider records),
  quality, audio language and subtitles, channel list, favorite / My list.
- **Auto-switch:** if a channel freezes, the app switches to another entry in your playlist that carries
  the same channel ("now playing stream 2 of 4").
- **Stream quality:** the player shows resolution, frame rate, video codec/HDR and audio format/channels as badges;
  "Stream info" adds bitrates, sample rate, dropped frames and a simple Picture/Sound rating. Channels you've
  watched show their last-seen quality in the lists.
- **Layouts:** Classic (icon menu + list + preview), Cinema (top menu + big tiles), Compact (labelled menu + dense list),
  plus two with their own features:
  - **Theater:** top bar with search, welcome banner with "Refresh data", popular movies/shows rows, category sidebar
    with counts beside channel cards, sort (default / A–Z / number), A–Z jump bar, colored remote keys
    (red = favorite, green = catch-up guide, yellow = sort, CH = page), and a player with the channel list docked
    beside the video (filter box, full-screen toggle).
  - **Live & Media:** sidebar that switches between Live and Media; your own channel lists ("+ New list", hold OK
    on a channel to add it); channel list with what's on and time left, where the focused channel plays live in a
    preview; a page per channel (watch full screen, from the start, TV guide); a Media home with Continue watching,
    Popular, Recently added and two "pick something for me" buttons; series pages with episode cards, watched ticks,
    time left, like/dislike/love and similar titles.
- **Themes:** 6 ready-made themes, 8 accent colors and 5 background tones, saved per profile.
- **Profiles:** up to 6, each with its own favorites, history, list and progress. Kids profiles only show
  children's categories, and leaving a kids profile needs the PIN when one is set.

## Remote control

| Where | Key | What happens |
|---|---|---|
| Channel list | OK | Play |
| Channel list | Hold OK / Menu | Add or remove favorite |
| Player (no controls shown) | Up / Down, Ch+ / Ch− | Previous / next channel |
| Player | Left / Right | Rewind / forward (30 s live, 10 s movies) |
| Player | OK | Show the control bar |
| Player | Back | Hide controls, then back to the list |
| Guide | Left / Right at the edge | Scroll the time |

## Security

- Server, username, password and favorites are encrypted with **AES-256-GCM**
  using a key held in the **Android Keystore** (secure hardware on most TVs).
  The key can't be copied off the device.
- Credentials are only saved after the server accepts them. Sign out wipes
  every stored value and destroys the key.
- Optional **4-digit PIN** (PBKDF2-SHA256, 120,000 rounds, random salt). The app
  re-locks every time it goes to the background. After 5 wrong tries it locks
  for 30 s, doubling with each further miss (up to 30 min).
- **https is required by default.** A plain http:// server is refused unless
  you switch on "Allow unencrypted connection" at sign-in (many Xtream
  providers only offer http; with it, your password travels unencrypted).
- Only system certificate authorities are trusted; user-installed certificates
  (used by interception proxies) are ignored. Redirects from https to http are
  refused.
- Screenshots and screen recording are blocked (FLAG_SECURE).
- No backups (cloud or device-to-device), no analytics, no ads, no third-party
  SDKs that phone home. The only permission is Internet.
- Release builds are shrunk and obfuscated with R8, and all logging is stripped,
  so stream URLs (which carry your credentials) never reach the system log.

Note: the Xtream protocol itself puts the username and password in every
request URL. That's how all Xtream players work and can't be changed by the
app; using an https server is what protects them in transit.

## Building the APK with GitHub (free)

1. Create a new **private** repository on GitHub and upload everything in this
   folder (including the hidden `.github` folder).
2. Open the **Actions** tab. The "Build APK" workflow runs on every push
   (or press **Run workflow**). It takes about 5 minutes.
3. Open the finished run and download **NovaTV-apk** under Artifacts. Unzip it
   to get `NovaTV.apk`.

### Your own signing key (recommended)

Without it, each build is signed with a throwaway key, so you'd have to
uninstall the old version before installing a new one. To fix that, run this
once on any computer with Java installed:

```
keytool -genkeypair -v -keystore nova.jks -alias nova -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 nova.jks > nova.jks.b64      # on macOS: base64 -i nova.jks -o nova.jks.b64
```

Then in the repository go to **Settings > Secrets and variables > Actions** and
add: `NOVA_KEYSTORE_B64` (contents of nova.jks.b64), `NOVA_KEYSTORE_PASSWORD`,
`NOVA_KEY_ALIAS` (`nova`), `NOVA_KEY_PASSWORD`. Keep `nova.jks` somewhere safe.

## Installing on the TV

- **Downloader app** (Google TV / Fire TV): put the APK somewhere with a direct
  link and open it in Downloader, or
- **USB stick** + a file manager on the TV, or
- **adb**: `adb connect <tv-ip>` then `adb install NovaTV.apk`.

You'll need to allow installing apps from that source in the TV's settings.

## Building locally

Android Studio (Ladybug or newer) → Open this folder → Build > Build APK(s).

Tech: Kotlin, Jetpack Compose, Media3/ExoPlayer (HLS + MPEG-TS), OkHttp, Coil.
minSdk 26 (Android 8+), targetSdk 35.
