# Mainichi : consignes pour Claude

## Toujours actif : skill ponytail

Applique le skill `ponytail` (`.claude/skills/ponytail/SKILL.md`, niveau **full**) à chaque tâche de code dans ce dépôt, dès le début de la session, sans attendre qu'on le demande. Il reste actif jusqu'à ce que l'utilisateur dise « stop ponytail » ou « normal mode ».
Source : https://github.com/DietrichGebert/ponytail (licence MIT).

## Autres skills du dépôt (`.claude/skills/`)

- `ui-ux-pro-max` (nextlevelbuilder, MIT) : à utiliser pour tout travail d'interface. Design retenu : style « papier / encre » (E-Ink), un seul accent vermillon, vert réservé à la progression, Noto Serif JP pour le japonais, cibles tactiles ≥ 48 dp, pas d'emoji comme icône.
- `edge-to-edge`, `android-intent-security`, `android-permissions-security` (Google `android/skills`, Apache 2.0) : bonnes pratiques Android. Chaque écran passe par `setScreen()` (`Screen.kt`) pour gérer les barres système.
- `material-3` (hamen/material-3-skill, MIT) : tokens Material 3 (couleur, typo, formes, espacements), catalogue de composants, audit d'écran. Ses exemples sont en Compose : transposer les tokens dans `themes.xml` / `colors.xml` et les styles des vues XML. Le style « papier / encre » ci-dessus prime sur ses valeurs par défaut (couleur dynamique, Roboto, coins très arrondis).
- `frontend-design` (anthropics/skills, Apache 2.0) : direction artistique et autocritique avant de coder. La direction fixée ici (papier / encre, accent vermillon) est le brief : elle passe avant les mises en garde du skill contre ces mêmes styles.
- `unslop` (cursor/plugins, pstack, MIT) : à appliquer à tout texte visible (textes de l'appli, README, CHANGELOG). Exception : on garde les guillemets français « ».

## Livraison de l'APK

- Nom du fichier livré : `Mainichi-v<versionName>.apk` (ex. `Mainichi-v2.3.0.apk`), à la racine du dépôt (supprimer l'ancien).
- Versionnage sémantique `MAJEUR.MINEUR.CORRECTIF` : modifier seulement `major` / `minor` / `patch` dans `app/build.gradle.kts` (`versionCode` en découle).
  - **MAJEUR** : rupture pour l'utilisateur (fonction retirée, navigation refaite, données migrées ou perdues). Remet MINEUR et CORRECTIF à 0.
  - **MINEUR** : nouvelle fonction compatible. Remet CORRECTIF à 0.
  - **CORRECTIF** : correction ou ajustement sans nouvelle fonction.
- Ajouter une entrée dans `CHANGELOG.md` et un tag git `vX.Y.Z` à chaque livraison.
- Signer avec `kanjidujour.jks` / `keystore.properties` (non versionnés, fournis par l'utilisateur) pour que la mise à jour s'installe par-dessus.

## Projet

- App Android « Mainichi », ex « Kanji du jour ». L'identifiant `com.kanjidujour.app` et le keystore ne changent pas, sinon les mises à jour ne s'installent plus par-dessus.
- Kotlin, vues classiques et Material 3, minSdk 26, targetSdk 35.
- Données kanji : `app/src/main/assets/kanji.json`, générées par `tools/build_data.py` (KANJIDIC2 et JMdict de jamdict, plus `JMdict.gz` multilingue d'EDRDG pour les traductions françaises). Lecture principale kun pour les kanji courants seuls (人 → ひと) : `tools/main_kun.py`, à lancer après `build_data.py`. Formes des clés et familles de lecture (`radV`, `fam`) : `tools/build_families.py` depuis KanjiVG, à lancer ensuite. Leçons de grammaire : `app/src/main/assets/grammar.json`, généré par `tools/build_grammar.py` (phrases Tatoeba de locuteurs natifs, découpées avec fugashi + unidic-lite ; les règles sont écrites à la main dans le script, les phrases écartées à la relecture vont dans `EXCLUDE`). Ordre des traits : `app/src/main/assets/strokes.tsv`, généré par `tools/build_strokes.py` depuis KanjiVG. Polices japonaises (`res/font/jp_*.ttf`, choix de la police et option « Polices variées ») : `tools/build_fonts.py`, depuis les paquets npm `@fontsource`.
- L'utilisateur parle français : réponses et textes de l'app en français.
- Ne pas expliquer les numéros de version dans les réponses : l'utilisateur connaît les règles.
