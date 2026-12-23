"""Assemble le fichier de distribution sans clé, jeton ni dossier utilisateur."""

from __future__ import annotations

import hashlib
import sqlite3
from pathlib import Path

import orjson
from paquet import DATA, OUT, SCHEMA, ecrire, sha

IGN = "Licence Ouverte / Etalab 2.0"
ONF = "Utilisation libre sous réserve de mentionner la source (a minima le nom du producteur) et la date de sa dernière mise à jour."
HGT = "Crédits Mapzen Terrain Tiles / Skadi, USGS, NOAA, Copernicus selon la source"
SOURCES = {
    "cadastre": (
        "etalab-pci",
        "2026-09-01",
        "Parcelles du PCI · DGFiP, Etalab et communes de l’API Découpage administratif",
        IGN,
        ["cad-parcelles.json.gz", "cad-communes.json.gz", "noms.json"],
    ),
    "public_forests": (
        "onf-public-forest-extents-wfs-2026",
        "2026-12-18",
        "Forêts publiques · ONF, flux Géoplateforme consulté le 18/12/2026",
        IGN,
        ["forets.json"],
    ),
    "onf_parcels": (
        "onf-public-forest-parcels-arcgis-2026",
        "2026-04-28",
        "Parcelles forestières publiques, © ONF Paris, 2026. Mise à jour des données 2026-04-28, fiche modifiée le 11/05/2026.",
        ONF,
        ["onf.json", "onf-ids.json", "onf-meta.json", "onf-item.json"],
    ),
    "vegetation": (
        "ign-bdforet-v2",
        "2019-01-09",
        "Formations végétales · IGN, BD Forêt v2, édition départementale",
        IGN,
        ["BDFORET.7z"],
    ),
    "anciennete": (
        "ign-forets-anciennes",
        "2025-05-01",
        "Forêts anciennes · IGN, comparaison des cartes historiques et des forêts récentes",
        IGN,
        ["FORETS-ANCIENNES.7z"],
    ),
    "ser": (
        "ign-ser",
        "2010-12-01",
        "Sylvoécorégions · IGN, inventaire forestier national",
        IGN,
        ["ser_l93.zip"],
    ),
    "zonages": (
        "patrinat-inpn",
        "2026-12-18",
        "PatriNat et INPN · Natura 2000, ZNIEFF, parcs régionaux, réserves et arrêtés de biotope. Consultation Géoplateforme du 18/12/2026",
        IGN,
        [
            n + ".json"
            for n in ("sic", "zps", "znieff1", "znieff2", "pnr", "apb", "rnn", "rnr")
        ],
    ),
    "lieux": (
        "etalab-lieux-dits",
        "2026-09-01",
        "Lieux-dits du cadastre · DGFiP, Etalab",
        IGN,
        ["cad-lieux_dits.json.gz"],
    ),
    "relief": (
        "mapzen-skadi",
        "2016-04",
        "Relief indicatif · Mapzen Terrain Tiles, Skadi 1″, AWS Open Data. SRTM et GMTED2010, USGS. ETOPO1, NOAA. Le cas échéant, EU-DEM, données Copernicus financées par l’Union européenne.",
        HGT,
        [],
    ),
}
for code, nom in [("porteur", "Porteur"), ("skidder", "Débusqueur")]:
    SOURCES[code] = (
        "ign-accessfor",
        "2025-01-01",
        nom + " · IGN, accessibilité physique des forêts, grille de 5 m",
        IGN,
        ["ACCESSIBILITE-PHYSIQUE-FORETS.7z"],
    )
for key, name in [
    ("routes", "Routes et chemins"),
    ("eau", "Tronçons hydrographiques"),
    ("plans_eau", "Surfaces hydrographiques"),
]:
    SOURCES[key] = (
        "ign-bdtopo",
        "2026-09-15",
        name + " en service · IGN, BD TOPO 3.5",
        IGN,
        ["BDTOPO.7z"],
    )


def canon(x: object) -> str:
    return orjson.dumps(x, option=orjson.OPT_SORT_KEYS).decode()


def assembler() -> None:
    path = OUT / "distribution.tmp"
    assert not path.exists()
    assets = Path(__file__).resolve().parents[2] / "app/src/main/assets/packs"

    def geo(nom: str) -> str:
        features = orjson.loads((assets / (nom + ".geojson")).read_bytes())["features"]
        return canon(
            next(i for i in features if i["id"] == "department:24")["geometry"]
        )

    refs = {
        f: sha(DATA / f)
        for f in sorted({f for src in SOURCES.values() for f in src[4]})
    }
    terrain = orjson.loads((OUT / "sources-relief.json").read_bytes())
    ecrire("acquisitions.json", dict(**refs, **terrain))
    db = sqlite3.connect(path)
    db.executescript("pragma page_size=1024;pragma synchronous=off;" + SCHEMA)
    for i, nom in enumerate(
        [
            "cadastre",
            "onf",
            "vegetation",
            "anciennete",
            "zones",
            "lieux",
            "terrain",
            "engins",
            "routes",
            "eau",
            "plans_eau",
        ]
    ):
        layer = OUT / (nom + ".tmp")
        assert layer.is_file()
        db.execute("attach database ? as src", (str(layer),))
        assert db.execute("select count(*) from src.blocks").fetchone()[0] in range(
            1, 99999
        ), nom
        db.execute(
            "insert into blocks select id+?,layer,x0,y0,x1,y1,n,sz from src.blocks order by id",
            (100000 * i,),
        )
        db.execute(
            "insert into contents select id+?,data from src.contents order by id",
            (100000 * i,),
        )
        db.commit()
        db.execute("detach database src")
    counts = dict(db.execute("select layer,sum(n) from blocks group by layer"))
    assert set(counts) == set(SOURCES)
    layers = []
    for key, (source, date, attr, licence, fichiers) in SOURCES.items():
        loc = {f: refs[f] for f in fichiers} if fichiers else terrain
        q = {"cadastre": 10, "onf_parcels": 14}.get(key, 0)
        layers.append(
            {
                "layer": key,
                "source_id": source,
                "source_edition": date,
                "attribution": attr,
                "licence": licence,
                "feature_count": counts[key],
                "acquisition_sha256": hashlib.sha256(canon(loc).encode()).hexdigest(),
                "quarantined_count": q,
                "coverage": "complete",
            }
        )
    assert (
        counts["cadastre"] == 1862484
        and counts["onf_parcels"] == 421
        and counts["public_forests"] == 36
    )
    assert (
        len(orjson.loads((OUT / "cadastre.json").read_bytes())["rectifications"]) == 10
    )
    assert (
        len(orjson.loads((OUT / "onf_parcels.json").read_bytes())["quarantaine"]) == 14
    )
    m = {
        "pack_id": "fr-department-24",
        "territory_id": "department:24",
        "region_code": "75",
        "name": "Cartographie forestière — Dordogne",
        "version": "24.1",
        "download_path": "/api/v1/packs/fr-department-24/versions/24.1/artifact",
        "content_kind": "forestry_layers",
        "format": "gsie.forestry.sqlite.v3",
        "min_reader_version": 3,
        "feature_count": sum(counts.values()),
        "label_count": 0,
        "layers": layers,
        "quarantined_count": sum(a["quarantined_count"] for a in layers),
    }
    m.update(
        {
            k: layers[0][k]
            for k in ("source_id", "source_edition", "attribution", "licence")
        }
    )
    metadata = {
        "manifest": canon(m),
        "territory_name": "Dordogne",
        "territory_departments": '["24"]',
        "territory_label": geo("departments-labels"),
        "territory_geometry": geo("departments"),
    }
    db.executemany("insert into pack_metadata values(?,?)", metadata.items())
    db.commit()
    assert db.execute("pragma integrity_check").fetchall() == [("ok",)]
    db.close()
    print(path.stat().st_size, counts, flush=True)
    assert path.stat().st_size <= 512 * 1024**2
    target = OUT / "Dordogne-24.pack"
    path.rename(target)
    digest = sha(target)
    ecrire(
        "catalogue.json", dict(m, archive_bytes=target.stat().st_size, sha256=digest)
    )
    (OUT / "complet.ok").write_text(digest)


if __name__ == "__main__":
    assembler()
