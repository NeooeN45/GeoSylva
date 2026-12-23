"""Couches thématiques publiques en Lambert-93. On conserve les sources avant découpage."""

from __future__ import annotations

import math
import sqlite3
import sys

import numpy as np
import orjson
import pyogrio
import shapely as s
from paquet import DATA, OUT, SCHEMA, Blocs, ecrire, flux
from pyproj import Transformer

PROJ = Transformer.from_crs(4326, 2154, always_xy=True).transform


def lire(nom: str) -> dict:
    return orjson.loads((DATA / (nom + ".json")).read_bytes())


def onf(db: sqlite3.Connection) -> None:
    ids = set(lire("onf-ids")["objectIds"])
    forest = lire("forets")
    assert (
        len(forest["features"]) == forest["numberMatched"] == forest["numberReturned"]
    )
    arbres = [i for i in forest["features"] if i["properties"]["cinse_dep"] == "24"]
    parts = lire("onf")["features"]
    assert (
        len(ids) == len(parts) == 421
        and {f["properties"]["objectid"] for f in parts} == ids
    )
    assert {f["properties"]["iidtn_frt"] for f in parts}.issubset(
        {f["properties"]["iidtn_frt"] for f in arbres}
    )
    for key, entities in [("public_forests", arbres), ("onf_parcels", parts)]:
        names = set()
        quarantine = []
        b = Blocs(db, key)
        for f in entities:
            props = f["properties"]
            ident = props["iidtn_frt"]
            if key == "onf_parcels":
                ident += ":" + props["ccod_prf"]
            if ident in names:
                ident += ":" + str(props["objectid"])
            assert ident not in names and props["cinse_dep"] == "24"
            names.add(ident)
            geom = s.from_geojson(orjson.dumps(f["geometry"]))
            if not geom.is_valid:
                quarantine.append([ident, props["objectid"], s.is_valid_reason(geom)])
                props["quarantaine"] = True
            props["reference"] = ident
            b.add(geom.bounds, orjson.dumps(props), orjson.dumps(f["geometry"]))
        b.flush()
        db.commit()
        print(key, b.count, len(quarantine), flush=True)
        ecrire(key + ".json", {"objets": b.count, "quarantaine": quarantine})


def decouper(g, taille: int):
    x, y, u, v = g.bounds
    if u - x < taille and v - y < taille:
        yield g
        return
    for i in range(math.floor(x / taille), math.ceil(u / taille)):
        for j in range(math.floor(y / taille), math.ceil(v / taille)):
            part = s.clip_by_rect(
                g, i * taille, j * taille, (i + 1) * taille, (j + 1) * taille
            )
            if not part.is_empty and part.area > 0:
                yield part


def echantillons(
    db: sqlite3.Connection,
    key: str,
    geoms,
    labels,
    taille: int = 4000,
    ligne: bool = False,
) -> None:
    # Une seule entrée par fragment spatial. WKB 2D et regroupement par kilomètre.
    geoms = s.force_2d(geoms)
    bad = ~s.is_valid(geoms)
    if bad.any():
        geoms[bad] = s.make_valid(geoms[bad])
    b = Blocs(db, key)
    groups = {}
    count = 0
    kept = 0

    def dump(rows: list) -> None:
        for bounds, attr, geom in rows:
            b.add(bounds, attr, geom)
        b.flush()

    for i, (g, label) in enumerate(zip(geoms, labels, strict=True)):
        if g is None or g.is_empty:
            continue
        count += 1
        attr = orjson.dumps(str(label))
        pieces = [g] if ligne else decouper(g, taille)
        used = False
        for part in pieces:
            if not part.is_valid:
                part = s.make_valid(part)
            # Une précision centimétrique pour le stockage des cartes thématiques.
            p = s.set_precision(part, 0.01)
            if p.is_empty:
                continue
            if not ligne and p.area <= 0:
                continue
            if p.geom_type == "GeometryCollection":
                if not ligne:
                    p = s.union_all([a for a in s.get_parts(p) if a.area > 0])
                if p.is_empty:
                    continue
            x, y, u, v = p.bounds
            index = (int((x + u) / 4000), int((y + v) / 4000))
            recs = groups.setdefault(index, [])
            wkb = s.to_wkb(p, output_dimension=2)
            if len(wkb) > 950000:
                raise ValueError((key, label, len(wkb)))
            recs.append(((x, y, u, v), attr, wkb))
            used = True
            if len(recs) >= 200:
                dump(recs)
                recs.clear()
        if used:
            kept += 1
    for k in sorted(groups):
        dump(groups[k])
    db.commit()
    print(key, count, kept, b.count, b.storage, flush=True)
    ecrire(
        "couche-" + key + ".json",
        {
            "objets": count,
            "conserves": kept,
            "fragments": b.count,
            "invalides_corriges": int(bad.sum()),
            "octets": b.storage,
        },
    )


def limites():
    geom = pyogrio.raw.read(
        next((DATA / "extraits").rglob("foret_ancienne*.gpkg")),
        layer="foret_ancienne_24 — limite_dep_24",
    )[2][0]
    return s.from_wkb(geom)


def zones(db: sqlite3.Connection) -> None:
    limit = limites()
    s.prepare(limit)
    items = []
    for file, title in [
        ("sic", "Natura 2000 · Habitats"),
        ("zps", "Natura 2000 · Oiseaux"),
        ("znieff1", "ZNIEFF I"),
        ("znieff2", "ZNIEFF II"),
        ("pnr", "PNR"),
        ("rnn", "RNN"),
        ("rnr", "RNR"),
        ("apb", "Arrêté de biotope"),
    ]:
        q = lire(file)
        assert q["numberMatched"] == q["numberReturned"] == len(q["features"])
        n = 0
        for ft in q["features"]:
            p = ft["properties"]
            geo = s.transform(
                s.from_geojson(orjson.dumps(ft["geometry"])), PROJ, interleaved=False
            )
            if not s.intersects(limit, geo):
                continue
            if not geo.is_valid:
                geo = s.make_valid(geo)
            a = s.intersection(geo, limit)
            if a.area <= 0:
                continue
            items.append((a, f"{title} · {p['nom_site']} · {p['id_mnhn']}"))
            n += 1
        print(file, n, flush=True)
    echantillons(
        db, "zonages", np.array([a for a, _ in items]), [b for _, b in items], 8000
    )
    _, _, geom, cols = pyogrio.raw.read(DATA / "ser_l93.zip", bbox=limit.bounds)
    ser = [
        (s.intersection(s.make_valid(s.from_wkb(g)), limit), a + " · " + b)
        for g, a, b in zip(geom, *cols, strict=True)
    ]
    echantillons(db, "ser", np.array([a for a, b in ser]), [b for a, b in ser], 8000)
    print([b for a, b in ser if a.area > 0])


def produit(db: sqlite3.Connection, key: str) -> None:
    if key == "lieux":
        pp = list(flux("lieux_dits"))
        g = s.transform(
            s.from_geojson([orjson.dumps(f["geometry"]) for f in pp]),
            PROJ,
            interleaved=False,
        )
        echantillons(
            db, key, g, [p["properties"].get("nom") or "Non nommé" for p in pp]
        )
        return
    nom, layer, field = {
        "vegetation": ("FORMATION_VEGETALE.shp", None, "TFV"),
        "anciennete": ("foret_ancienne_24.gpkg", "foret_ancienne_24", "Nature"),
        "routes": ("TRONCON_DE_ROUTE.shp", None, "NATURE"),
        "eau": ("TRONCON_HYDROGRAPHIQUE.shp", None, "NATURE"),
        "plans_eau": ("SURFACE_HYDROGRAPHIQUE.shp", None, "NATURE"),
    }[key]
    path = next((DATA / "extraits").rglob(nom))
    cols = [field]
    if key in ["routes", "eau", "plans_eau"]:
        cols += ["ETAT"]
    if key in ["routes", "eau"]:
        cols += ["FICTIF"]
    if key == "routes":
        cols += ["PRIVE", "LARGEUR", "ACCES_VL"]
    meta, _, wg, values = pyogrio.raw.read(path, layer=layer, columns=cols)
    assert meta["crs"] == "EPSG:2154"
    data = dict(zip(meta["fields"], values, strict=True))
    labels = data[field]
    if key in ["routes", "eau", "plans_eau"]:
        ok = data["ETAT"] == "En service"
        if "FICTIF" in data:
            ok &= data["FICTIF"] == "Non"
        print(key, "source", len(ok), "réel en service", int(ok.sum()), flush=True)
        wg = wg[ok]
        if key == "routes":

            def decrire(i: int) -> str:
                label = str(labels[i])
                if data["PRIVE"][i] == "Oui":
                    label += " · privé"
                if data["ACCES_VL"][i] not in ("Libre", None, "Sans objet", "NC", "NR"):
                    label += " · " + str(data["ACCES_VL"][i])
                if data["LARGEUR"][i] > 0:
                    label += (
                        " · " + str(float(data["LARGEUR"][i])).replace(".", ",") + " m"
                    )
                return label

            labels = [decrire(i) for i in np.flatnonzero(ok)]
        else:
            labels = labels[ok]
    if key == "anciennete":
        labels = np.array([str(q).replace("foret", "Forêt") for q in labels])
    echantillons(db, key, s.from_wkb(wg), labels, ligne=key in ("routes", "eau"))


if __name__ == "__main__":
    for key in sys.argv[1:]:
        with sqlite3.connect(OUT / (key + ".tmp")) as db:
            db.executescript(SCHEMA)
            if key == "onf":
                onf(db)
            elif key == "zones":
                zones(db)
            else:
                produit(db, key)
