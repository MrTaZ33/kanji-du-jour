# Kanji du jour — consignes pour Claude

## Toujours actif : skill ponytail

Applique le skill `ponytail` (`.claude/skills/ponytail/SKILL.md`, niveau **full**) à chaque tâche de code dans ce dépôt, dès le début de la session, sans attendre qu'on le demande. Il reste actif jusqu'à ce que l'utilisateur dise « stop ponytail » ou « normal mode ».
Source : https://github.com/DietrichGebert/ponytail (licence MIT).

## Livraison de l'APK

- Nom du fichier livré : `KanjiDuJour-v<versionName>.apk` (ex. `KanjiDuJour-v1.5.apk`), à la racine du dépôt.
- Incrémenter `versionCode` et `versionName` dans `app/build.gradle.kts` à chaque nouvelle version.
- Signer avec `kanjidujour.jks` / `keystore.properties` (non versionnés, fournis par l'utilisateur) pour que la mise à jour s'installe par-dessus.

## Projet

- App Android (Kotlin, vues classiques + Material 3), minSdk 26, targetSdk 35.
- Données kanji : `app/src/main/assets/kanji.json`, générées par `tools/build_data.py`.
- L'utilisateur parle français : réponses et textes de l'app en français.
