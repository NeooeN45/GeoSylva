# GeoSylva Technicien · Synthèses Inventaire et Martelage

## V2 · 30 décembre 2026

Les [planches de la V2](../maquettes/technicien/README.md#synthèses-inventaire-et-martelage-v2) remplacent le sélecteur Volume et Tiges de la première version. Les autres étapes de la V1 restent accessibles.

Les trois totaux sont des commandes à sélection unique. Le bilan s’ouvre sur **Surface terrière**. La sélection est locale au relevé. L’ordre et les couleurs des essences restent stables. Un appui sur la barre ou le nom de la grandeur ouvre « Comparer les parts ». Chaque pourcentage compare une essence au reste du même lot sur cette grandeur, avant arrondi.

Quand une marque à couper est rapprochée d’un inventaire, le taux compare les arbres à couper à l’inventaire initial. Les unités de la ligne « Prélèvement » suivent l’indicateur choisi. Les relevés d’origine restent intacts.

Le panneau de comparaison démarre sur les tarifs sélectionnés à cet instant. Si les deux familles sont présentes, chaque cadenas rétablit la série et le numéro de départ pour sa famille. Le brouillon de celle-ci reste en mémoire tant que ce panneau est ouvert. Avec deux tarifs figés ou un essai identique au départ, « Retenir cet essai » est désactivé. Fermer sans retenir l’essai l’abandonne. Un essai retenu qui modifie le cubage impose une nouvelle confirmation avant d’affecter le bilan.

| Contrôle sur les lots fictifs | Inventaire | Martelage |
|---|---:|---:|
| Surface terrière du chêne dans le lot | 64,0 % | 54,2 % |
| Part du chêne en volume | 61,5 % | 51,6 % |
| Part du chêne en nombre de tiges | 50,0 % | 40,0 % |
| Rapide n° 8, lent n° 10 | 19,500 m³ | 4,650 m³ |
| Résineux figés, rapide n° 9 | 20,250 m³ | 4,800 m³ |
| Feuillus figés, lent n° 11 | 19,917 m³ | 4,775 m³ |
| Les deux tarifs en essai, n° 9 et n° 11 | 20,667 m³ | 4,925 m³ |

## V1 · version initiale

29 décembre 2026 · Interface Android native · [Maquettes validées](../maquettes/technicien/README.md#synthèses-inventaire-et-martelage-v1)

Le technicien retrouve le dossier et la zone en haut de page. Les illustrations du bandeau et des essences sont des repères graphiques. Elles ne constituent ni une photographie du terrain ni une identification d’espèce.

## Parcours et portée

Depuis l’accueil Technicien, toucher **Explorer → Synthèses**, puis sélectionner la parcelle et le relevé. La ligne de chaque relevé rappelle sa finalité, la zone disponible, la date et la révision. La commande « Voir la synthèse » de la fiche du relevé utilise la même destination. La barre de navigation flottante se retire sur cette page pour laisser libres les boutons de confirmation et de préparation des documents.

- **Cubage.** Seules les familles du relevé sont proposées. Le dernier tarif confirmé et la préférence explicite sont distincts et propres à l’identité de travail. La liste des numéros s’ouvre sur le choix courant. Confirmer les classes de diamètre à 1,30 m et le pas de 5 cm pour appliquer les choix. À la prochaine ouverture, confirmer à nouveau.
- **Comparer.** Sélection et essai portent sur le même lot. Chaque famille possède ses propres commandes. « Retenir cet essai » modifie le projet de cubage et réinitialise l’attestation. Le bilan et l’export conservent les valeurs confirmées. La fermeture du panneau sans validation abandonne l’essai. « Revoir le cubage » rétablit les derniers choix du bilan.
- **Bilan.** Le volume du lot, l’effectif et la surface terrière des classes comptées sont distincts. « Volume » et « Tiges » changent la grandeur de répartition par essence. Toucher la barre permet de juxtaposer les pourcentages par volume et par nombre de tiges. Toucher une essence ouvre le détail des classes, de la surface terrière et du cubage. « Calcul » permet de revenir aux paramètres et « Voir les diamètres » réunit les classes du lot.
- **Martelage.** Le sens de la marque vient du technicien. À défaut de consigne, avec une marque à conserver ou des marques mixtes, le volume marqué reste lisible et ne produit pas de vente ni de prélèvement. Le changement de consigne efface la liaison et les hypothèses commerciales du martelage.
- **Vente.** Qualifier les produits puis saisir les conditions de l’offre. Les frais, le mode de présentation et la base de prix restent à distinguer. L’export technique ne contient pas les prix. Le rapport financier requiert des hypothèses chiffrées.
- **Menu.** La fiche du relevé, l’écologie, les sources et les exports existants restent accessibles selon les données et les droits. « Continuer sans volume » conserve l’accès à la fiche. Une donnée absente ne vaut pas zéro.

La synthèse s’ouvre sur le cubage pour une session de placette accessible dont la finalité est explicitement inventaire ou martelage. Une zone « Toute la parcelle » possède aussi une placette technique. Un historique non qualifié, une ancienne finalité combinée ou une session sans placette exploitable conserve son parcours compatible. Aucune finalité n’est attribuée par déduction du titre ou de la peinture.

## Méthodes et unités

Le comparateur principal porte sur les séries Schaeffer rapide et lente, numéros 1 à 20, classes de 15 à 100 cm par pas de 5 cm. La [qualification des méthodes](VERIFICATION_TARIFS_TERRAIN_2026-12-13.md) et les contrôles du moteur restent applicables. Les autres méthodes s’ouvrent dans un parcours distinct, avec leurs entrées et leurs documents. Elles ne sont pas classées par volume dans le comparateur Schaeffer.

La surface terrière G des classes est la somme de `effectif × π × diamètre_cm² / 40 000`, en m². Les totaux utilisent les valeurs avant arrondi. Pour un point de lecture, la classe de 30 cm au tarif lent n° 10 donne 0,750 m³ avant arrondi. Multiplier la valeur arrondie du tableau imprimé par les effectifs déplacerait le résultat. Les [tableaux 3 et 5 de J.-Y. Massenet](https://jymassenet-foret.fr/cours/dendrometrie/Coursdendrometriepdf/DENDRO6-2007.pdf#page=19) servent à contrôler la reproduction des séries à leur précision de publication. Ils ne valident pas le numéro à appliquer à une forêt.

## Conditions du rapprochement

L’inventaire doit être complet, clôturé avant le martelage dans une campagne distincte et sur le même périmètre. La révision retenue, l’accès, les données archivées, les paramètres, la population, le protocole et la surface horizontale inventoriée doivent être vérifiables. Chaque classe de chaque essence marquée doit pouvoir être incluse dans l’inventaire. Les tarifs des familles communes doivent coïncider.

Deux distributions compatibles ne prouvent pas l’identité physique des arbres. Le technicien doit encore confirmer que les arbres marqués étaient recensés et que les seuils sont identiques. Si plusieurs inventaires sont compatibles, le technicien choisit explicitement la référence. Un changement de référence annule l’attestation de la précédente. Les références sont relues à la validation. Le taux en volume et le volume qui resterait sur pied s’affichent ensemble sur le bilan. La ligne ouvre la répartition des trois grandeurs avant et après intervention. Le lien reste temporaire et disparaît notamment en quittant l’activité. Les volumes, sections et effectifs restants sont des projections. Aucune coupe, quantité marchande ou donnée à l’hectare n’est créée par ce calcul. Une consultation d’archive ne réécrit pas le rapport scellé.

## Cas reproductible

| Opération fictive | Chênes de classe 40 | Pins de classe 30 | Volume initial | Essai | Surface terrière |
|---|---:|---:|---:|---:|---:|
| Inventaire | 10 | 10 | 19,500 m³ | 20,667 m³ | 1,963 m² |
| Martelage | 2 | 3 | 4,650 m³ | 4,925 m³ | 0,463 m² |

Le premier calcul utilise le rapide n° 8 pour les feuillus et le lent n° 10 pour les résineux. L’essai passe aux numéros 9 et 11 dans les mêmes séries. Les cas instrumentés du projet sont indépendants les uns des autres. Dans le seul scénario de liaison, un inventaire de référence distinct est créé avant le martelage. Avec l’attestation d’inclusion, la projection laisse 15 tiges, 14,850 m³ et 1,500 m². La part désignée représente 23,8 % du volume, 23,6 % de la surface terrière et 25 % des tiges.

## Points d’entrée techniques

| Élément | Rôle |
|---|---|
| [MainScaffold](../../app/src/main/java/com/forestry/counter/presentation/navigation/MainScaffold.kt) et [ExplorerContextMenu](../../app/src/main/java/com/forestry/counter/presentation/screens/explorer/ExplorerContextMenu.kt) | Accès commun depuis Explorer et maintien des actions principales en bas de page |
| [MartelageScreen](../../app/src/main/java/com/forestry/counter/presentation/screens/forestry/MartelageScreen.kt) et [TimberWorkspace](../../app/src/main/java/com/forestry/counter/presentation/screens/forestry/TimberWorkspace.kt) | Navigation existante, dossier lisible, préférences et exports |
| [SurveyDashboard](../../app/src/main/java/com/forestry/counter/presentation/screens/forestry/SurveyDashboard.kt) | Coordination des vues, validation et séparation entre essai et résultat confirmé |
| [BalanceRates](../../app/src/main/java/com/forestry/counter/presentation/screens/forestry/BalanceRates.kt) | Sélection par famille et comparaison des tarifs |
| [SurveyBalance](../../app/src/main/java/com/forestry/counter/domain/calculation/SurveyBalance.kt) | Vérification du lot, regroupements et écarts |
| [HarvestComparison](../../app/src/main/java/com/forestry/counter/domain/calculation/HarvestComparison.kt) | Contrôles de compatibilité et simulation |
| [TimberReportPdf](../../app/src/main/java/com/forestry/counter/domain/usecase/export/TimberReportPdf.kt) | Bordereau estimatif et simulation de vente |
| [SurveyBalanceTest](../../app/src/test/java/com/forestry/counter/domain/calculation/SurveyBalanceTest.kt) | Tests du modèle et des cas de refus |
| [SurveyDashboardUiTest](../../app/src/androidTest/java/com/forestry/counter/ui/SurveyDashboardUiTest.kt) | Navigation Compose, transactions Room dans une base de test, identité de test |

## Rejouer les tests ciblés

Avec le JDK 17 et les dépendances Android du projet, depuis la racine GeoSylva, exécuter `.\gradlew.bat :app:testDebugUnitTest --tests "*SurveyBalanceTest" --tests "*FamilyCubage*" --tests "*SchaefferClassCubageTest"`.

Sur un émulateur réservé aux tests, sélectionner les classes `com.forestry.counter.ui.SurveyDashboardUiTest` et `com.forestry.counter.ui.ExplorerTechnicienUiTest` avec Android Studio. Les observations et le propriétaire sont fictifs. L’exercice lit et écrit les préférences locales de l’application de test. L’identité de chaque cas est distincte. La suite ne demande aucune synchronisation ni aucun compte distant.

Pour le contrôle manuel, ouvrir la liste sur un inventaire puis un martelage. Essayer les numéros 1, 10 et 20. Fermer la comparaison sans la retenir, revenir au bilan, puis contrôler le volume en m³ dans le bordereau. Recommencer en retenant l’essai et en confirmant le cubage. Sur le même compte, rouvrir le dossier et vérifier que l’attestation de mesure est à nouveau demandée, même si les tarifs ont été conservés. Répéter en sombre puis avec un texte agrandi.

Pour éprouver la liaison, mettre en regard le martelage de cinq arbres et deux campagnes complètes, l’une de 20 tiges et l’autre de 40 tiges, sur la même zone. Dans ce contrôle fictif, les deux comptages ne diffèrent que par leurs dates et leurs effectifs, à répartition égale dans chaque essence. Sélectionner la première référence, confirmer l’inclusion puis changer de référence. L’attestation doit se décocher. Avec 39,000 m³ au départ, les 4,650 m³ marqués représentent 11,9 % et le restant simulé vaut 34,350 m³. Passer ensuite à « Marque à conserver ». Vérifier que la projection disparaît et que la vente reste inaccessible.
