# ÉTS+

[English](README.en.md)

Ton horaire, tes notes et tes courriels de l'ÉTS, dans une seule app pour Android et iPhone. Sur Android, le transport en plus.

Pas de compte à créer, pas de serveur entre toi et l'école. Tu te connectes avec ton compte ÉTS et c'est tout.

- [Google Play](https://play.google.com/store/apps/details?id=ca.synocti.etsplus)
- [App Store](https://apps.apple.com/ca/app/id6843851250)
- [APK](https://github.com/ETS-Plus/ets-plus/releases/latest), qui se met à jour tout seul
- [ets.synocti.ca](https://ets.synocti.ca)

Fait par [Studio Synocti](https://synocti.ca). Pas une app officielle de l'ÉTS.

## Le code

- `shared`, ce que les deux apps partagent (Kotlin Multiplatform et Compose Multiplatform)
- `app`, l'app Android
- `iosApp`, l'app iPhone et ses widgets

## Compiler

Android

```
./gradlew assembleGithubRelease
```

iPhone, sur un Mac avec Xcode et [XcodeGen](https://github.com/yonaskolb/XcodeGen), en mettant ta propre équipe dans `DEVELOPMENT_TEAM` de `iosApp/project.yml`

```
cd iosApp
xcodegen generate
open ETSPlus.xcodeproj
```
