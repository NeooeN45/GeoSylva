![GeoSylva sur Android — De la première mesure au bilan de la parcelle](docs/assets/terrain/geosylva.png)

<div align="center">

**[Sur le terrain](#sur-le-terrain)　·　[Les métiers](#les-métiers)　·　[Essayer GeoSylva](#essayer-geosylva)　·　[Documentation](#documentation)**

</div>

# GeoSylva

GeoSylva accompagne les techniciens forestiers dans leurs inventaires, leurs martelages et leurs diagnostics. Un même dossier relie **la forêt, ses parcelles, les placettes et les observations**. Au retour du terrain, vous retrouvez les mesures dans leur contexte pour préparer vos synthèses.

> **Version de travail 3.0.0 · Android 8 et versions suivantes**<br>
> La version 3.1 est en préparation. Les captures de décembre proviennent d’une branche de développement sur émulateur Android 16. Certaines fonctions illustrées ne figurent pas encore dans la branche principale.

## Sur le terrain

### 01　Lire la parcelle avant de se déplacer

À Lanmary, le contour de la parcelle 23 englobe **16,99 ha**. Le technicien superpose les pentes au satellite puis place trois points pour mesurer une zone de **6,6274 ha**. Les deux valeurs restent distinctes. La mesure concerne uniquement la zone tracée.

| Mesurer une surface | Régler la visibilité des pentes |
| :---: | :---: |
| [![Contour de la parcelle 23 et triangle de mesure](docs/assets/terrain/mesure.png)](docs/assets/terrain/mesure.png) | [![Réglage de la couche des pentes à 62 %](docs/assets/terrain/pente.png)](docs/assets/terrain/pente.png) |

### 02　Décrire le milieu et expliquer le résultat

Sur une station, recherchez une plante et indiquez son recouvrement. En bord de cours d’eau, le diagnostic de ripisylve suit chaque tronçon. Le bilan conserve le détail des critères pour expliquer la note indicative.

| Flore indicatrice | État des berges | Bilan du tronçon |
| :---: | :---: | :---: |
| [![Recherche et recouvrement d’une espèce](docs/assets/terrain/flore.png)](docs/assets/terrain/flore.png) | [![Saisie des quatre critères de berge](docs/assets/terrain/berges.png)](docs/assets/terrain/berges.png) | [![Répartition des points du diagnostic](docs/assets/terrain/bilan.png)](docs/assets/terrain/bilan.png) |

*Données de démonstration. Sélectionnez une capture pour l’agrandir. Fonds cartographiques et mentions de provenance dans l’application.*

### 03　Passer du comptage à la synthèse

- **Inventaire** — Choisissez la parcelle entière ou des placettes. Relevez les essences, les classes de diamètre ou de circonférence et les hauteurs disponibles.
- **Martelage** — Retrouvez les arbres comptés et comparez les volumes selon les paramètres de cubage. Vérifiez le domaine d’emploi du tarif et les mesures manquantes avant de retenir un résultat.
- **Restitution** — Relisez les observations et les hypothèses avec les résultats avant de transmettre un export.

## Les métiers

| Profil | Point de départ | À retrouver au bureau |
| --- | --- | --- |
| Technicien forestier | Dossier de forêt, parcelle ou placette | Inventaire, martelage, observations et diagnostics |
| Conducteur de travaux | Chantier et carnet de suivi | Bois associés et réceptions |

## Essayer GeoSylva

1. Suivez le [guide de compilation et d’installation](docs/developpement/ESSAIS_LOCAUX.md) avec un appareil de test ou un émulateur.
2. Choisissez **Technicien** puis **Continuer hors ligne**. Créez une forêt et une parcelle de démonstration.
3. Enregistrez un relevé, fermez le dossier et rouvrez-le pour consulter la synthèse.

**Avant une sortie sans réseau**, ouvrez la zone et vérifiez les données disponibles en mode avion. Le stockage local des relevés et la disponibilité des fonds de carte sont deux sujets distincts.

## Documentation

[Android 16 et vérification des pages de 16 Ko](docs/developpement/ANDROID_16.md) · [Contrôles avant Google Play](docs/production/CONTROLE_AVANT_PLAY.md)

[État de la livraison 3.1](docs/production/ETAT_LIVRAISON_3_1.json) · [Contrôles automatisés](https://github.com/NeooeN45/GeoSylva/actions/workflows/ci.yml) · [Historique](CHANGELOG.md) · [Contribuer](CONTRIBUTING.md) · [Documentation technique historique](https://github.com/NeooeN45/GeoSylva/blob/3c57225a5331c32af856253a7e8372a03e6e8272/README.md#architecture)

[Confidentialité](PRIVACY_POLICY.md) · [Signaler une vulnérabilité](SECURITY.md) · [Licence propriétaire](LICENSE) · [Usage professionnel et livrables clients](COMMERCIAL_LICENSE.md) · [Crédits](NOTICE)

Pour un retour d’essai, précisez le modèle du téléphone, la version Android, le parcours et le résultat attendu. Gardez les noms de propriétaires, les coordonnées sensibles et les dossiers clients hors des discussions publiques.
