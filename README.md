# Net Watch

<table align="center">
  <tr>
    <td align="center" width="240">
      <img src="docs/images/netwatch-icon.png" width="96" alt="Net Watch app icon: blue circle with a light blue radar target"><br>
      <b>Net Watch</b><br>watches your connection
    </td>
    <td align="center" width="240">
      <img src="docs/images/netwatch-fix-icon.png" width="96" alt="Net Watch Fix app icon: orange circle with a light blue radar target"><br>
      <b>Net Watch Fix</b><br>the companion your Samsung routine listens for
    </td>
  </tr>
</table>

<table align="center">
  <tr>
    <td align="center" width="160">
      <img src="docs/images/tray-watching.png" width="48" alt="Status bar icon while watching: three white concentric rings"><br>
      Watching
    </td>
    <td align="center" width="160">
      <img src="docs/images/tray-lost.png" width="48" alt="Status bar icon when the connection is lost: the rings with a cut on the right"><br>
      Connection lost
    </td>
  </tr>
</table>

Net Watch is a small Android app that tells you when your phone's internet connection has been lost, and can optionally fix it for you. It has no ads and no analytics, and it uses the network for one thing only: an optional connection test that is off until you switch it on. The log can be shared as plain text through the Android share sheet, but only when you press Share.

## Who it is for

- Android users who keep a VPN on all the time with a kill switch (for example Proton VPN's "Always-on VPN" and "Block connections without VPN"), especially on the move, driving, commuting or travelling, where the phone hands over between cell towers.
- People who rely on a mobile-only connection, with no Wi-Fi to fall back on.

## The problem

When the phone moves to a new cell tower, or the mobile link stalls, the VPN can keep showing "connected" while nothing gets through. With the kill switch on, every app is cut off, silently, and stays stranded until you notice and toggle airplane mode or mobile data yourself. Android reports the VPN as fine, so nothing warns you.

## The gap it fills

Android and VPN apps watch the VPN, not the link underneath it. Net Watch watches the real cell or Wi-Fi link under the VPN and tells you within seconds when it is stranded. It keeps a private log of outages. On Samsung phones it can fix the problem with one tap, or automatically, through a routine you set up yourself, with no root, no extra privileges and no Wi-Fi.

## What it is not

Not a VPN, not a speed test. It sends no data about you or your phone anywhere, and it does not change your VPN settings.

## Why it exists

With an Android VPN such as Proton VPN and its kill switch turned on, moving between cell towers can leave your connection stranded. The kill switch keeps blocking traffic, the VPN does not always reconnect on its own, and Android may still show the VPN as connected. You notice only when a page will not load. Toggling mobile data or airplane mode usually makes the phone and the VPN app reconnect, but it means noticing the problem first and then digging through settings.

Net Watch notices for you, tells you, and on a Samsung phone can trigger the toggle for you.

## What it does

- Watches the default network and the real networks underneath a VPN. If the VPN is up but the link below it is gone or stuck, that counts as lost.
- Optional **connection test** (off by default): Android does not test a VPN tunnel itself, so a dead tunnel can still show Connected. With the switch on, Net Watch opens a connection to a test address through whatever the phone uses, VPN included, and closes it again. You choose how often: 15 or 30 seconds, or 1, 2, 5, 10 or 15 minutes (the default is 30 seconds). Two rounds in a row, about 5 seconds apart, in which no test address answers count as a loss (three rounds if you enter only one address), with the usual wait, notice and fix. No data is sent, but whoever runs the address sees a connection from your (VPN) address. You can change the address; the default is 9.9.9.9 (Quad9, a Swiss non-profit), and 1.1.1.1 (Cloudflare) only if the first fails or does not answer within a second. Both are numbers, so the test needs no name lookup; enter a name instead if you also want to notice when only name lookup is broken. An address that has never answered never raises an alert. The test does not run while the phone is asleep.
- While airplane mode is on, and while a routine fix runs, a loss is not an outage and raises no alert. After a wait you choose (none, 5, 10 or 30 seconds; the default is 10) it posts one notice per outage: "Network connection lost". With no wait, short drops will raise alerts.
- The notice has a button. On a Samsung phone with the routine set up, **Go** opens the small Net Watch Fix app, and your Samsung routine turns airplane mode on for a few seconds so the phone registers on the cell network again. On any other phone, or without the routine, the button opens the system network panel.
- Optional **automatic fix** (off by default, Samsung routine only): once the wait has passed, Net Watch opens Net Watch Fix for you (not while Wi-Fi is asking for a sign-in page: you are still alerted, and the log says so). While the connection stays lost it tries again, one minute after a fix that worked and with a pause that grows from 2 to 15 minutes after fixes that failed. It is skipped during a call or when airplane mode is already on. In the background it needs the optional "appear on top" permission.
- Net Watch never assumes a fix worked: it keeps watching and logs "back in N s" or "no change".
- A **connection log** of events (lost, restored with the outage length, brief drops, fix attempts and their outcome, airplane mode on and off, mobile data and Wi-Fi switched on or off, the mobile network gone or back, watching started or stopped, start at boot). Airplane mode is never counted as an outage. If you mostly use the log, the switch "Always open with the log" opens it first.
- Only a small tray icon shows while watching.

Net Watch does not control your VPN app.

## Compatibility

| | Works on |
|---|---|
| Watching, alerts, connection log, Network settings button | Android 10 and newer, any maker |
| Go button and automatic fix through a routine | Samsung phones with Modes and Routines (One UI), plus the Net Watch Fix app |
| Built for | Android 15 (target), checked to build against Android 16 |
| Tested on | Samsung Galaxy S24 Ultra (One UI), and Android 14 and 16 emulators. Other phones and versions are expected to work but have not been tested. |

On other makers the app works as an alert and a log, with a button to the system network panel. Some makers (Samsung, Xiaomi and others) stop background apps to save battery: set Net Watch's battery use to "Unrestricted" so it keeps watching.

On Android 15 the screens are drawn edge to edge; Net Watch pads its screens for the status bar, cutout and navigation bar so nothing sits underneath them.

## Samsung routine fix

Android does not let an app switch airplane mode or mobile data itself. On a Samsung phone a Modes and Routines routine can do it for Net Watch. This needs the second APK, Net Watch Fix, which has no permissions at all. In the app, see "Samsung routine setup guide".

This works only on Samsung phones with Modes and Routines. Menu names can differ between One UI versions.

How it works: Net Watch Fix is a tiny second app with its own icon (orange). When it opens, a Samsung routine turns airplane mode on. When it closes a few seconds later, Samsung undoes that, so the phone reconnects to the cell network. Net Watch does not assume this worked: it keeps watching and writes the outcome in the connection log. The main Net Watch app does not trigger the routine, only Net Watch Fix does.

### Setup

1. Install both APKs: Net Watch and Net Watch Fix.
2. Open Modes and routines: Settings, Modes and routines, Routines tab.
3. Tap + to add a routine.
4. Under If, tap Add what will trigger this routine, choose "App opened", then choose Net Watch Fix (the orange icon, its own app, not "Net Watch"). Tap Done.
5. Under Then, tap Add what this routine will do, choose "Airplane mode" and set it to On. Add nothing else. Tap Done.
6. Open the routine's settings and set "When routine ends" to "Return to status before routine ran".
7. Save it with a name such as "Net Watch fix". Make sure the routine switch is on.
8. Test it with the Test button in the app's Samsung routine setup guide: airplane mode should turn on, and turn off again when Net Watch Fix closes by itself after a few seconds.
9. In Net Watch, leave Fix method on Automatic. The Go button on the notice, and the automatic fix if you turn it on, will then start Net Watch Fix. If Net Watch Fix is not installed, Go opens the Network settings panel instead.

### Keep Bluetooth connected during a fix

By default, airplane mode turns Bluetooth off, so a fix would drop your earbuds or watch for a few seconds. Android can remember that you want Bluetooth to stay on in airplane mode. Teach it once with a second routine:

1. In Modes and routines, tap + to add a routine.
2. Under If, choose "Start manually".
3. Under Then, add these four actions in this order: Airplane mode On, Bluetooth On, Airplane mode Off, Bluetooth Off.
4. Save it with a name such as "Net Watch Bluetooth setup", then tap its play button once.

Android shows a notice, "Keeping Bluetooth on": Bluetooth will now stay on while airplane mode is on. The last action leaves Bluetooth off for everyday use, as before; whenever you turn it on yourself, the next fix keeps it on and your device stays connected.

The choice survives a restart. Run the routine again after a factory reset, or if you turn Bluetooth off yourself while airplane mode is on (Android then learns the opposite). You can also do the same four steps by hand instead of with a routine. Do not add these steps to the Net Watch fix routine itself: it would turn Bluetooth off after every fix.

### Notes

Opening Net Watch Fix is harmless if no routine exists. While the connection stays lost, the automatic fix tries again: one minute after a fix that worked, and after fixes that failed with a pause that grows from 2 to 15 minutes. It is skipped during a call or when airplane mode is already on. Android does not let an app start another app from the background unless it has the optional permission "Allow Net Watch to appear on top" (a button on the main screen). Net Watch never draws anything on top of other apps. Without that permission the automatic fix only tells you to tap Go. With the screen off, Net Watch first turns the screen on, black and at the lowest brightness, because a routine sees an app as opened only on a screen that is on. The phone stays locked and the screen goes off again by itself; a touch closes the black screen. "Test with the screen off" on the main screen tries this out.

## Permissions and privacy

| Permission | Why |
|---|---|
| ACCESS_NETWORK_STATE | see whether the connection is up |
| INTERNET | only for the optional connection test, off by default. With the test off, Net Watch makes no connections |
| POST_NOTIFICATIONS | show the notices |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE | keep watching in the background |
| RECEIVE_BOOT_COMPLETED | optional start when the phone starts |
| WAKE_LOCK | keep the phone awake for the few seconds of a wait or a fix, so its timer fires on time with the screen off |
| SYSTEM_ALERT_WINDOW | optional, you grant it: lets the automatic fix start Net Watch Fix from the background. Net Watch never draws an overlay |

Settings and the log stay in the app's private storage, and are excluded from Android backup and device-to-device transfer.

### The connection log

The log records events only, not a constant poll. Each entry has the local time, an event and a short detail such as "Wi-Fi lost". It never records locations, network names (SSIDs), cell IDs or IP addresses. It keeps at most 30 days and 2,000 entries, whichever comes first, and drops the oldest. The log screen groups entries by day with a summary (outages and total time offline), updates while it is open, and has Clear (with a confirmation) and Share (plain text, only when you press it). On a Samsung phone with Net Watch Fix installed it also has **Run fix**, which opens Net Watch Fix at once and logs the outcome; without it the button opens the setup guide, and on other phones the network settings. Running the fix drops the mobile connection for a few seconds, so not during a call. To see the log first each time you open Net Watch, switch on "Always open with the log" on the main screen; Back returns to the main screen.

## Limits

- The tray icon belongs to the quiet "Net Watch" notice: Android shows no icon without it. If you swipe the notice away, Net Watch puts it back at once, silently, so the icon stays while watching. To remove both, turn watching off.
- The routine fix works only on Samsung phones with Modes and Routines, and depends on Samsung undoing the routine's action when Net Watch Fix closes.
- Android may refuse to start another app from the background; without the optional "appear on top" permission the automatic fix only tells you to tap Go.
- With the screen off the automatic fix has worked in tests and in a real loss on the phone named above. A loss after the phone has been idle for hours, for example at night, has not been seen yet.
- Airplane mode briefly disconnects Bluetooth devices.
- Mobile data and Wi-Fi lines show the setting changed, not who changed it (a change during airplane mode or a fix is marked).
- A VPN whose tunnel has died while the link underneath it is fine can still show Connected, because Android does not test the tunnel itself. Switch on the connection test to catch this.
- The connection test is only as good as its address: if every test address is down or blocked, that looks like a loss.
- It cannot tell why a connection died, only that it did.

## Build

You need a JDK 17 and the Android SDK (platform 36). From the project folder:

```
./gradlew test
./gradlew assembleRelease
```

This builds two APKs: `app` (Net Watch) and `fix` (Net Watch Fix). Without signing settings the release build is unsigned, so a fresh clone builds. To sign, set `NETWATCH_KEYSTORE`, `NETWATCH_KEY_ALIAS`, `NETWATCH_STORE_PASSWORD` and `NETWATCH_KEY_PASSWORD` as environment variables or in `~/.gradle/gradle.properties`; both APKs must use the same key, and the keystore must stay outside the repository. Releases are signed with v2 and v3 signatures. Dependencies are pinned by checksum in `gradle/verification-metadata.xml`, and the Gradle wrapper is pinned by checksum. Net Watch has no runtime libraries beyond the Android platform and the Kotlin standard library. `tools/render_icons.py` regenerates the images in `docs/images/` from the apps' own vector drawables.

## Getting help

- Questions and ideas: use Discussions on the GitHub repository.
- Bugs: open an Issue and fill in the template (phone, Android version, Net Watch version, VPN app, whether the routine is set up, and the relevant part of the connection log, with anything personal removed).
- Security problems: report them privately, see below.

## Security

Please report vulnerabilities privately through the repository's Security tab ("Report a vulnerability"), or by email as described in [SECURITY.md](SECURITY.md). Do not post them as public issues.

Contributions are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT, see LICENSE. Copyright 2026 RexStarBSV.

## Screens

<p align="center">
  <img src="docs/images/screen-main.png" width="300" alt="Net Watch main screen: Connected, watching on, no wait, start when the phone starts, always open with the log, connection test every 30 seconds, automatic Samsung routine fix, the button Test with the screen off, version 1.2.0 build 24">
</p>

<br><br>

<p align="center">
  <img src="docs/images/screen-log.png" width="300" alt="Net Watch connection log: the buttons Run fix, Share log and Clear log on one row, then a loss found by the connection test, Net Watch Fix opened by the automatic fix, airplane mode on for one second and the connection back in 3 seconds, version 1.2.0 build 24">
</p>

<br><br>

<p align="center">
  <img src="docs/images/screen-routine.png" width="300" alt="Samsung routine setup guide inside Net Watch: how the routine works and the setup steps">
</p>
