"""Fournit et vérifie l'inventaire public à archiver côté serveur avec toute édition."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
from urllib.request import Request, urlopen

BASE = "https://data.geopf.fr"
SERVICE = "https://services1.arcgis.com/Y4HgaQpzkE7kenlE/arcgis/rest/services/Parcelles_foresti%C3%A8res_publiques_de_France_m%C3%A9tropolitaine/FeatureServer/11"
IGN = [
    "BDFORET_2-0__SHP_LAMB93_D024_2019-01-09",
    "FORETS-ANCIENNES_1-0__GPKG_LAMB93_D024_2025-05-01",
    "ACCESSIBILITE-PHYSIQUE-FORETS_1-0__GPKG_LAMB93_D024_2025-01-01",
    "BDTOPO_3-5_TOUSTHEMES_SHP_LAMB93_D024_2026-09-15",
]
WFS = {
    "forets": "ONF.FORETS_PUBLIQUES:ONF_FORETS_PUBLIQUES",
    **{
        k: "patrinat_" + k + ":" + k
        for k in ("sic", "zps", "znieff1", "znieff2", "pnr", "apb", "rnn", "rnr")
    },
}
URLS = {
    **{
        "cad-"
        + n
        + ".json.gz": f"https://cadastre.data.gouv.fr/data/etalab-cadastre/2026-09-01/geojson/departements/24/cadastre-24-{n}.json.gz"
        for n in ("parcelles", "lieux_dits", "communes", "sections")
    },
    **{
        f"{name.split('_')[0]}.7z": f"{BASE}/telechargement/download/{name.split('_')[0]}/{name}/{name}.7z"
        for name in IGN
    },
    **{
        k
        + ".json": f"{BASE}/wfs/ows?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES={n}&SRSNAME=CRS:84&BBOX=-0.06,44.55,1.46,45.73,CRS:84&COUNT=5000&OUTPUTFORMAT=application%2Fjson"
        for k, n in WFS.items()
    },
    "ser_l93.zip": "https://inventaire-forestier.ign.fr/IMG/zip/ser_l93.zip",
    "sylvoecoregions.xml": "https://inventaire-forestier.ign.fr/IMG/xml/sylvoecoregions.xml",
    "noms.json": "https://geo.api.gouv.fr/departements/24/communes?fields=nom,code&format=json",
    "onf-meta.json": SERVICE + "?f=json",
    "onf-ids.json": SERVICE
    + "/query?where=cinse_dep%3D%2724%27&returnIdsOnly=true&f=json",
    "onf.json": SERVICE
    + "/query?where=cinse_dep%3D%2724%27&outFields=*&orderByFields=objectid&outSR=4326&returnGeometry=true&f=geojson",
    "onf-item.json": "https://www.arcgis.com/sharing/rest/content/items/77bd46b5d7684d588eb8dc25f55ceb33?f=json",
}


def inventory(root: Path, fetch: bool) -> dict:
    result = {}
    for name, url in URLS.items():
        dest = root / name
        if not dest.exists() and fetch:
            partial = dest.with_suffix(dest.suffix + ".part")
            start = partial.stat().st_size if partial.is_file() else 0
            req = Request(url, headers={"Range": f"bytes={start}-"} if start else {})
            with urlopen(req, timeout=140) as response:
                if not response.url.startswith("https://"):
                    raise ValueError(url)
                if start and (
                    response.status != 206
                    or not response.headers.get("Content-Range", "").startswith(
                        f"bytes {start}-"
                    )
                ):
                    raise ValueError("Reprise non confirmée pour " + name)
                with partial.open("ab" if start else "xb") as f:
                    while data := response.read(262144):
                        f.write(data)
                size = response.headers.get("Content-Length")
                if size is not None and partial.stat().st_size != int(size) + start:
                    raise ValueError("Fichier incomplet")
            partial.rename(dest)
        with dest.open("rb") as f:
            result[name] = {
                "url": url,
                "octets": dest.stat().st_size,
                "sha256": hashlib.file_digest(f, "sha256").hexdigest(),
            }
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("dossier", type=Path)
    parser.add_argument("inventaire", type=Path)
    parser.add_argument("--telecharger", action="store_true")
    args = parser.parse_args()
    args.dossier.mkdir(exist_ok=True, parents=True)
    obj = inventory(args.dossier, args.telecharger)
    with args.inventaire.open("x", encoding="utf8") as file:
        json.dump(obj, file, ensure_ascii=False, indent=2, sort_keys=True)
