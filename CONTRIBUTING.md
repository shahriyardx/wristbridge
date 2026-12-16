# Contributing

Thanks for helping! Bug reports, ideas and pull requests are all welcome.

## Reporting a bug

Open an issue with the **Bug report** template. Please include your watch model, Wear OS version, iPhone model and iOS version. Logs help a lot:

- Watch: `adb logcat --pid=$(adb shell pidof dev.wristbridge)`
- iPhone app: **Settings › About › Link Log**

## Building

See the [README](README.md#install). In short:

```sh
./gradlew testDebugUnitTest lint assembleDebug                      # watch app
xcodegen --spec ios/project.yml && xcodebuild test \
  -project ios/WristBridge.xcodeproj -scheme WristBridge \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro'           # iPhone app
```

## Releasing (maintainers)

1. Bump `versionCode`/`versionName` in `app/build.gradle.kts` and `MARKETING_VERSION` in `ios/project.yml`; add a `CHANGELOG.md` entry.
2. The watch release key lives outside the repo in `~/.wristbridge/` (`release.jks` + `keystore.properties`). Keep a backup: losing it means users can't update over an existing install.
3. `scripts/release.sh` builds `dist/WristBridge-<version>.apk`, `.ipa` and `SHA256SUMS.txt`.
4. Tag `v<version>` and attach the files to a GitHub release.

## Pull requests

- Keep changes focused; one feature or fix per pull request.
- Add or update tests for logic (protocol parsing, sync, transfers). Both apps have unit tests.
- Match the surrounding style: Kotlin and Compose for Wear OS on the watch, SwiftUI on the iPhone.
- If you change the Bluetooth protocol, update [protocol/README.md](protocol/README.md) and the fixtures in `protocol/fixtures/`, so both apps stay in sync.
- Don't break the basics that work without the iPhone app (notifications, calls, music, contacts).

## License

By contributing you agree that your contributions are licensed under the [GPL-3.0](LICENSE).
