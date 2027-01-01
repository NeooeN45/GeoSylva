# Cas de référence pour la fiche Infos parcelle

Extraits publics consultés le 17 décembre 2026 pour les tests locaux, sans dossier d’utilisateur.
Les fichiers sont placés dans les ressources JVM et ne font pas partie de l’application Android.

- `23.wkt` contient le contour original de la parcelle 23 de Lanmary, forêt F17273I. Parcelles forestières publiques, © ONF Paris, 2026. Mise à jour publiée le 22 mars 2026. Références de contrôle de l’objet 22791 en Lambert-93, 169 892,1594 m² et 3 982,8473 m.
- `cadastre.jsonl` contient les 92 candidats du [Parcellaire Express](https://geoservices.ign.fr/parcellaire-express-pci), © IGN et DGFiP, Licence Ouverte 2.0. Extrait par emprise, géométries conservées, colonnes réduites aux besoins du test. Coordonnées en longitude et latitude WGS84.

Le calcul indépendant sur l’union des surfaces intersectées donne 98,10 % et 25 intersections positives, dont cinq sous 100 m². Il ne vaut pas attribution de propriété. Le test part des objets décodés et contrôle le calcul géométrique. La vérification des signatures relève des tests de packs.

## Complément de référence du 30 décembre 2026

Le fichier `references-24-2.json` est le complément public de test du pack pilote, conservé dans les seules ressources JVM. L’APK d’instrumentation reprend le même contour ONF dans `androidTest/assets/lanmary-23.wkt`. L’application distribuable reçoit les données par le lecteur de packs.

- [Insee, COG 2026](https://www.insee.fr/fr/information/8740222), 503 communes du département 24 au 1er janvier 2026.
- [Météo-France](https://www.data.gouv.fr/datasets/donnees-climatologiques-de-base-quotidiennes), sept stations avec les six séries complètes et contrôlées de novembre 2026.
- [BD TOPAGE 2025, IGN et OFB via Sandre](https://www.data.gouv.fr/datasets/cours-deau-metropole-2025-bd-topage-r), neuf cours d’eau découpés sur une fenêtre locale de 12 km de côté en Lambert-93.
- [IGN, LiDAR HD](https://www.data.gouv.fr/datasets/nuages-de-points-lidar-hd), trois dalles de la mission 21LHD2HM, vol du 8 octobre 2021, édition du 26 juin 2025. Statistiques expérimentales de terrain et de végétation sur le seul contour reconnu. La végétation haute est décrite par le 95e centile des maxima par maille de 1 m² après soustraction du sol interpolé, classe 5 au-dessus de 1,50 m.

Ces quatre compléments sont issus de données sous Licence Ouverte 2.0. Les empreintes des acquisitions sont dans `origins`. Pour le LiDAR, il s’agit du SHA-256 de la concaténation des trois empreintes hexadécimales triées. La grille de relief de référence antérieure reste distincte. Les cinq tiges de la recette Android et les offres du test sont fictives.
