# Security policy

## Reporting a vulnerability

Please report security problems privately, not in a public issue.

1. Preferred: use GitHub private vulnerability reporting. On the repository page open the **Security** tab and choose **Report a vulnerability**.
2. Fallback: email RexStarBSV@protonmail.com with "Net Watch security" in the subject.

Please do not send connection logs or screenshots that contain personal details. Describe the problem and the steps to reproduce it. If a log excerpt is needed, remove anything personal first.

## What is in scope

- Anything that lets another app or another person make Net Watch itself change a setting, or fire the automatic fix, without the owner's approval.
- Anything that can leave airplane mode in a state the owner did not choose because of a fault in Net Watch.
- Anything that leaks the connection log or the settings to another app or person.
- Anything that bypasses the lock-screen guard on the Go notification button.

Net Watch uses the network only for its optional connection test, which is off by default and sends no data. Any connection while the test is off, or a way to make it send data off the phone, is also in scope.

Out of scope: opening Net Watch Fix, by any app or by hand, is by design (it only triggers the owner's own routine and does nothing without one); problems in Samsung's Modes and Routines itself (report those to Samsung), problems that need a rooted or already compromised phone, and the fact that Android does not let an ordinary app toggle radios.

## Supported versions

Only the latest release is supported. Please check that the problem still exists in the latest release before reporting.

## What to expect

This is a small project kept by one person. You should get a first reply within about 7 days. A confirmed problem is fixed as soon as reasonably possible, and the fix is released with a note in the changelog. You will be credited by the name you choose unless you prefer not to be.
