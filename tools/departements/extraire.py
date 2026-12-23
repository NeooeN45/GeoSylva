"""Extraction ciblée des archives départementales IGN, sans exécutable ni chemin externe."""

import os
import sys
from pathlib import Path

import py7zr
import pyogrio

root = Path(os.environ["D24_SOURCE"])
for src in sys.argv[1:]:
    with py7zr.SevenZipFile(root / (src + ".7z")) as file:
        paths = []
        for entry in file.list():
            p = Path(entry.filename)
            if p.suffix.lower() not in (
                ".gpkg",
                ".shp",
                ".dbf",
                ".prj",
                ".cpg",
                ".shx",
            ):
                continue
            if src == "BDTOPO" and p.stem.upper() not in (
                "TRONCON_DE_ROUTE",
                "TRONCON_HYDROGRAPHIQUE",
                "SURFACE_HYDROGRAPHIQUE",
                "COURS_D_EAU",
                "POINT_D_EAU",
                "ZONE_DE_VEGETATION",
            ):
                continue
            assert not p.is_absolute() and ".." not in p.parts and not entry.is_symlink
            paths.append(entry.filename)
        file.extract(path=root / "extraits", targets=paths)
        for n in paths:
            p = root / "extraits" / n
            if p.suffix.lower() not in (".gpkg", ".shp"):
                continue
            for layer, typ in pyogrio.list_layers(p):
                if typ is None:
                    continue
                meta = pyogrio.read_info(p, layer=layer)
                print(
                    p.name,
                    layer,
                    meta["features"],
                    meta["crs"],
                    list(map(str, meta["fields"])),
                    flush=True,
                )
                _, _, _, data = pyogrio.raw.read(
                    p, layer=layer, max_features=1, read_geometry=False
                )
                print([str(a[0])[:90] for a in data], flush=True)
