# Nova TV

A minimal, private IPTV player for **Android TV**. Xtream Codes only, live TV
with categories and favorites.

## Using it

| On the remote | What happens |
|---|---|
| OK on a category | Shows that category's channels |
| OK on a channel | Plays it |
| Hold OK (or Menu) on a channel | Adds / removes it from Favorites |
| Up / Down (or Ch+ / Ch−) while watching | Previous / next channel in the same list |
| OK while watching | Shows the channel banner |
| Back while watching | Returns to the list, on the same channel |

If a stream stops, the player reconnects by itself up to 3 times.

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
