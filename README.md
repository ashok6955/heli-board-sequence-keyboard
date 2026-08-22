# My Keyboard

Android keyboard with three independent image backends and two preset-text shortcuts.

## Current behavior

- `B`, `N`, and `C` each use separate image lists.
- Every image in a list is selected in random order exactly once per round.
- When a round is complete, the following use begins a fresh random round.
- `OK` and `T2` insert their saved text into the current editor.

## Multi-phone sync

The current release stores images and round history on the device. To continue the same random round across phones, a cloud account and image storage are required. Firebase Authentication, Cloud Firestore, and Cloud Storage are the recommended implementation because a transaction can reserve one unused image globally before it is shared.

The keyboard can record that Android handed an image to the target app, but Android does not report whether a recipient actually received or opened it.

## Build

Use JDK 17 and run:

```powershell
./gradlew.bat :app:assembleRelease
```

The signed APK is created in `app/build/outputs/apk/release/app-release.apk`.
