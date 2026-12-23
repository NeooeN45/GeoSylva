# Cas de référence pour la fiche Infos parcelle

Extraits publics consultés le 17 décembre 2026 pour les tests locaux, sans dossier d’utilisateur.
Les fichiers sont placés dans les ressources JVM et ne font pas partie de l’application Android.

- `23.wkt` contient le contour original de la parcelle 23 de Lanmary, forêt F17273I. Parcelles forestières publiques, © ONF Paris, 2026. Mise à jour publiée le 22 mars 2026. Références de contrôle de l’objet 22791 en Lambert-93, 169 892,1594 m² et 3 982,8473 m.
- `cadastre.jsonl` contient les 92 candidats du [Parcellaire Express](https://geoservices.ign.fr/parcellaire-express-pci), © IGN et DGFiP, Licence Ouverte 2.0. Extrait par emprise, géométries conservées, colonnes réduites aux besoins du test. Coordonnées en longitude et latitude WGS84.

Le calcul indépendant sur l’union des surfaces intersectées donne 98,10 % et 25 intersections positives, dont cinq sous 100 m². Il ne vaut pas attribution de propriété. Le test part des objets décodés et contrôle le calcul géométrique. La vérification des signatures relève des tests de packs.
