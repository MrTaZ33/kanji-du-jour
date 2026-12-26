# Changelog

Versionnage sémantique `MAJEUR.MINEUR.CORRECTIF` :

- **MAJEUR** : rupture pour l'utilisateur (fonction retirée, navigation refaite, données migrées ou perdues).
- **MINEUR** : nouvelle fonction compatible.
- **CORRECTIF** : correction ou ajustement sans nouvelle fonction.

`versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF`. Les anciens numéros (1.0 à 2.0) ont été recalculés ; l'ancien numéro est indiqué entre parenthèses.

## 2.45.0
- Accueil : sous « Hiragana quiz » et « Kanji quiz », l'état du quiz remplace le nombre de cartes, qu'on confondait avec le réglage « cartes par session » : « À faire », « Reprendre », « Dès 14:30 » (passe à « À faire » tout seul à la fin de la pause), « Fait » ou « Rien à revoir ». Le Kanji quiz verrouillé affiche « 8 / 10 kanji ». Le détail reste sur l'écran du quiz.

## 2.44.0
- Accueil : la carte du kanji du jour ne se fait plus écraser par les lectures (生 en a 19). Elle montre au plus 2 lectures on et 3 kun, la principale en premier, suivies de « … +14 ». Toucher les lectures ouvre la liste complète. Sur un petit écran ou avec une grande police, la carte retire ensuite, dans l'ordre et seulement si besoin : les mots en trop, les romaji des lectures, les lectures au-delà d'une on et d'une kun, puis la ligne traits / clé / famille. La fiche complète, le widget et le fond d'écran ne changent pas.

## 2.43.0
- Quiz : « Session libre » quand il n'y a plus rien à faire (tout est programmé plus tard, sessions du jour finies ou pause en cours). Elle reprend des cartes déjà vues, environ la moitié parmi les plus fragiles, le reste au hasard, dans un type de quiz tiré parmi ceux activés. Les réponses ne changent ni le calendrier, ni les niveaux, ni la série de jours, ni les sessions du jour. Barre en gris, boutons sans délai, et en fin de session le score et les cartes à retravailler.

## 2.42.0
- Quiz de tracé : bouton « Retracer » après la validation. Il efface le dessin et affiche le modèle en fond pour refaire le geste. Le nouveau tracé est coloré mais ne change pas la note, et on peut recommencer autant de fois qu'on veut.

## 2.41.0
- Tracé (quiz et entraînement) : bouton « Pourquoi ? » après la notation. Il explique chaque trait qui n'est pas vert : tracé à l'envers, pas dans l'ordre (avec le bon rang), un peu ou trop loin du modèle, en trop, ou traits manquants. Les traits orange et rouges portent leur numéro sur le dessin.

## 2.40.1
- Fiche d'un kanji (bibliothèque, historique) : au défilement, le texte ne passe plus par-dessus le kanji.
- Bulles d'information (i) : le texte défilé reste dans la bulle.
- Fiche d'un kanji sur écran étroit (Galaxy Flip) : kanji un peu plus petit, les boutons tracé et écoute ne sont plus coupés.

## 2.40.0
- Kanji quiz, réglage « Traduction en mode « Par l'écrit » » (carte Affichage) : désactivé, la carte ne montre que la lecture et la traduction apparaît avec la réponse. Activé par défaut.

## 2.39.4
- Kanji quiz, « Par l'écrit » : une traduction longue (日 « jour, soleil, Japon… ») ne disparaît plus. L'interligne du grand kanji l'écrasait dès qu'elle passait sur deux lignes.
- Le titre « Kanji quiz » s'affiche de nouveau à la place de « Hiragana quiz ».

## 2.39.3
- Entraînement au tracé : « Suivant » pioche dans un paquet mélangé de la série choisie. Chaque caractère passe une fois avant qu'un autre revienne, puis le paquet est remélangé. Un compteur « 12 / 46 » montre l'avancée, et le paquet reprend où il s'était arrêté à la réouverture. Le premier caractère reste le kanji du jour.

## 2.39.2
- Quiz, type Tracé : une fois le tracé validé, le bouton « Effacer » devient « Tracé officiel ». Il montre l'ordre des traits animé du caractère, pour comparer avant de se noter.

## 2.39.1
- Hiragana quiz : quand la carte donne le romaji ou le son (Par l'écrit, À l'oreille, Tracé), une étiquette indique l'écriture attendue en gros sous l'en-tête : « ひらがな hiragana » dans un contour arrondi, « カタカナ katakana » dans un bloc d'encre aux coins droits.

## 2.39.0
- Kanji quiz : une fois la réponse affichée, deux boutons « 音 on » et « 訓 kun » s'ajoutent à côté du bouton son. Ils font entendre toutes les lectures on (celle du mot principal d'abord), puis toutes les lectures kun. Le son joué d'emblée reste la lecture principale.

## 2.38.2
- Quiz : l'appli ne plante plus quand on choisit un type de progression.

## 2.38.1
- Fiche d'un kanji en fenêtre : le sens s'affiche en entier, sur autant de lignes qu'il faut, au-dessus des boutons Traits et Écouter. Il n'est plus coupé.

## 2.38.0
- Réglages : nouveau choix du thème, Téléphone, Clair ou Sombre. L'onglet « Kanji du jour » s'appelle maintenant « Général ».
- Réglages : les tuiles de police ont toutes la même taille ; « Choisir mon image » et « Près de l'horloge » ne sont plus coupés.
- Accueil : Hiragana quiz et Kanji quiz côte à côte, avec les cartes du jour sur une seconde ligne ; le compte des kanji vus perd sa mention « kanji vus ». La fiche du kanji gagne de la place.
- Quiz : le type de progression choisi est gardé, par quiz, même après un redémarrage, et changer de type ne fait plus remonter l'écran ni la rangée de tuiles.
- Quiz à choix : la coche ou la croix se place dans le coin du bouton, la réponse ne bouge plus.
- Fiche d'un kanji en fenêtre : si tout ne tient pas, le bas défile sous le kanji.
- Tracé : un petit espace sépare Hiragana, Katakana et Kanji vus.
- Accueil : le sceau du niveau JLPT n'est plus coupé en haut du carré.
- Accueil : les boutons « Ordre des traits » et « Écouter » restent visibles sous un sens long. La lecture et le romaji sont un peu plus petits, et le sens se réduit si la place manque.

## 2.37.2
- Refonte visuelle, style papier et encre : boutons aux coins de 12 dp, cartes de 20 dp, titres en Noto Serif JP, barres de progression en vert. Les grands caractères s'inscrivent dans un carré 田字格 (croix en pointillés) : accueil, carte de quiz, tracé, leçons.
- Accueil : la fiche du kanji est posée sur le papier, sans carte. Le niveau JLPT devient un sceau rond au contour vermillon, sur le coin du carré. Les boutons « Ordre des traits » et « Écouter » passent sous le sens. « Mots », « Lectures » et « Kanji » ont chacun leur étiquette et un trait dessous. La progression affiche le niveau à gauche et le compte de kanji à droite. Les boutons de quiz commencent par あ et 字 ; le quiz kanji a un contour encre.
- Quiz : en-tête compact, avec la série dans un cercle (flamme et nombre de jours). Les types de session tiennent sur une rangée qu'on fait défiler, avec le nom et le pourcentage sur une ligne ; un type désactivé a une bordure en pointillés et un signe pause. Le tableau des kana s'affiche sans faire défiler l'écran, en cases carrées ; les cases pas encore vues sont beiges. Le sceau 合格 pas encore obtenu est un simple contour pâle. La légende devient 4 pastilles de couleur, et l'aide passe dans un bouton ⓘ. Un engrenage ouvre les réglages du quiz.
- Carte de quiz : barre de session verte. Après un choix, la bonne réponse se teinte de vert clair avec une coche, la mauvaise de rouge clair avec une croix. Boutons Raté / Hésité / Bon un peu moins hauts.
- Tracé : sélecteur Hiragana / Katakana / Kanji à l'encre, « Modèle » devient un bouton à cocher, le verdict s'affiche dans un bandeau coloré (vert, orange ou rouge clair).
- Leçons : les étapes forment une liste séparée par des traits. Le cachet 合格 marque les étapes : en contour une fois lue, en vermillon une fois faite, en vert une fois maîtrisée. Une étape fermée n'est plus grisée : le cadenas et la ligne « S'ouvre… » suffisent. La prochaine étape conseillée s'affiche en haut, en bouton vermillon.
- Réglages : des sections séparées par un trait remplacent les cartes. Les choix (niveaux, position, taille) sont des boutons séparés ; celui qui est choisi se remplit à l'encre. Les polices s'affichent en tuiles, deux par ligne, avec un aperçu et leur nom.

## 2.37.1
- Refonte visuelle, style papier et encre : boutons aux coins de 12 dp, cartes de 20 dp, titres en Noto Serif JP, barres de progression en vert.
- Accueil : le kanji s'inscrit dans un carré 田字格 (croix en pointillés). Les boutons « Ordre des traits » et « Écouter » passent sous le sens. Les lignes « Mots », « Lectures » et « Kanji » ont chacune leur étiquette.
- Quiz : l'en-tête est plus compact (flamme à gauche, compteurs à droite) et les tuiles « Progression par type de session » tiennent sur une rangée qu'on fait défiler. Le tableau des kana s'affiche sans faire défiler l'écran. L'aide et la légende des couleurs passent dans un bouton ⓘ ; la légende reste aussi sous le tableau.
- Quiz : la carte montre le caractère dans un carré 田字格, et les cases du tableau ont des coins arrondis.
- Tracé et leçons : le caractère est lui aussi dans un carré 田字格.

## 2.37.0
- Accueil : le titre « Mainichi » devient le logo 毎日 en sceau rouge, comme l'icône de l'appli, avec le numéro de version en petit à côté.
- Notifications de quiz : après un toucher sur la notification, le bouton retour mène à l'accueil, et plus à un quiz resté ouvert.

## 2.36.6
- La tuile « Ensemble » s'appelle maintenant « Total, tous types », plus clair sur le cumul des types de session.

## 2.36.5
- Progression « Ensemble » : cumule maintenant tous les types de session activés. Chaque caractère compte une fois par type (3 types activés, 71 hiragana : sur 213) ; sa case prend son niveau moyen. Avant, « Ensemble » gardait le meilleur type de chaque caractère. Les déblocages des leçons ne changent pas.

## 2.36.4
- Notifications : la petite icône affiche 毎日, comme l'icône de l'appli, au lieu de 日 seul.

## 2.36.3
- Tuiles « Progression par type de session » : un type désactivé est marqué d'un petit signe pause à côté de son nom, à la place de la ligne « désactivé ». Toutes les tuiles gardent la même taille.

## 2.36.2
- Kanji quiz et Hiragana quiz : les tuiles « Progression par type de session » s'affichent toujours, avec tous les types du quiz (Clé en plus pour les kanji). Un type désactivé dans les réglages reste visible, pâli, avec sa progression gardée.

## 2.36.1
- Liste des caractères : la rangée de filtres devient « Progression par type de session », une tuile par type (nom, pourcentage, barre par niveau), deux par ligne. La tuile choisie, cerclée de vermillon, règle les pourcentages des catégories, les barres, les tampons et les couleurs des cases.

## 2.36.0
- Quiz : chaque type de session (Classique, Par l'écrit, Tracé, À l'oreille, Clé) a sa propre progression. Un caractère réussi en Classique reste à apprendre en Tracé ; chaque session révise les cartes dues dans son type. La progression d'avant compte pour Classique.
- Liste des caractères : une rangée de filtres au-dessus des grilles (« Ensemble 52 % », « Classique 60 % », « Tracé 12 % »…) colore grilles, barres et tampons selon le type choisi. « Ensemble » retient le type où chaque caractère est le mieux su.
- Fiche d'un caractère depuis la grille : son niveau et sa prochaine révision pour chaque type.

## 2.35.1
- Réglages des quiz : les valeurs de « Cartes par session » s'affichaient en « … » ; les boutons prennent moins de marge pour que les nombres tiennent.

## 2.35.0
- Réglages des quiz, « Cartes par session » : 15, 25 et 30 s'ajoutent à 5, 10 et 20.

## 2.34.0
- Réglages des quiz, « Sessions par jour » : trois choix de plus entre 5 et ∞ (7, 10 et 15).

## 2.33.0
- Réglages des quiz, carte du rythme : nouvel interrupteur « Me prévenir à la fin de la pause ». Une notification signale qu'une nouvelle session est possible. Un réglage par quiz (Hiragana, Kanji), actif seulement si une pause est choisie.

## 2.32.6
- Fiche kanji, bouton son : « 音 on » prononce maintenant toutes les lectures on, plus seulement la première. « 訓 kun » les prononçait déjà toutes ; une lecture en double n'est plus dite deux fois.

## 2.32.5
- Historique réparé : avant la 2.13, changer les niveaux JLPT remplaçait le kanji du jour, et le premier kanji montré ce jour-là (souvent 一) disparaissait de l'historique alors qu'il comptait dans la progression du niveau. Au premier lancement, l'appli remet les kanji manquants dans l'historique, donc dans les kanji vus et le Kanji quiz.

## 2.32.4
- Tampon 合格 des quiz : un appui affiche sa signification (« réussi, admis ») et quand il devient rouge.

## 2.32.3
- Tampon N5 de la fiche kanji : le fond rouge plein revient (depuis la 2.30, le texte blanc était sur un simple contour).
- Tampons unifiés : 合格 dans les quiz et tampons des leçons utilisent le même rouge que le tampon N5. 合格 s'affiche maintenant toujours, pâle, puis en rouge quand tout le groupe est connu.

## 2.32.2
- Grilles des quiz : le caractère garde la même couleur d'encre dans toutes les cases, et les couleurs de fond sont ajustées pour bien le lire. En thème sombre, les fonds jaune et vert deviennent foncés, au lieu de mettre un texte clair sur un fond clair.

## 2.32.1
- Quiz kana : les grilles sont rangées comme un tableau des kana, une colonne par voyelle (a i u e o ; a u o pour les digrammes) et une ligne par consonne. Les cases vides de や et わ sont conservées.

## 2.32.0
- Leçons : bouton « Leçon suivante » à côté de « S'exercer » en bas de la leçon, et à la fin des exercices. Il n'apparaît que si l'étape suivante du parcours est ouverte. Aussi dans la leçon des voyelles longues et à la fin du jeu « Court ou long ? ».

## 2.31.0
- Quiz : « Sessions par jour » propose ∞, sans limite. Le compteur de sessions restantes disparaît alors.
- Quiz : pause de 10 minutes entre deux sessions, avant 30 minutes. Les durées s'écrivent « 10 M », « 30 M ».

## 2.30.0
- Leçons en parcours : les étapes s'ouvrent au fil de ta progression. Voyelles longues et première leçon de grammaire après 30 hiragana de base vus, clés à 15 kanji vus, familles à 40. Une leçon de grammaire s'ouvre quand 6 exercices de la précédente ont été réussis deux fois en révision. Une étape fermée indique ce qui manque. Une étape déjà ouverte ne se referme jamais.
- Tampon sur chaque étape : contour rouge quand la leçon est lue, rouge plein quand les exercices sont faits, vert quand elle est maîtrisée.
- Accueil : une ligne « prochaine étape » propose la chose la plus utile (révisions de grammaire, nouvelle leçon, ou la famille de lecture du kanji du jour quand tu en as déjà vu deux membres).
- Les clés : bouton pour s'entraîner directement avec « Retrouver la clé ».
- Quiz kana et Kanji quiz : chaque script, chaque catégorie (monographes, diacritiques, digrammes…) et chaque niveau JLPT affiche son pourcentage de caractères connus, une barre par niveau d'apprentissage et un tampon 合格 quand tout est connu.

## 2.29.0
- Nouvel écran « Leçons », à côté du bouton « Tracé » sur l'accueil.
- Voyelles longues : la règle avec des exemples à écouter, puis le jeu « Court ou long ? » sur 13 paires de vrais mots (おばさん / おばあさん…). Dans les lectures des fiches kanji, le kana qui allonge la voyelle est souligné.
- Les clés : les 40 clés les plus fréquentes, avec leurs formes (水, 氵) et leurs kanji.
- Familles de lecture : 139 groupes de kanji qui partagent une partie et sa lecture (青 → せい : 晴 清 精 静…), tirés de KanjiVG.
- Sur la fiche kanji, la clé et la famille se touchent pour voir les autres kanji du groupe.
- Kanji quiz : nouveau type de session « Retrouver la clé », à activer dans les paramètres.
- Grammaire N5 : six leçons (は et です, か, の, を et -ます, に, négatif et passé). Chaque leçon donne la règle, des exemples à écouter et 8 exercices : remettre une phrase dans l'ordre, retrouver la particule, choisir la forme du verbe. Les exercices reviennent ensuite dans « Réviser la grammaire », en révision espacée. Les phrases viennent de Tatoeba et ont été écrites par des locuteurs natifs.

## 2.28.0
- Quiz « Retrouver à l'oreille » : nouveau bouton « Ralenti » à côté du haut-parleur, qui rejoue le son plus lentement pour distinguer les sons proches (ne / me, shi / chi…).

## 2.27.0
- Paramètres allégés : les textes d'explication sous les réglages sont remplacés par un bouton (i) à côté du titre de chaque bloc (romaji, police, niveaux, fond d'écran, notification, widgets, cartes, rythme, rappel, flamme, types de session, affichage). L'explication s'ouvre dans une bulle, réécrite en courts paragraphes avec le nom de chaque réglage en gras.

## 2.26.1
- Types de session renommés pour être plus clairs : « À l'envers » devient « Retrouver par l'écrit », « Écoute » devient « Retrouver à l'oreille ».
- Paramètres des quiz : le long texte sous les types de session est remplacé par un bouton (i) qui ouvre une explication, un paragraphe par type.

## 2.26.0
- Nouveau type de session « Écoute » pour le Hiragana quiz et le Kanji quiz : on entend seulement le son et on retrouve le caractère parmi 4. À activer dans « Types de session ». Sans voix japonaise sur le téléphone, la carte passe en version « À l'envers ».
- Quiz à l'envers et Écoute (kanji) : deux kanji qui se lisent pareil ne sont plus proposés ensemble.

## 2.25.0
- Entraînement au tracé : pour un kanji, un bouton (i) à côté de sa lecture ouvre sa fiche complète, la même que sur l'accueil (lectures, exemples, son, ordre des traits).

## 2.24.1
- Carte kanji : la partie de la lecture que lit le kanji est en gras (vermillon en haut de la carte), les kana écrits après lui (okurigana) en clair. Par exemple 見る · 訓 みる : み en gras, る en clair. Même repère dans les lignes 音 / 訓. L'étiquette 音 / 訓 est plus petite, en vermillon.

## 2.24.0
- Carte kanji : une étiquette 音 (on, sino-japonaise) ou 訓 (kun, japonaise) devant la lecture principale.
- Lecture principale : un kanji qui est aussi un mot courant tout seul affiche sa lecture kun, celle qu'on dit quand il est seul (人 ひと, 日 ひ, 山 やま, 水 みず…), pour 224 kanji. La lecture on reste dans le mot d'exemple et la ligne 音.

## 2.23.3
- Session Tracé : c'est l'utilisateur qui note (Raté / Hésité / Bon) en comparant son dessin au modèle affiché par-dessus. L'appli donne son avis et met en avant le bouton conseillé. « J'ai fini » permet de valider avec un trait en moins.
- Vérification du tracé (quiz et entraînement) beaucoup plus tolérante : seuils presque doublés ; un trait inversé, hors ordre ou oublié donne orange au lieu de rouge.

## 2.23.2
- Écran du quiz : textes plus courts. « Sessions restantes : 3/5 » sous les cartes ; pendant la pause, une seule ligne « Prochaine session à 15:30 · 3/5 restantes ».

## 2.23.1
- Écran du quiz : affiche le nombre de sessions restantes aujourd'hui (« 3 sessions restantes sur 5 aujourd'hui »).

## 2.23.0
- Nouveau type de session « Tracé » pour le Hiragana quiz et le Kanji quiz : on entend le son, on voit le romaji (kana) ou la lecture et le sens (kanji), et on dessine le caractère de mémoire. Le tracé note la carte : vert = Bon, orange = Hésité, rouge = Raté.
- Paramètres des quiz : carte « Types de session » avec Classique, À l'envers et Tracé, à activer au choix (au moins un). Chaque session prend un des types activés au hasard. Remplace l'interrupteur « Mélanger des séries à l'envers », dont le réglage est repris.

## 2.22.2
- Tracé : l'écran s'ouvre sur le kanji du jour (onglet Kanji vus). « Suivant » tire ensuite au hasard dans l'onglet choisi.

## 2.22.1
- Tracé : les digrammes (きゃ, ぎょ…) sont aussi proposés, dans une zone plus large que haute. Les monographes diacritiques (が, ぱ…) l'étaient déjà.

## 2.22.0
- Quiz : une session commencée se reprend là où on l'a laissée, même après avoir quitté l'appli (mêmes cartes, même type, classique ou à l'envers). Sur l'écran du quiz, le bouton devient « Reprendre la session ». Une session non finie est abandonnée au changement de jour.
- Quiz à l'envers : le bouton « Suivant » reste affiché, grisé tant qu'aucun caractère n'est choisi.

## 2.21.2
- Quiz : les boutons Raté / Hésité / Bon ne coupent plus « maintenant » et « session suivante » en plein mot ; le délai est écrit un peu plus petit.

## 2.21.1
- Quiz : « Hésité » fait revenir la carte à la session suivante (le lendemain si les sessions du jour sont finies) au lieu de plusieurs jours plus tard. Un premier « Bon » la fait revenir le lendemain, puis l'écart grandit comme avant.

## 2.21.0
- Hiragana quiz : les catégories (monographes, diacritiques, digrammes…) se règlent séparément pour les hiragana et les katakana. Les réglages d'avant sont repris pour les deux.

## 2.20.2
- Quiz : le réglage « Cartes par session » (ex « Nouvelles cartes par session ») limite toute la session, révisions comprises. Les cartes à revoir passent en premier, les plus en retard d'abord, puis les nouvelles cartes complètent. Celles qui ne tiennent pas attendent la session suivante ou le lendemain.

## 2.20.1
- Quiz à l'envers : plus de second bouton. Un réglage « Mélanger des séries à l'envers » (Hiragana quiz et Kanji quiz, chacun le sien) tire chaque série au hasard entre classique et à l'envers ; on le découvre à la première carte.

## 2.20.0
- Quiz à l'envers, pour le Hiragana quiz et le Kanji quiz : on voit le romaji (kana) ou le sens et la lecture (kanji), et on retrouve le caractère parmi 4. Un second bouton « Commencer à l'envers » le lance ; chaque série compte comme une série normale, on peut donc mélanger les deux.
- Nouvel écran « S'entraîner au tracé » depuis l'accueil : on trace au doigt un hiragana, un katakana ou un kanji déjà vu, avec ou sans modèle. Chaque trait est comparé au modèle (forme, place, sens, ordre) : vert si c'est bien tracé, orange si c'est presque, croix rouge sinon. Hors des séries de quiz.

## 2.19.0
- Réglage « Afficher le romaji » (onglet Kanji du jour) : désactivé, les lectures ne sont plus écrites qu'en kana partout (cartes, historique, quiz, widgets, notification, fond d'écran), pour s'entraîner à lire. Le Hiragana quiz garde sa réponse en romaji.

## 2.18.1
- Bouton son, lecture on : une seule lecture, celle affichée à côté du kanji (ou la première lecture on quand le mot affiché se lit en kun, comme 見る).

## 2.18.0
- Carte kanji : le bouton son propose la lecture on (sino-japonaise) ou kun (japonaise). Toutes les lectures du groupe choisi sont dites à la suite. Si le kanji n'a qu'un des deux groupes, il est dit directement.

## 2.17.6
- Nouvelle icône : « 毎日 » (mainichi, « tous les jours ») en blanc sur vermillon, à la place de 日 seul.

## 2.17.5
- Grille du Hiragana quiz : l'ordre des traits marche aussi pour les digrammes (きゃ, しょ…), les deux kana dessinés l'un après l'autre.

## 2.17.4
- Grille du Hiragana quiz : la fiche d'un kana a aussi le bouton d'ordre des traits, comme la carte du kanji (hiragana et katakana seuls, pas les digrammes).

## 2.17.3
- Grille du Hiragana quiz : la fiche d'un kana affiché en grand a un bouton pour écouter sa prononciation, comme la carte du kanji.

## 2.17.2
- Carte du kanji : le niveau JLPT passe dans un tampon rouge sur le coin haut du kanji, comme sur le fond d'écran. La ligne sous les lectures ne garde que les traits et la clé.
- Carte du kanji : l'année d'apprentissage au Japon et le rang de fréquence sont retirés.

## 2.17.1
- Carte du kanji : les lectures on et kun sont suivies de leur romaji, par exemple « にち、じつ (nichi, jitsu) ».

## 2.17.0
- Réglages : choix de la police japonaise de toute l'appli (carte du jour, historique, quiz, fond d'écran verrouillé) parmi Noto Serif JP, Zen Maru Gothic, Klee One, Yomogi et Yuji Syuku.
- Ces polices contiennent maintenant aussi les lettres latines et tous les caractères des fiches, pour que les mots d'exemple et les lectures s'affichent entièrement dans la police choisie.

## 2.16.0
- Quiz : option « Polices variées » (carte Affichage, pour chaque quiz). Chaque carte s'affiche dans une police tirée au hasard parmi Zen Maru Gothic, Klee One, Yomogi et Yuji Syuku.

## 2.15.0
- Réglages : un seul écran, ouvert depuis l'accueil, avec un onglet par fonction : Kanji du jour, Hiragana quiz, Kanji quiz. Les réglages du kanji du jour sont rangés en cartes, comme ceux des quiz.
- Quiz : l'engrenage de l'écran du quiz est retiré, les réglages sont dans l'écran Réglages.

## 2.14.0
- Carte du kanji : la même sur l'accueil et en fenêtre (historique, grille du Kanji quiz), avec l'ordre des traits et l'écoute.
- Réglages du quiz : interrupteur « Alerte du soir » pour la notification de flamme, dans une carte Flamme.
- Réglages du quiz : pause entre deux sessions (aucune, 30 min, 1 h, 2 h ou 4 h). Pendant la pause, l'écran du quiz affiche l'heure de la prochaine session.

## 2.13.1
- Carte du kanji : bouton d'information à côté du niveau, de la clé et de la fréquence.
- Carte du kanji : avec des mots d'exemple longs, le texte passe à la ligne au lieu de pousser le bouton d'information hors de la carte.
- Kana affiché en grand : centré.
- Grilles des quiz : kana et kanji mieux centrés dans leurs cases.

## 2.13.0
- Kanji quiz : grille de progression des kanji vus, rangés par niveau JLPT, visible même avant l'ouverture du quiz.
- Grilles des quiz : toucher une case affiche le kana ou le kanji en grand, avec ses détails, son niveau d'apprentissage et sa prochaine révision.
- Notification « Ta flamme s'éteint à minuit » vers 21 h 30 si une série est en cours et qu'aucune session n'a été faite dans la journée.
- Correction : changer les niveaux JLPT ne remplace plus le kanji du jour. Les nouveaux niveaux comptent dès le lendemain.

## 2.12.2
- Carte du kanji : bouton d'information à côté des lectures, qui explique on et kun.

## 2.12.1
- Réglages du quiz : le choix sélectionné (cartes par session, sessions par jour) est rempli en vermillon, bien visible.
- Kanji quiz : s'ouvre après 15 kanji vus, au lieu de tout le niveau N5.

## 2.12.0
- Correction : avec plusieurs sessions par jour, une session faite avant la mise à jour bloquait les nouvelles cartes de la session suivante.
- Quiz : carte du jour et flamme plus petites. Les réglages passent dans un écran « Réglages du quiz » (engrenage), rangés par thème : Cartes, Rythme, Rappel, Fonctionnement.
- Accueil : petite flamme avec la série sur les boutons des quiz.

## 2.11.1
- Série du quiz : une flamme avec le nombre de jours d'affilée, rouge une fois le quiz du jour fait, grise avant. Les pastilles des jours disparaissent.
- Mots d'exemple : un bouton information ouvre une petite fenêtre avec leurs traductions, à la place du toucher sur chaque mot.

## 2.11.0
- Quiz : réglage du nombre de sessions par jour au maximum (1, 2, 3 ou 5). Chaque session apporte ses nouvelles cartes.
- Quiz : série de jours d'affilée avec une session finie, record, pastilles des 7 derniers jours, rappel de la série dans la notification et en fin de session.
- Carte du kanji : toucher un mot d'exemple souligné affiche sa traduction à la place du romaji. Traductions françaises de JMdict, en anglais pour 6 % des mots.

## 2.10.0
- Carte du kanji : bouton pinceau en haut à gauche. Il ouvre une animation qui dessine le kanji trait par trait, avec le numéro de chaque trait. Données KanjiVG.

## 2.9.1
- Bouton haut-parleur plus grand, posé en haut à droite de la carte par-dessus le contenu, sans décaler les autres éléments.

## 2.9.0
- Kanji quiz : il s'ouvre une fois vus autant de kanji que tout le niveau N5, soit 79. L'accueil affiche le compte, par exemple « 12 / 79 kanji vus ».
- Carte du kanji : bouton haut-parleur pour écouter la lecture principale.

## 2.8.0
- Kanji quiz : flashcards avec répétition espacée sur les kanji déjà vus en kanji du jour. La progression est séparée de celle du quiz kana.
- Accueil : bouton Kanji quiz. L'historique passe dans la barre du haut, à côté des réglages.

## 2.7.2
- Ajustement de la carte du kanji : le kanji en grand à gauche, la lecture, le romaji et le sens à droite, les autres infos en dessous.

## 2.7.1
- Correction : le grand kanji de l'accueil était coupé depuis l'ajout des nouvelles infos. La carte est plus compacte, et sur un petit écran les lignes secondaires se masquent pour laisser la place au kanji.

## 2.7.0
- Réglages : curseur d'opacité du fond des widgets, de 0 à 100 %.

## 2.6.0
- Widget bandeau 5×1 : kanji, lecture, romaji et sens sur une ligne.
- Carte du kanji : clé du kanji avec son sens, année où il est appris au Japon, rang de fréquence dans la presse et deux mots courants en plus.

## 2.5.0
- Widgets d'écran d'accueil en quatre tailles : mini 1×1, compact 2×1, carré 2×2 et grand 3×2.

## 2.4.0
- Quiz kana : rappel quotidien par notification, à l'heure de ton choix. Il ne s'affiche pas si les cartes du jour sont déjà faites.

## 2.3.0
- L'appli s'appelle maintenant Mainichi (毎日, « tous les jours »). Elle se met à jour par-dessus l'ancienne.
- Kanji du jour : tu peux choisir plusieurs niveaux JLPT. Chaque jour, l'appli passe au niveau suivant de ta sélection. La progression de chaque niveau est conservée.
- Quiz kana : chaque catégorie s'active ou se désactive, comme hiragana et katakana.

## 2.2.0
- Quiz kana : option « Nouvelles cartes au hasard ». Les nouvelles cartes sont tirées dans tous les groupes et la session est mélangée.

## 2.1.0
- La carte de l'accueil ne défile plus. Le kanji s'adapte à l'écran pour que toutes les infos tiennent.
- Textes de l'appli relus avec le skill unslop : phrases plus courtes, sans flèches ni points d'exclamation.

## 2.0.0 (ancien 2.0)
- Refonte complète de l'interface (papier / encre, Material 3, edge-to-edge).
- Nouvelle navigation : réglages et historique sur des écrans dédiés.
- Retrait du widget écran verrouillé Samsung (non supporté par One UI).

## 1.3.1 (ancien 1.6)
- Correction : boutons masqués par les barres système.
- Noms des catégories de kana.

## 1.3.0 (ancien 1.5)
- Quiz kana : flashcards hiragana / katakana avec répétition espacée.

## 1.2.1 (ancien 1.4)
- Kanji placé près de l'horloge pour ne pas gêner le capteur d'empreinte.

## 1.2.0 (ancien 1.3)
- Fond d'écran verrouillé : kanji dessiné par-dessus ta propre image.

## 1.1.1 (ancien 1.2)
- Tentative de compatibilité FaceWidget Samsung pour le widget verrouillé.

## 1.1.0 (ancien 1.1)
- Widget écran verrouillé / AOD Samsung.

## 1.0.0 (ancien 1.0)
- Première version : kanji du jour, widget, notification, niveaux JLPT.
