# Changelog

## 1.2.0

- The automatic fix now works with the screen off: the screen turns on black, at the lowest brightness, for the few seconds of the fix. The phone stays locked. Needs Net Watch Fix 1.1.0.
- No limit of 3 runs an hour any more. The pause is one minute after a fix that worked, and grows from 2 to 15 minutes after fixes that failed.
- While the connection stays lost, the automatic fix tries again after each pause. Before, it ran once for each loss.
- New button on the main screen, "Test with the screen off".
- The log says whether the screen was on or off at a fix, and when airplane mode did not switch.

## 1.1.0

- New optional connection test, off by default. Android can keep reporting a connection when a VPN tunnel has died or a link has stalled, and Net Watch then noticed nothing. With the test on, Net Watch opens a connection to a test address and closes it again; two rounds in a row, about 5 seconds apart, in which no test address answers count as a loss (three rounds if you enter only one address). You choose how often it tests (15 seconds to 15 minutes; 30 seconds unless you change it) and which address it uses. No data is sent.
- For this test Net Watch now has the INTERNET permission, which earlier versions did not have. With the test off it makes no connections.

## 1.0.4

- The connection log has a "Run fix" button, next to Share log and Clear log (Samsung phones with Net Watch Fix installed), so you can run the fix without waiting for an alert. It works even when "Network settings panel only" is chosen, and shows "Fixing..." until the outcome is logged. Without Net Watch Fix it opens the setup guide; on other phones it opens Network settings.
- The log screen now updates by itself while it is open.

## 1.0.3

- New switch on the main screen, "Always open with the log", off by default: opening Net Watch goes straight to the connection log, and Back returns to the main screen. The Net Watch notice does the same.
- Tapping the notice while Net Watch is already open no longer opens a second copy of the main screen.

## 1.0.2

- The connection log now records "Mobile data: on/off" and "Wi-Fi: on/off" when those settings change, and "Mobile data network: gone/back" when the mobile network disappears or returns. A change made during airplane mode or a Net Watch fix is marked as such. Events only: no network names, addresses or places.
- Turning mobile data off yourself is no longer treated as an outage: if mobile data is switched off and no other network is up (including Wi-Fi turned off while mobile data is off), Net Watch logs it and does not alert or run the automatic fix. A real loss with mobile data on works as before. With no wait set, a new loss is held for 1.5 seconds so the setting can be read first. The note on the main screen follows the live setting.
- Mobile data and Wi-Fi changes are now noticed reliably: Wi-Fi from Android's Wi-Fi state broadcast, mobile data from the phone's own data setting (re-read when the mobile network comes or goes and when any system setting changes). Reading it no longer fails on Android 15.
- Airplane mode is now logged each time it is switched: the state in each broadcast is used, and a short re-check catches one that was missed.
- The note "(during airplane mode or a Net Watch fix)" is now added only while airplane mode is on or a fix is running, not in the settle time after.
- On a Wi-Fi sign-in page you are still alerted, but the automatic fix is skipped and the log says so.
- The wait before an alert and the fix timers now fire on time with the screen off: Net Watch holds the phone awake only for the few seconds of a wait or a fix (new normal permission, WAKE_LOCK).
- If Android stops Net Watch and refuses to bring it back, the log says "Net Watch was stopped by Android; open it to resume" and a notice opens the app.
- After a restart during an outage the log says "Outage end unknown (Net Watch was not watching)" instead of a false "Connection restored"; a link that is still down opens a new outage.
- A log file that cannot be written no longer stops watching: events stay in memory until the next successful save.
- The version and build number (for example "Version 1.0.2 (build 17)") are shown on the main screen and under the log heading.

## 1.0.1

- The tray icon stays while watching: swiping the quiet notice away puts it straight back, silently (Android shows no tray icon without its notice). Opening Net Watch also restores it. Before, a swiped notice stayed gone, with no icon, until watching restarted.

## 1.0.0 (first public release)

- Watches the default network and tells you when the connection is lost, after a wait you choose (none, 5, 10 or 30 seconds; the default is 10).
- VPN aware: with a VPN as the default network, the link underneath it is checked too, so a stuck cell link is noticed even while the VPN still looks up. No false outage at start.
- One high-importance notice per outage, with a Go or Network settings button. A short quiet notice when the connection is back. A drop that returns within the wait is logged as one "Brief drop" line.
- Samsung routine fix: a separate tiny app, Net Watch Fix (no permissions), that a Samsung Modes and Routines routine can watch; Go opens it, the routine turns airplane mode on for a few seconds, and Net Watch logs whether the connection came back. A setup guide is in the app and the README.
- Optional automatic fix, off by default: after the wait, open Net Watch Fix. At most 3 runs an hour, a pause that doubles after each failed run, skipped during a call. Needs the optional "appear on top" permission to work in the background.
- On other phones the button opens the system network panel.
- Airplane mode is never an outage: while it is on (and for a few seconds after), and while a routine fix runs, no alert, no outage and no automatic fix; the log says "Airplane mode on" and "off" and one line for a routine fix such as "airplane mode on for 3 s, back in 4 s".
- Connection log: events only, kept for 30 days or 2,000 entries, with a daily summary, Share and Clear.
- Quiet tray icon only while watching (a Radar icon, with a cut ring while the connection is lost). Screens fit Android 15 edge to edge. No INTERNET permission.
