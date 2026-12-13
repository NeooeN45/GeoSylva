# Cubage des feuillus et des résineux

## Entrées et portée

La procédure s'applique aux tiges observées dans une session sur une placette. Le cycle de vie technique `MartelageStates` est commun aux inventaires et aux martelages. Le choix du tarif ne modifie ni la finalité du relevé ni les arbres désignés. Il ne valide pas à lui seul un volume marchand, une extrapolation à l'hectare ou une quantité payable.

`FamilyCubageSource` reçoit le relevé entier, sa parcelle, sa placette, sa session et le catalogue des essences. La famille provient de `Essence.categorie`. La catégorie spéciale de la tige, par exemple un arbre bio, ne donne pas sa famille botanique. Une essence inconnue, ambiguë ou sans catégorie bloque le calcul du total. Les doublons d'identifiant, les tiges supprimées et les tiges d'une autre session sont également refusés.

## Choix et stockage

1. Obtenir l'instantané d'autorisation de lecture de la synthèse. Appeler `FamilyCubageStore.open` à chaque nouvelle ouverture du dossier, y compris si un tarif par défaut existe.
2. Présenter uniquement les familles rencontrées et leurs effectifs. Un défaut explicite a priorité sur le dernier choix. En l'absence des deux, il n'y a pas de numéro présélectionné.
3. Vérifier la série et le numéro au regard des arbres témoins de chaque groupe. Confirmer les classes de diamètre à 1,30 m. Les classes admises vont de 15 à 100 cm par pas de 5 cm. Pas d'arrondi implicite d'une mesure individuelle.
4. Appeler `FamilyCubageStore.confirm` avec l'état courant du relevé. Une demande n'est utilisable qu'une fois. L'accès révoqué, une correction de mesure ou un conflit de préférences nécessitent une nouvelle demande. En cas d'échec de lecture ou d'écriture du DataStore, ne pas annoncer un choix sauvegardé.
5. Pour une révision clôturée, utiliser les tiges, la parcelle et la placette de l'instantané V2. Une simulation exige un instantané décodable avec un rapport cohérent et une empreinte vérifiable. Elle laisse le document initial intact. Les anciennes archives sans placette ou sans calcul vérifiable restent hors du calcul par groupe.

Le DataStore enregistre la série et le numéro, séparément par famille. Sa clé distingue le mode local de chaque compte et inclut la version de la formule. Elle utilise une empreinte de la portée de compte. Cette empreinte ne chiffre pas les préférences. Ni le relevé ni la confirmation des mesures n'y sont enregistrés.

## Contrôles de référence

Le calcul emploie les séries Schaeffer de [J.-Y. Massenet, chapitre 6, pages 17 à 21](https://jymassenet-foret.fr/cours/dendrometrie/Coursdendrometriepdf/DENDRO6-2007.pdf#page=18). Le numéro est compris entre 1 et 20. Le passage par `SchaefferClassCubage` conserve le cumul sans arrondi par arbre. Voir aussi la [table rapide n° 9 publiée pour Cuzieu par l'ONF](https://www.onf.fr/%2B%2Bamgt%2B%2BA011906X/%2B%2Bzfiles%2B%2B25d1e2b2#page=30).

| Série et numéro d'essai | Essence | Tiges | Classe | Volume par tige | Sous-total |
|---|---|---:|---:|---:|---:|
| Rapide 8 | Chêne sessile | 10 | 40 cm | 1,20 m³ | 12,00 m³ |
| Lent 10 | Pin maritime | 10 | 30 cm | 0,75 m³ | 7,50 m³ |
| Total des observations | | 20 | | | 19,50 m³ |

Ces tarifs illustrent un calcul sur données fictives. Ils ne constituent pas une recommandation pour ces essences ou pour un département.

Les sept sélections historiques de `TarifMethod` ne satisfont pas les conditions de la nouvelle synthèse. Les anciens `SCHAEFFER_1E` et `SCHAEFFER_2E` ne désignent pas les séries rapide et lente. Les fonctions historiques peuvent fournir un numéro, une essence ou un facteur générique. Leur résultat ne doit pas servir de repli. Activer une autre méthode exige la vérification de la source, du domaine d'application, des mesures disponibles et de cas de référence indépendants.

| Essai | Contrôle attendu |
|---|---|
| `FamilyCubageTest` | 720 combinaisons par classe, série et numéro, groupes mixtes, cas incomplets, historique et révision V2 |
| `FamilyCubageStoreTest` | Relecture sur disque, révocation, profils séparés, absence de choix automatique, conflit de deux ouvertures |
| `FamilyCubagePanelTest` | Sélection sur Android, confirmation obligatoire à chaque ouverture et famille absente masquée |
| `GSIE/API/scripts/verify_geosylva_export.py` | Rejeu local indépendant des exports clôturés V4 et V5, comparaison par essence et contrôle de la couverture |

Le JSON de synthèse ne contient pas la géométrie complète nécessaire au recalcul de l'empreinte Android. Le contrôle Python compare les empreintes présentes, détecte les doublons et recalcule les volumes. Il ne prouve pas l'authenticité du relevé, la famille botanique déclarée ou la validité terrain du tarif retenu.
