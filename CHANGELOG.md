# Changelog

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
