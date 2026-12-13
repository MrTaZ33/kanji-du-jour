# Mainichi

« Mainichi » (毎日) veut dire « tous les jours » en japonais.

Application Android qui affiche un kanji par jour : sa lecture principale en hiragana et en romaji, sa signification en français et un mot d'exemple.

- Widgets pour l'écran d'accueil, en cinq tailles : 1×1, 2×1, 2×2, 3×2 et 5×1.
- Notification permanente sur l'écran verrouillé, en option.
- Fond d'écran verrouillé : chaque jour, le kanji est dessiné sur ton image. En option.
- Niveaux JLPT N5 à N1, un ou plusieurs à la fois. Chaque jour, l'appli passe au niveau suivant de ta sélection. Un niveau recommence au premier kanji après le dernier.
- Quiz kana : flashcards hiragana et katakana avec répétition espacée. Tu choisis les catégories : monographes, diacritiques, digrammes et digrammes diacritiques.
- Kanji quiz : flashcards avec répétition espacée sur les kanji déjà vus en kanji du jour.
- Ordre des traits : le kanji du jour se dessine trait par trait.
- Historique des kanji déjà vus, avec le détail de chacun.
- Progression : pourcentage de caractères connus par script, catégorie et niveau JLPT, avec un tampon 合格 quand tout est connu.
- Leçons en parcours, qui s'ouvrent au fil de la progression : voyelles longues (avec le jeu « Court ou long ? »), clés des kanji, familles de lecture, et six leçons de grammaire N5 avec exercices en révision espacée.

## Compiler

```
python3 tools/build_data.py kanji.json jamdict.db app/src/main/assets/kanji.json   # données (déjà générées)
./gradlew assembleRelease
```

Pour signer la version release, il faut `keystore.properties` et `kanjidujour.jks` à la racine. Ils ne sont pas versionnés. Garde-les : sans eux, une mise à jour ne s'installe pas par-dessus l'appli existante.

## Données

- KANJIDIC2 et JMdict © EDRDG, licence CC BY-SA 4.0. Ils fournissent les sens en français, les lectures, les mots courants et leurs traductions.
- Niveaux JLPT : https://github.com/davidluzgouveia/kanji-data
- Ordre des traits, formes des clés et familles de lecture : KanjiVG © Ulrich Apel, licence CC BY-SA 3.0, https://kanjivg.tagaini.net
- Phrases des leçons de grammaire : Tatoeba, licence CC BY 2.0 FR, https://tatoeba.org. Seules les phrases écrites par des locuteurs natifs japonais sont retenues.
