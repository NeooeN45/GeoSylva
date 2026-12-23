# Maquettes du démarrage — GeoSylva

## Choix du métier

La proposition **02 est retenue pour le thème clair** le 19 novembre 2026.
L’intégration Android du 17 décembre 2026 reprend son ordre, ses libellés et
ses pictogrammes redessinés en vectoriel. Le thème sombre décline les mêmes
dessins en tons de vert. Le texte agrandi peut faire passer la grille à une colonne.

| Proposition | État | Original |
| --- | --- | --- |
| 02 · Dix profils et touches de couleur | Retenue | [PNG d’origine](choix-du-metier-v02.png) |
| 01 · Douze profils | Remplacée | [PNG d’origine](choix-du-metier-v01.png) |

La grille aligne les dix cartes sur cinq rangées. « Technicien public » reprend
les entrées ONF et DDT. « Technicien privé » reprend l’entrée CNPF. Le profil
générique « Technicien forestier » au compas disparaît de la proposition. Les
pictogrammes et les libellés distinguent les deux profils. Les touches de
couleur sont réservées au thème clair. La carte Conducteur sélectionnée illustre
un état après un choix.

Une simple confirmation conserve l’ancien code ONF, DDT ou CNPF. Un nouveau
choix de secteur enregistre `technicien_public` ou `technicien_prive`. Le profil
générique et l’ancien choix commun ONF/CNPF gardent le parcours de gestion
sans secteur présélectionné. La personne peut préciser son choix dans les
paramètres. Aucune carte ne confère de droit d’accès à un organisme.

Les contrôles de navigation sont dans `ProfessionJourneyResolverTest` et
`ParcelMapCreationViewModelTest`. Les contrôles de l’écran, dont le champ
« Autre » et la reprise après erreur, sont dans `ProfessionSelectionUiTest`.

La [décision et les empreintes](../MANIFESTE_IMAGES.json) rattachent chaque
variante à son original ImageGen. Les captures de la version qui sera distribuée
serviront à préparer les visuels Google Play. [Guide des visuels Play Console](https://support.google.com/googleplay/android-developer/answer/9866151)

<details>
<summary>Brief envoyé à ImageGen pour la proposition 02</summary>

Use case: ui-mockup. Faire une nouvelle maquette image haute fidélité pour l’écran Android GeoSylva « Quel est votre métier ? », uniquement en thème clair. L’image de référence est la proposition précédente. Reprendre son cadrage de capture verticale frontale, le fond blanc, le caractère sobre de l’interface et la lisibilité du bouton, avec la nouvelle grille ci-dessous.
Afficher exactement DIX cartes en 2 colonnes et 5 rangées. Utiliser une grille géométrique rigoureuse : même hauteur et largeur pour CHAQUE carte, bords supérieurs et inférieurs alignés d’une rangée à l’autre, mêmes rayons, mêmes gouttières et même ligne de base des noms. Réserver partout deux lignes aux noms. Les cinq rangées et le bouton « Continuer » tiennent intégralement dans le cadre portrait, comme sur une vraie capture Android. Pas de bord de téléphone, ni légendes extérieures, ni filigrane.
Textes exacts en haut : « Quel est votre métier ? » puis « Choisissez le profil qui correspond à votre activité sur le terrain. ».
Grille avec les textes exacts suivants, par rangée, gauche puis droite :
• « Technicien public » | « Technicien privé »
• « Expert forestier indépendant » | « Exploitant forestier »
• « Conducteur de travaux forestiers » | « Commerce et valorisation des bois »
• « Propriétaire forestier » | « Étudiant en foresterie »
• « Chercheur / Enseignant » | « Autre »
Ne mettre aucun nom ONF, CNPF, DDT, ADD ni carte générique « Technicien forestier ». Pas d’abréviation de métier. Laisser les noms en vert très sombre uniforme, nets, largement lisibles. Illustrer le profil public par une petite forêt avec un écu, le profil privé par une feuille de chêne et un plan de parcelle bien reconnaissable. Les autres pictogrammes doivent être élégants et nets, d’une même patte semi-linéaire à extrémités arrondies et silhouette équilibrée : loupe et cerne de bois, engin forestier à pince, casque et liste de contrôle, grumes et étiquette, maison et limite de parcelle, toque d’étudiant, microscope, trois points. La couleur aide à repérer les cartes, leur silhouette suffit à les distinguer.
Direction artistique : blanc légèrement chaud, boutons sapin, cartes blanches à bordure gris sauge fine. Donner un peu de vie avec de petites touches de couleur précises autour de chaque pictogramme (petit aplat organique et une ou deux marques fines, pas un grand disque uniforme), par exemple bleu de lin pour public, sauge claire pour privé, ocre doux, terracotta claire, teal, aubergine grisée, pêche, bleu ciel. Couleurs différentes et bien dosées, jamais en fond intégral de carte, aucune saturation criarde. Un seul état sélectionné illustré, « Conducteur de travaux forestiers », avec coche discrète et bordure sapin. Bouton large stable « Continuer » sous la grille. L’image doit sentir un produit Android abouti, pas une planche graphique. Aucune version sombre, aucun autre texte.

</details>

## Bienvenue

Le 19 novembre 2026, le Fondateur a choisi de conserver l’écran Bienvenue de
la version **3.0.0**. La [capture de référence](../../assets/captures/3.0/bienvenue.png)
provient de l’APK du commit `3c57225a`, affichée sur l’émulateur Android 16.
L’amélioration du fond vidéo est reportée à un lot ultérieur.

| Proposition | État | Original |
| --- | --- | --- |
| Formulaire sombre avec action hors ligne renforcée | Écartée | [PNG](bienvenue-v01.png) |
| Panneau clair sur un nouveau plan de forêt | Écartée | [PNG](bienvenue-v02.png) |
| Forêt au premier plan et formulaire à la demande | Écartée | [PNG](bienvenue-v03.png) |

Le [manifeste](../MANIFESTE_IMAGES.json) conserve les trois empreintes et la
décision associée. La référence de l’écran retenu reste la capture de la 3.0.0.

## Accueil Technicien

Le 23 novembre 2026, le Fondateur a retenu l’[accueil Technicien de la 3.0.0](../../assets/captures/3.0/accueil-technicien.png)
comme référence. La [proposition 01](accueil-technicien-v01.png) montrant la
création d’une forêt et l’accès aux forêts récentes est écartée. Le
[manifeste](../MANIFESTE_IMAGES.json) conserve son empreinte et la décision.

## Explorer Technicien

Le 9 décembre 2026, le Fondateur a validé la [proposition 02](explorer-compromis-v02.png).
Elle prévoit quatre cartes et des raccourcis vers les relevés d’arbres, la
synthèse de martelage et la calculatrice. L’icône Parcelles représente un
terrain vu de dessus, avec ses quatre bornes.

Le comparatif présente à gauche la [capture 3.0.0](../../assets/captures/3.0/explorer-technicien.png)
sur émulateur et à droite la maquette à intégrer. La [proposition 01](explorer-compromis-v01.png)
reste disponible pour retracer la correction du pictogramme.
