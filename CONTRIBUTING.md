# Contributing

Thanks for helping. Net Watch is small on purpose, so please keep changes small too.

## Build and test

You need a JDK 17 and the Android SDK (platform 36).

```
./gradlew test
./gradlew assembleRelease
```

Dependencies are pinned by checksum in `gradle/verification-metadata.xml`. If you add or update one, regenerate that file and explain why in the pull request. Release builds need a signing key of your own, kept outside the repository.

## Rules that do not bend

- The optional connection test is the only thing that may use the network. It stays off by default, sends no data, and goes only to the address the user can see and change.
- No analytics, ads or tracking of any kind.
- The connection log stores events only, with no locations, network names, cell IDs or IP addresses, and stays within 30 days and 2,000 entries.
- The automatic fix must never loop, and must keep its limits (a pause after each run that grows while fixes fail, skipped during a call).
- New logic that can be tested without a phone should come with a unit test.

## Style

Plain Kotlin, framework views, few dependencies. Comments say why, not what. Plain English in the app and the docs.

## Pull requests

Open an issue or a Discussion first for anything bigger than a small fix. Keep each pull request to one change, and say how you tested it.
