# Vérification des tarifs de terrain · 13 décembre 2026

> **Mise à jour.** Voir la [qualification complémentaire](QUALIFICATION_CUBAGE_2026-12-13.md). Elle remplace le constat sur le repli Schumacher-Hall désormais supprimé, précise la troisième entrée de la méthode IGN depuis 2014 et distingue les tables Algan. Le présent document conserve l’état antérieur.

Cette vérification porte sur les relevés sur pied de GeoSylva Technicien, base Android `076aa8c`, et sur le contrôle séparé des bois récoltés.

Les deux séries Schaeffer de `SchaefferClassCubage` permettent de calculer le volume estimé des **tiges effectivement relevées**. Une méthode mémorisée aide à la saisie. Elle reste à confirmer selon le peuplement, son âge, sa forme, la convention de mesure, le produit visé et les références locales. L’essence ou le département seul ne détermine aucun numéro. La répartition par famille ne rend pas homogènes des peuplements différents.

## Décider ce que le volume représente

| Méthode | Mesures et paramètres | Qualification pour cette synthèse |
| --- | --- | --- |
| Schaeffer rapide, n° 1 à 20 | Classe D à 1,30 m en cm. V = V45 × (D − 5) × (D − 10) / 1 400 | Estimation sur pied. Vérifier la concordance sur plusieurs classes témoins, notamment en structure hétérogène. |
| Schaeffer lent, n° 1 à 20 | Même diamètre. V = V45 × D × (D − 5) / 1 800 | Estimation sur pied. À examiner surtout en peuplement régulier homogène. Revoir le choix lorsque le peuplement évolue. |
| Algan historique | Table par numéro et par diamètre | La table originale et une approximation Schaeffer donnent parfois des valeurs différentes. À 40 cm, le n° 9 d’Algan donne 1,30 m³ et Schaeffer rapide 9 donne 1,275 m³ avant arrondi. Pas d’équivalence implicite. |
| Anciens `SCHAEFFER_1E` et `SCHAEFFER_2E` | Polynôme de circonférence en m, éventuellement multiplié par la hauteur pour le second terme. Plages internes 1–16 et 1–8 | Bloqués. Les coefficients embarqués ne sont pas rattachés à une table primaire précise. À 45 cm, `SCHAEFFER_1E` n° 9 retourne environ 3,431 m³, contre 1,700 m³ pour les deux séries de classes n° 9. |
| Ancien `ALGAN` | D en cm, H en m, puissance avec coefficients par essence | Bloqué. Cette équation ne reproduit pas la table historique. Le repli par famille peut substituer une autre essence. |
| Anciens `IFN_RAPIDE` et `IFN_LENT` | Polynômes en D et en D avec H, dm³ convertis en m³. Plages internes 1–36 et 1–8 | Bloqués. La méthode IGN consultée décrit l’utilisation de la circonférence et de la hauteur pour un volume bois fort tige sur écorce. Elle ne permet pas de valider les coefficients embarqués ni leurs correspondances d’essences. |
| `FGH` et `COEF_FORME` | Section G en m², H en m et facteur de forme f sans unité | Même identité géométrique V = f × G × H. Un cas de calcul avec f explicite est vérifié. Le coefficient, les mesures et la découpe manquent de qualification pour une activation générale. |
| Schumacher-Hall | D, H et triplet de coefficients. Modèle distinct du catalogue précédent | Hors synthèse. Le repli d’`ExpertForestryCalculator` pour une clé absente donne exp(−2) × D² × H. Avec `CH_SESSILE`, D = 40 cm et H = 20 m, ce chemin peut produire 4 330,729 m³. Le catalogue attend `QUPES`. Exiger une correspondance vérifiée et supprimer le repli avant tout raccordement. |
| Huber, Smalian, Newton | Longueur et diamètres respectivement au milieu, aux extrémités, ou aux trois sections. Convention d’écorce obligatoire | Volume géométrique d’une grume mesurée. Ne pas substituer le D à 1,30 m aux sections de la grume. |
| Pile rectangulaire | Longueur × largeur × hauteur moyenne en m, protocole identifié | Enveloppe apparente. Ni sommation avec les grumes, ni conversion commerciale sans convention. |

Pour les deux séries de classes, V45 = (8 + numéro) / 10 en m³. GeoSylva limite le diamètre à 15–100 cm par pas de 5. Certaines tables locales vont plus loin. Ne pas arrondir une mesure hors domaine pour l’accepter, ni réutiliser directement une classe de circonférence comme un diamètre. Traiter séparément les méthodes individuelles à hauteur qualifiée.

## Reproduire les témoins

Le fichier [ControleTarifsTerrainTest.kt](../../app/src/test/java/com/forestry/counter/domain/calculation/ControleTarifsTerrainTest.kt) complète [SchaefferClassCubageTest.kt](../../app/src/test/java/com/forestry/counter/domain/calculation/SchaefferClassCubageTest.kt).

1. Les tableaux 3 et 5 de [J.-Y. Massenet, chapitre VI, p. 17 à 21](https://jymassenet-foret.fr/cours/dendrometrie/Coursdendrometriepdf/DENDRO6-2007.pdf#page=19) ont été relus ligne à ligne. Pour chaque série, parcourir les 18 diamètres croissants puis, sur chaque ligne, les 20 numéros. Lire chaque volume imprimé en centièmes entiers pour D = 15 et en dixièmes entiers pour les autres lignes. Joindre ces 360 entiers sans zéros initiaux par des virgules ASCII, sans espace ni saut de ligne. Comparer le SHA-256 à l’empreinte du tableau dans le test. Le calcul de contrôle indépendant a retrouvé les 720 cellules à la précision publiée. Les volumes avant arrondi sont conservés pour les sommes.
2. Contrôler séparément les centièmes des annexes de l’ONF pour [le rapide 9, annexe 7.1.5](https://www.onf.fr/%2B%2Bamgt%2B%2BA011906X/%2B%2Bzfiles%2B%2B25d1e2b2#page=30) et [le lent 11 à Ohlungen](https://www.onf.fr/%2B%2Bamgt%2B%2BA027678N/%2B%2Bzfiles%2B%2B437b573a#page=82). La comparaison porte uniquement sur le domaine partagé.
3. Dans un exemple fictif, dix chênes sessiles à 40 cm au rapide 8 donnent 12,000 m³. Dix pins maritimes à 30 cm au lent 10 donnent 7,500 m³. Additionner les valeurs avant arrondi donne **19,500 m³**. Ce cas ne valide aucune affectation automatique par famille.
4. Appeler les sept anciennes méthodes et les numéros proposés sur deux essences. Vérifier l’absence de résultat sans hauteur lorsqu’elle est nécessaire, puis l’impossibilité de débloquer le cubage de la synthèse avec les anciens paramètres. Une sortie finie ne prouve aucune calibration.
5. Pour les bois récoltés, [FAO, manuel statistique, tableau 6.6](https://www.fao.org/4/x6831f/X6831f16.htm) fournit un premier billon de 5,70 m. Convertir les circonférences en diamètres. Les trois résultats imprimés se retrouvent à la précision publiée avec π approché par 22/7. Le test corrige cet écart de convention en conservant π mathématique dans GeoSylva. Vérifier en parallèle le refus de sommer une grume avec une pile.

## Références complémentaires sur les domaines et les unités

- [IGN, indicateurs, fiche 3.1.1](https://inventaire-forestier.ign.fr/IMG/pdf/IGD_TOME-2_V4-160613.pdf#page=92) détaille les mesures et la définition du bois fort.
- [ONF, annexe d’estimation à partir de G](https://www.onf.fr/%2B%2Bamgt%2B%2BA014177G/%2B%2Bzfiles%2B%2B37d74dee#page=103) donne un exemple local de coefficient de forme. Ne pas généraliser ses coefficients ni sa conversion commerciale.
- [Vallet et al., 2006](https://www.sciencedirect.com/science/article/pii/S0378112706002040) étudient le volume aérien total de sept essences, branches incluses. Cette publication ne justifie pas les coefficients d’un catalogue de 28 essences pour une vente de bois.

**Avant toute utilisation commerciale**, préciser le périmètre réellement exploité, le mode d’échantillonnage, les découpes, les pertes, la convention sur ou sous écorce, le mode de réception et l’unité de règlement. Vérifier les écarts sur des lots de terrain indépendants, par essence, station, classe et qualité. Conserver les volumes observés, estimés sur pied et réceptionnés séparément. La vérification arithmétique seule ne qualifie ni le tarif d’une parcelle, ni le volume réellement payable.
