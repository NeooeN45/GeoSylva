# Qualité et vente, puis suivi du chantier

| Champ | Valeur |
|---|---|
| Produit | GeoSylva Android 3.0.0 |
| État | Développement local, maquette validée le 14 décembre 2026 |
| Référence | [Planche des deux métiers](../maquettes/technicien/qualite-vente-chantier-v01.png) |

## Depuis la synthèse du technicien

1. Confirmer les tarifs Schaeffer de la placette. Dans la synthèse, ouvrir **Vente** ou **Comparer les ventes**.
2. Choisir **Modifier**, répartir le volume de chaque essence par produit et qualité puis confirmer. Les qualités commerciales sont indépendantes des notes sanitaires. La modification d’une ligne oblige à revoir les prix unitaires.
3. Déplier un mode de vente pour retrouver le brut, l’exploitation éventuelle, les honoraires, les autres frais et le net HT. Un montant absent laisse le scénario à compléter. Le lien sous les quatre lignes ouvre la saisie des prix et des frais. Les PDF et les repères départementaux restent disponibles sous le comparatif.
4. Appuyer sur **Préparer le chantier**. Sélectionner un dossier actif de la parcelle ou nommer un nouveau dossier. Vérifier les produits, le lot et le périmètre. Préciser le lieu prévu, la convention de mesure en m³ solides et sa version éventuelle. Valider pour créer la fiche locale.

Les quatre montants se rapportent aux hypothèses de l’utilisateur. Le vert indique un maximum calculé seulement si plusieurs scénarios sont chiffrés sur le volume intégral et tous de même origine. Il ne garantit aucune recette. En cas de pertes de découpe, le volume non réparti reste visible. La prévision du chantier reprend uniquement la somme des produits confirmés et peut être inférieure au cubage total.

## Depuis le dossier du conducteur

1. Dans **Chantiers**, ouvrir le dossier enregistré puis **Suivi du chantier**. Les consignes précisent la placette, les séries de cubage, la convention et les quantités attendues. Un lot correspond à un seul relevé sur une placette. Il n’y a aucune extrapolation à l’hectare.
2. Associer les bois physiques au dossier. **Saisir une réception** rejoint la réception du chantier. Un nouvel éditeur s’ouvre si un bois disponible est lié. Sans candidat, vérifier les associations avant d’enregistrer une réception. Un chantier archivé se consulte en lecture seule.
3. Après validation, toucher **Classer les réceptions** ou une ligne du tableau. Associer chaque ligne entière à la bonne essence, au bon produit et à la bonne qualité. Les lignes sans classement et les unités ou conventions incompatibles restent signalées. L’écart est suspendu tant que ces lignes rendent la comparaison incomplète.
4. Vérifier les volumes par produit. Le taux de réception peut dépasser 100 %. Seule la longueur de la barre est plafonnée. Une annulation sort la ligne du total. La pièce reste dans le registre physique.

Le classement ne crée ni mouvement de stock, ni facture, ni quantité payable. Le dossier continue de donner accès au carnet. La profession détermine les écrans proposés. L’accès aux données dépend du compte et de la parcelle.

## Exemple de contrôle

Les [hypothèses de vente du cas fictif de Lanmary](SYNTHESES_VENTE_2026-12-13.md) donnent respectivement 1 390 €, 1 410 € et 1 554 € nets HT. Le prix bord de route en bloc reste à compléter. Les réceptions de test sont déclarées en m³ solides sous écorce, version 1.

| Sciage | Prévu en m³ | Reçu classé en m³ | Écart en m³ |
|---|---:|---:|---:|
| Chêne sessile B | 8,400 | 8,100 | −0,300 |
| Chêne sessile C | 3,600 | 3,800 | +0,200 |
| Pin maritime B | 7,500 | 7,000 | −0,500 |
| **Total** | **19,500** | **18,900** | **−0,600** |

Le rapport 18,900 / 19,500 donne 96,923… %, arrondi à 97 %. La simulation financière reste inchangée.

## Conservation et limites

- La simulation commerciale demeure dans l’espace de travail de la synthèse. La fiche de tri persiste dans la base locale, dans le même espace et sur le même appareil. Elle n’est pas synchronisée avec un autre téléphone et n’est pas ajoutée à l’archive de chantier existante.
- Le modèle sérialisé contient la provenance du relevé, les libellés techniques, les volumes et les liens vers les lignes validées. Il exclut les devis, les montants et les frais. Le filtre des libellés écarte les mentions financières explicites. Garder les champs libres strictement techniques.
- La fiche utilise un emplacement réservé de la table des brouillons de terrain, limité à 100 000 octets. L’écriture du dossier neuf et de sa fiche est atomique. Un conflit de révision exige une relecture. Le dossier ne peut pas perdre le lien à sa parcelle source tant que la fiche existe.
- Une révision conserve les associations actives. Un produit déjà affecté ne peut pas disparaître de la prévision. Il faut d’abord corriger son classement. Un autre lot, une autre convention ou une autre origine nécessitent un dossier distinct.
- Le bandeau avec grumes est une illustration générée par IA. Il ne constitue pas un relevé photographique du chantier. Le bandeau forestier et les illustrations botaniques proviennent des ressources locales existantes.
