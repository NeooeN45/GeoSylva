# Paquet cartographique de Dordogne · outils de fabrication et de contrôle

| Champ | Valeur |
|---|---|
| Référence | GeoSylva · department:24 · édition 24.1 |
| Statut | Draft |
| Version | 3.0.0 |
| Auteur | Codex |
| Date | 2026-12-18 |

## 1. Utilisation

Ce répertoire s’exécute hors du téléphone. Il prépare un SQLite sans clé privée, identifiant ni donnée d’utilisateur. Seule la chaîne de distribution doit signer et publier le manifeste. La production n’est pas raccordée à ce pilote. L’application continue à lire les anciennes versions et vérifie une nouvelle édition avant de l’activer.

Le profil qualifié pour cet essai utilise le cadastre de septembre 2026 et des sources hétérogènes. Une mise à jour des flux en ligne peut changer les identifiants, les anomalies ou les effectifs. Les assertions sont propres à ce millésime et doivent être réexaminées avant une nouvelle publication. Définir un nouveau numéro d’édition pour toute différence de contenu.

## 2. Reproduction sur hôte

Utiliser Python 3.12 avec les dépendances de `requirements.txt`. Dans un espace de travail neuf, définir `D24_SOURCE` et `D24_OUT` avec des chemins absolus, indépendants du répertoire des sources applicatives. Ne jamais utiliser un répertoire de livraison déjà publié pour produire un autre pack. Les scripts de qualification utilisent des assertions Python, conserver le mode normal sans optimisation.

1. `python acquisition.py DOSSIER_SOURCES inventaire.json --telecharger` acquiert les distributions publiques. Sans ce dernier argument la commande relit seulement les fichiers en place. Conserver les acquisitions et les empreintes des flux vivants.
2. `python extraire.py BDFORET FORETS-ANCIENNES ACCESSIBILITE-PHYSIQUE-FORETS BDTOPO` vérifie les archives pendant l’extraction sélective. Contrôler les millésimes des noms de fichiers avant toute nouvelle qualification.
3. Décompresser dans `D24_OUT/relief/hgt` les tuiles HGT Skadi N44 et N45 croisées avec W001, E000 et E001. Vérifier leurs six empreintes. Le rapport du pilote archive les adresses exactes et les crédits dans `relief`.
4. `python paquet.py cadastre` contrôle les identifiants et indexe le flux cadastral par fenêtres de 0,02 degré. Le code de section et le numéro sont tirés de l’IDU pour garder les zéros significatifs. Une géométrie invalide reste signalée et ne constitue jamais une proposition automatique.
5. `python grilles.py terrain` puis `python grilles.py engins` préparent des blocs de 256 × 256 valeurs. Le relief est une grille de nœuds HGT à une seconde d’arc. Les classes de débardage sont les valeurs IGN de la grille Lambert-93 de 5 m, sans interpolation entre classes.
6. `python couches.py onf zones vegetation anciennete lieux routes eau plans_eau` compile les autres couches. Les tronçons fictifs et les objets hors service sont écartés. Les zonages sont recoupés avec la limite départementale.
7. `python assembler.py` produit le fichier, le catalogue non signé et l’empreinte. La signature, le transport et la publication relèvent du service de distribution. La clé du banc local ne doit jamais être configurée dans une livraison.
8. Définir `CONTROLE_24` avec le chemin absolu de l’archive puis exécuter `python -m pytest -q test_paquet.py`. Le script `controle.py` du pilote relit également chaque bloc après signature. Il attend le manifeste signé, la clé publique du banc, et les décomptes de référence indépendants sous `D24_OUT/reference/cadastre.json`. En exploitation, la confiance doit venir de la clé de distribution configurée indépendamment du téléchargement.

## 3. Contrat de lecture

Le manifeste signé est lié au fichier entier par la taille et SHA-256. Le lecteur Android contrôle le schéma SQLite, les métadonnées embarquées, le profil des sources, les sommes par couche et les limites des blocs avant consultation. Une édition incompatible est refusée. Les lectures des blocs sont bornées et ne requièrent pas une décompression de tout le département sur le téléphone.

- Le schéma v3 utilise `pack_metadata`, un index d’emprises `blocks` et les données compressées `contents`. Chaque bloc spatial contient au plus 256 enregistrements et 990 000 octets après décompression. Les grilles font exception à la représentation vectorielle, avec un bloc par tuile.
- Les objets de base conservent leurs identifiants. Le PCI reste à sept décimales géographiques, les contours ONF sont des GeoJSON WGS84. Le lecteur filtre avant décodage, exclut les géométries signalées et donne priorité à la source départementale sur une autre publication du même IDU.
- Le contexte cartographique est en WKB Lambert-93, précision centimétrique de stockage. Elle ne représente pas la précision des levés. Les grands objets sont découpés. Les pourcentages par libellé sont calculés sur la surface du contour. Plusieurs zonages peuvent se superposer, leur somme n’est pas un taux de couverture. Les effectifs techniques de fragments et de tuiles se distinguent des effectifs des objets sources.
- La carte déduit une commune à 95 % de couverture cadastrale au minimum, pour un unique code INSEE et une lecture complète. Aucune attribution de propriété. Les valeurs de terrain restent prioritaires. Les lieux-dits, formations, zones, classes de débardage et distances sont dérivés à la demande.
- Les distances en plan sont cherchées dans un rayon de 500 m autour du contour, sans autorisation de circulation déduite. Les résultats d’accessibilité sont indicatifs. Un nœud de relief non positif en Dordogne ne produit pas de pente. Le lecteur s’abstient si le volume à traiter dépasse les limites de calcul. Le contour administratif simplifié sert à écarter les secteurs de bordure incertains.

## 4. Sources principales

[Cadastre Etalab](https://cadastre.data.gouv.fr/datasets/cadastre-etalab) · [ONF](https://geo-onf.opendata.arcgis.com/) · [Données IGN](https://data.geopf.fr/telechargement/capabilities) · [Sylvoécorégions IGN](https://inventaire-forestier.ign.fr/spip.php?article729) · [Inventaire national du patrimoine naturel](https://inpn.mnhn.fr/) · [Relief Skadi](https://registry.opendata.aws/terrain-tiles/).

Les données du pilote sont destinées à l’évaluation locale. Avant distribution publique, confirmer les droits et crédits pour chaque couche et revoir les indicateurs de terrain sur plusieurs sites.

## 5. Recette Android de l’édition 24.1

Utiliser une copie jetable de l’émulateur prévue pour Lanmary, sans compte utilisateur. Le banc doit servir sur la boucle locale la version initiale d’essai, puis le département 24.1. Construire les deux APK de débogage avec la clé publique du banc. Le test exige le paramètre d’instrumentation `banc=lanmary`, un émulateur SDK et cette configuration locale. Une exécution ignorée ne valide rien.

1. Exécuter `DepartmentPackJourneyTest.installation` avec l’extrait d’essai de Lanmary et le témoin administratif de Gironde. La fiche de la parcelle 23 doit rester incomplète.
2. Pour `repriseDepartement`, présenter le catalogue 24.1 et interrompre la réponse après 215 092 736 octets. Vérifier la présence du fragment et l’édition active inchangée.
3. Pour `departementComplet`, rendre la réponse complète disponible. Le journal de transport doit confirmer une reprise HTTP 206. Comparer les empreintes des fichiers. Les contrôles portent sur les quatorze couches, les références cadastrales, la recherche de Lanmary, le parcellaire ONF, le relief, les classes de végétation, la desserte et les milieux naturels.
4. Retirer la redirection, couper le Wi-Fi et activer le mode avion de l’émulateur. Après arrêt du processus, exécuter `controleSansReseau`, puis `DordogneCoverageTest.communesHorsLigne`. Ouvrir ensuite la fiche depuis l’activité principale en clair et en sombre.

Le fichier `app/src/androidTest/assets/dordogne-24.1.csv` est réservé à l’APK de tests. Il contient un point intérieur par commune du PCI Etalab de septembre 2026, son IDU et les correspondances attendues, sans observation utilisateur. Pour le renouveler, repartir du premier IDU exploitable de chaque commune fourni par `controle.py`. Calculer un point intérieur avec GEOS puis énumérer toutes les géométries qui le contiennent. Vérifier les correspondances multiples sur les entités d’origine. Pour 24.1, deux points relèvent de deux communes. L’assertion contrôle que la fiche ne leur attribue aucune commune unique.
