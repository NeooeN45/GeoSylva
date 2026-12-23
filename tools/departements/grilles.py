"""Mise en blocs des nœuds HGT à une seconde et des classes IGN de débardage."""

import sqlite3
import sys

import numpy as np
from paquet import DATA, OUT, SCHEMA, Blocs, ecrire, sha


def terrain(db: sqlite3.Connection) -> None:
    # Origine Greenwich / équateur. Une seule copie par ligne ou colonne commune.
    t = np.zeros((7201, 10801), dtype=">i2")
    h = OUT / "relief" / "hgt"
    for i, lat in enumerate([44, 45]):
        for j, lon in enumerate(["W001", "E000", "E001"]):
            z = np.fromfile(h / f"N{lat}{lon}.hgt", dtype=">i2").reshape((3601, 3601))[
                ::-1
            ]
            y, x = i * 3600, j * 3600
            if i:
                assert np.array_equal(t[y, x : x + 3601], z[0, :])
            if j:
                assert np.array_equal(t[y : y + 3601, x], z[:, 0])
            t[y : y + 3601, x : x + 3601] = z
    b = Blocs(db, "relief")
    for y in range(160256, 164864, 256):
        for x in range(-256, 5376, 256):
            row = t[y - 44 * 3600 : y - 44 * 3600 + 256, x + 3600 : x + 3600 + 256]
            assert row.shape == (256, 256)
            b.emit((x, y, x + 255, y + 255), 1, row.tobytes())
    db.commit()
    print(b.layer, b.count, b.storage)
    ecrire("sources-relief.json", {p.name: sha(p) for p in h.glob("*.hgt")})


def engins(db: sqlite3.Connection) -> None:
    import pyogrio
    import rasterio.features as rf
    import shapely as sh
    from affine import Affine

    f = next((DATA / "extraits").rglob("Accessfor*.gpkg"))
    # Fenêtre en coordonnées entières de cellules IGN à 5 mètres. Les deux machines partagent une grille.
    for layer, key, n in [
        ("Porteur", "porteur", 697978),
        ("Skidder", "skidder", 375308),
    ]:
        assert pyogrio.read_info(f, layer=layer)["features"] == n
        b = Blocs(db, key)
        hist = np.zeros(9, dtype=np.int64)
        xmin, xmax = 91904, 115712
        for y in range(1277440, 1304320, 1024):
            _, _, wkbs, vals = pyogrio.raw.read(
                f,
                layer=layer,
                bbox=(
                    xmin * 5 - 2.5,
                    y * 5 - 2.5,
                    xmax * 5 + 2.5,
                    (y + 1024) * 5 + 2.5,
                ),
                columns=["Class"],
            )
            if not len(wkbs):
                continue
            gg = sh.from_wkb(wkbs)
            assert np.min(vals[0]) >= 1 and np.max(vals[0]) <= 8
            xy = sh.get_coordinates(gg)
            assert np.max(np.abs((xy + 2.5) % 5)) == 0
            a = rf.rasterize(
                zip(gg, vals[0].tolist()),
                out_shape=(1024, xmax - xmin),
                transform=Affine(5, 0, xmin * 5 - 2.5, 0, 5, y * 5 - 2.5),
                dtype="uint8",
            )
            for dy in range(0, 1024, 256):
                for i in range(0, xmax - xmin, 256):
                    sub = a[dy : dy + 256, i : i + 256]
                    if not sub.any():
                        continue
                    assert sub.shape == (256, 256)
                    hist += np.bincount(sub.reshape(-1), minlength=9)
                    x = xmin + i
                    b.emit((x, y + dy, x + 255, y + dy + 255), 1, sub.tobytes())
            print(layer, y, b.count, b.storage, flush=True)
        assert np.all(hist[1:] > 0)
        ecrire(key + ".json", {"classes": [int(x) for x in hist[1:]], "polygones": n})
        db.commit()


if __name__ == "__main__":
    phase = sys.argv[1]
    with sqlite3.connect(OUT / (phase + ".tmp")) as db:
        db.executescript(SCHEMA)
        if phase == "terrain":
            terrain(db)
        elif phase == "engins":
            engins(db)
