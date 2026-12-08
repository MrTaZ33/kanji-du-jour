# Kanji du jour

Application Android qui affiche un kanji par jour : sa lecture principale en hiragana et en romaji, sa signification en français et un mot d'exemple.

- **Widget** pour l'écran d'accueil et l'écran verrouillé (Samsung One UI 7+, si Samsung le propose)
- **Notification permanente** sur l'écran verrouillé (option)
- **Fond d'écran verrouillé** généré chaque jour (option)
- **Niveaux JLPT N5 → N1** : on reste sur le niveau choisi et on recommence au début une fois la liste finie ; on change de niveau dans l'appli
- **Historique** des kanji déjà vus, avec le détail de chacun

## Compiler

```
python3 tools/build_data.py kanji.json jamdict.db app/src/main/assets/kanji.json   # données (déjà générées)
./gradlew assembleRelease
```

Pour signer la version release, il faut `keystore.properties` et `kanjidujour.jks` à la racine. Ils ne sont pas versionnés : garde-les, car ils sont nécessaires pour installer les mises à jour par-dessus l'appli existante.

## Données

- KANJIDIC2 et JMdict © EDRDG, licence CC BY-SA 4.0 (sens en français, lectures, mots courants)
- Niveaux JLPT : https://github.com/davidluzgouveia/kanji-data
