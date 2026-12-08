# Kanji du jour

Application Android qui affiche un kanji par jour : sa lecture principale en hiragana et en romaji, sa signification en français et un mot d'exemple.

- Widget pour l'écran d'accueil.
- Notification permanente sur l'écran verrouillé, en option.
- Fond d'écran verrouillé : chaque jour, le kanji est dessiné sur ton image. En option.
- Niveaux JLPT N5 à N1. L'appli reste sur le niveau choisi et recommence au premier kanji après le dernier. Tu changes de niveau dans les réglages.
- Quiz kana : flashcards hiragana et katakana avec répétition espacée.
- Historique des kanji déjà vus, avec le détail de chacun.

## Compiler

```
python3 tools/build_data.py kanji.json jamdict.db app/src/main/assets/kanji.json   # données (déjà générées)
./gradlew assembleRelease
```

Pour signer la version release, il faut `keystore.properties` et `kanjidujour.jks` à la racine. Ils ne sont pas versionnés. Garde-les : sans eux, une mise à jour ne s'installe pas par-dessus l'appli existante.

## Données

- KANJIDIC2 et JMdict © EDRDG, licence CC BY-SA 4.0. Ils fournissent les sens en français, les lectures et les mots courants.
- Niveaux JLPT : https://github.com/davidluzgouveia/kanji-data
