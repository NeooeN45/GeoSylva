# GeoSylva · Vérification du relevé IBP V2

| Champ | Valeur |
|---|---|
| Identifiant | DEC-000103 · GeoSylva, page Technicien 02 |
| Statut | Review |
| Version | 1.0.0 |
| Date | 2026-12-19 |
| Auteur | Codex, à la demande de Camille Perraudeau |

## 1. Résumé

GeoSylva produit les deux composantes de l’IBP à partir des observations. L’exemple ci-dessous permet de vérifier les dix notes, puis la réouverture de la visite. Il s’agit d’un jeu de contrôle inventé pour le test, sans valeur de diagnostic de la forêt de Lanmary.

## 2. Reproduire le contrôle

Choisir **Explorer → Diagnostics**, puis sélectionner une parcelle et une placette d’essai. Ouvrir **Biodiversité potentielle (IBP)**. Dans **Paramètres du relevé**, utiliser **Parcours en plein**, **1 · Faibles contraintes** et **20 000 m²** réellement parcourus. Le nom de la placette sert de rattachement. Sa surface ne remplace celle parcourue que sur choix explicite. Pour cet essai, ne pas reprendre les 500 m² de la placette de démonstration.

Les entrées A à G se trouvent sous **Peuplement**. Les trois dernières sont sous **Contexte**. Un tiret signifie « à renseigner ». Sur les compteurs, toucher le tiret pour saisir zéro, puis le nombre pour le modifier au clavier. Valider chaque menu avant d’enregistrer le relevé.

## 3. Notes de référence

Les entrées sont ici exprimées sur la zone entière. GeoSylva calcule les densités pour deux hectares.

| Facteur | Observation de contrôle | Vérification indépendante | Note |
|---|---|---|---:|
| A · Essences | 5 genres de la liste de base, couvert d’au moins 50 % | Seuil de cinq atteint sans plafonnement | 5 |
| B · Structure | 4 strates à au moins 20 % | Classe de trois à quatre strates | 2 |
| C · Bois mort sur pied | 1 gros et 1 moyen | 0,5 gros/ha et 1 bois/ha au total | 1 |
| D · Bois mort au sol | 6 gros et 0 moyen | 3 gros/ha | 5 |
| E · Bois vivants | 5 très gros et 1 gros | 2,5 très gros/ha | 2 |
| F · Dendromicrohabitats | 6, 2 et 2 arbres pour les trois premiers groupes, zéro pour les autres | Après plafonnement, 2 + 1 + 1 = 4 arbres/ha | 2 |
| G · Ouvertures florifères | 5,1 % | Plus de 5 % en cas 1 | 2 |
| H · Continuité | Forêt ancienne sans défrichement ni reboisement avec travail du sol en plein | Continuité depuis le minimum forestier | 5 |
| I · Eau | Un seul type, source ou suintement | Un type distinct | 2 |
| J · Rochers | Deux types sur 22 m² et 25 m² | Les deux dépassent séparément 20 m² | 5 |

Le **peuplement et la gestion donnent 19/35** et le **contexte 12/15**. Leur somme indicative est **31/50**. L’interprétation du CNPF reste séparée par composante. De retour dans **Menu du relevé → Historique**, développer la visite, la rouvrir et consulter le bilan. Les dix valeurs doivent rester identiques.

### Points de contrôle supplémentaires

- Le filtre de saisie rapide n’enlève aucun facteur du décompte. Sans paramètres complets ou avec une mesure manquante, aucun total n’est attribué.
- Le seuil de 50 % du couvert autochtone et celui de 20 % des strates sont inclusifs. Pour les rochers, 20 m² exactement ne suffisent pas. Une absence explicite diffère d’une donnée manquante.
- Le cas de croissance influe sur A, B, les catégories de diamètre de C à E et G. Une modification du cas impose de vérifier les mesures liées à ces seuils. Le technicien identifie les essences autochtones du site, les essences à faible croissance et les cas dérogatoires.
- En parcours partiel, renseigner séparément les lisières non recoupées et la surface du peuplement. Avec 0,5 % dans la zone, 50 m de lisière à 2 m de large sur 20 000 m² ajoutent 0,5 point de pourcentage. Le résultat de 1 % vaut 5 points.
- En systématique, saisir les couverts en pourcentage. Dans le bilan, sélectionner une visite compatible par autre placette du groupe. Les données brutes sont agrégées avec pondération par surface avant notation. Le bilan de groupe est recalculé à la demande, sans remplacer la visite de chaque placette. Le relevé complémentaire hors des placettes n’est pas un dossier distinct dans cette version.
- Le parcours en plein permet d’appliquer les seuils au kilomètre aux peuplements linéaires de moins de 15 m de largeur. La saisie de la longueur et la présence d’une lisière florifère interviennent dans ce cas particulier.
- Le schéma 4 conserve les observations dans le champ JSON existant. Les visites antérieures s’ouvrent en lecture seule. La saisie de la V2 ne modifie aucun calcul de martelage.
- Enregistrer le brouillon pour le conserver après arrêt de l’application. La saisie locale est indépendante de la synchronisation serveur.

## 4. Sources et essais

- [CNPF, IBP France v3.2 du 2 février 2026, p. 3–7](https://www.cnpf.fr/sites/socle/files/2026-04/IBP_FR_v3_2_260202.pdf#page=3) pour les seuils, les cas particuliers et les règles de comptage. Les définitions illustrées et les fiches de restitution se trouvent dans le même document.
- [CNPF, Méthodes de relevé du 9 septembre 2025, tableaux 4 et 5](https://www.cnpf.fr/sites/socle/files/2026-04/IBP_met_fr_250909.pdf#page=9) pour les conversions de surface, les regroupements et les compléments. Les seuils de la fiche 3.2 prévalent sur les exemples plus anciens.
- [Moteur de calcul](../app/src/main/java/com/forestry/counter/domain/model/IbpCnpf.kt), [barèmes de référence](../app/src/test/java/com/forestry/counter/domain/model/IbpCnpfReferenceTest.kt), [visites et regroupement](../app/src/test/java/com/forestry/counter/domain/model/IbpZoneTest.kt), [export du brouillon](../app/src/test/java/com/forestry/counter/domain/usecase/export/IbpQgisTerrainTest.kt).
- Exécuter `./gradlew.bat :app:testDebugUnitTest --tests "*Ibp*" --tests "*DiagnosticScopeViewModelTest"` depuis le dépôt GeoSylva. Ce contrôle technique ne vaut ni validation d’un peuplement réel ni certification du CNPF.

## 5. Historique

Le 19 décembre 2026, intégration de la V2 validée, contrôles des dix facteurs et cas de référence reproductible. Les illustrations de référence sont conservées dans [le registre des maquettes Technicien](maquettes/technicien/README.md).
