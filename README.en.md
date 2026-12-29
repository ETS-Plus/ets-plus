# ÉTS+

[Français](README.md)

Your ÉTS schedule, grades and mail, in one app for Android and iPhone. On Android, transit too.

No account to create, no server between you and the school. Sign in with your ÉTS account and that's it.

- [Google Play](https://play.google.com/store/apps/details?id=ca.synocti.etsplus)
- [App Store](https://apps.apple.com/ca/app/id6843851250)
- [APK](https://github.com/ETS-Plus/ets-plus/releases/latest), which updates itself
- [ets.synocti.ca](https://ets.synocti.ca/en/)

Made by [Studio Synocti](https://synocti.ca). Not an official ÉTS app.

## The code

- `shared`, what both apps share (Kotlin Multiplatform and Compose Multiplatform)
- `app`, the Android app
- `iosApp`, the iPhone app and its widgets

## Build

Android

```
./gradlew assembleGithubRelease
```

iPhone, on a Mac with Xcode and [XcodeGen](https://github.com/yonaskolb/XcodeGen), with your own team in `DEVELOPMENT_TEAM` of `iosApp/project.yml`

```
cd iosApp
xcodegen generate
open ETSPlus.xcodeproj
```
