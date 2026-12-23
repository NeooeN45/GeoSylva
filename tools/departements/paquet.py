"""Production hors ligne du pack de Dordogne. Aucun identifiant d'utilisateur."""

from __future__ import annotations

import gzip
import hashlib
import math
import os
import sqlite3
import struct
import sys
import zlib
from collections import Counter
from collections.abc import Iterator
from pathlib import Path

import orjson
import shapely as sh

DATA = Path(os.environ.get("D24_SOURCE", "sources"))
OUT = Path(os.environ.get("D24_OUT", "sortie"))
SCHEMA = """
PRAGMA application_id=0x47534631;
PRAGMA user_version=3;
CREATE TABLE pack_metadata(key TEXT PRIMARY KEY NOT NULL,value TEXT NOT NULL);
CREATE TABLE blocks(id INTEGER PRIMARY KEY,layer TEXT NOT NULL,x0 REAL NOT NULL,y0 REAL NOT NULL,x1 REAL NOT NULL,y1 REAL NOT NULL,n INTEGER NOT NULL,sz INTEGER NOT NULL);
CREATE TABLE contents(id INTEGER PRIMARY KEY,data BLOB NOT NULL);
CREATE INDEX block_layer ON blocks(layer,x0);
"""
RECORD = struct.Struct(">4iII")
E7 = 10_000_000
U16 = struct.Struct(">H")
XY = struct.Struct(">ii")
DELTA = struct.Struct(">hh")
HORS = U16.pack(32768)
MAX_BLOC = 990_000


def sha(f: Path) -> str:
    with f.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def encoder(polys: list) -> bytes:
    """Anneaux en degrés × 10⁷, premier sommet absolu, écarts signés ensuite."""
    buf = bytearray(U16.pack(len(polys)))
    for poly in polys:
        buf.extend(U16.pack(len(poly)))
        for ring in poly:
            buf.extend(U16.pack(len(ring)))
            a, b = ring[0]
            x, y = round(a * E7), round(b * E7)
            buf.extend(XY.pack(x, y))
            for a, b in ring[1:]:
                u, v = round(a * E7), round(b * E7)
                dx, dy = u - x, v - y
                if -32767 <= dx < 32768 and -32768 <= dy < 32768:
                    buf.extend(DELTA.pack(dx, dy))
                else:
                    buf.extend(HORS)
                    buf.extend(XY.pack(u, v))
                x, y = u, v
    return bytes(buf)


def decoder(data: bytes) -> list:
    pos = 0

    def lire(fmt: struct.Struct) -> tuple:
        nonlocal pos
        value = fmt.unpack_from(data, pos)
        pos += fmt.size
        return value

    polys = []
    for _ in range(lire(U16)[0]):
        poly = []
        for _ in range(lire(U16)[0]):
            n = lire(U16)[0]
            x, y = lire(XY)
            ring = [[x / E7, y / E7]]
            for _ in range(n - 1):
                dx, dy = lire(DELTA)
                if dx == -32768:
                    pos -= 2
                    x, y = lire(XY)
                else:
                    x += dx
                    y += dy
                ring.append([x / E7, y / E7])
            if not (4 <= n and ring[0] == ring[-1]):
                raise ValueError("Anneau ouvert")
            poly.append(ring)
        polys.append(poly)
    if pos != len(data):
        raise ValueError("Octets résiduels")
    return polys


def records(data: bytes) -> Iterator[tuple]:
    pos = 0
    while pos < len(data):
        *b, l, m = RECORD.unpack_from(data, pos)
        pos += RECORD.size
        if pos + l + m > len(data):
            raise ValueError("Bloc tronqué")
        yield b, data[pos : pos + l], data[pos + l : pos + l + m]
        pos += l + m


class Blocs:
    def __init__(self, db: sqlite3.Connection, layer: str):
        self.db = db
        self.layer = layer
        self.buf = bytearray()
        self.n = 0
        self.raw = 0
        self.count = 0
        self.storage = 0
        self.scale = (
            E7 if layer in ("cadastre", "public_forests", "onf_parcels") else 100
        )

    def add(self, b: tuple, attr: bytes, geom: bytes) -> None:
        if len(attr) + len(geom) + RECORD.size > MAX_BLOC:
            raise ValueError((self.layer, len(geom), attr[:80]))
        if (
            len(self.buf) + len(attr) + len(geom) + RECORD.size > MAX_BLOC
            or self.n == 256
        ):
            self.flush()
        if self.n == 0:
            self.b = b
        else:
            self.b = (
                min(self.b[0], b[0]),
                min(self.b[1], b[1]),
                max(self.b[2], b[2]),
                max(self.b[3], b[3]),
            )
        self.buf.extend(
            RECORD.pack(
                math.floor(b[0] * self.scale),
                math.floor(b[1] * self.scale),
                math.ceil(b[2] * self.scale),
                math.ceil(b[3] * self.scale),
                len(attr),
                len(geom),
            )
        )
        self.buf.extend(attr)
        self.buf.extend(geom)
        self.n += 1

    def flush(self) -> None:
        if not self.n:
            return
        self.emit(self.b, self.n, self.buf)
        self.buf.clear()
        self.n = 0

    def emit(self, b: tuple, n: int, buf: bytes | bytearray) -> None:
        idx = self.db.execute(
            "insert into blocks values(NULL,?,?,?,?,?,?,?)",
            (self.layer, *b, n, len(buf)),
        ).lastrowid
        z = zlib.compress(buf, 6)
        self.db.execute("insert into contents values(?,?)", (idx, z))
        self.raw += len(buf)
        self.storage += len(z)
        self.count += n


def flux(nom: str) -> Iterator[dict]:
    with gzip.open(DATA / f"cad-{nom}.json.gz") as f:
        assert next(f).strip() == b'{"type":"FeatureCollection","features":['
        fin = False
        for line in f:
            if line.endswith(b"]}"):
                yield orjson.loads(line[:-2])
                fin = True
                continue
            if line.strip() == b"]}":
                fin = True
                continue
            if line.strip():
                assert not fin
                yield orjson.loads(line.strip().rstrip(b","))
        assert fin


def ecrire(nom: str, obj: object) -> None:
    (OUT / nom).write_bytes(
        orjson.dumps(obj, option=orjson.OPT_INDENT_2 | orjson.OPT_SORT_KEYS)
    )


def cadastre() -> None:
    """Lecture en flux, qualification GEOS et index par carrés de 0,02 degré."""
    names = {
        f["code"]: f["nom"] for f in orjson.loads((DATA / "noms.json").read_bytes())
    }
    assert len(names) == 503 and set(names) == {f["id"] for f in flux("communes")}
    db = sqlite3.connect(OUT / "cadastre.tmp")
    db.executescript(SCHEMA)
    db.execute("pragma synchronous=OFF")
    groups = {}
    ids = set()
    counts = Counter()
    warnings = Counter()
    repairs = []
    maxverts = 0
    maxring = 0
    batch = []

    def add() -> None:
        nonlocal maxverts, maxring
        geometries = sh.from_geojson(
            [orjson.dumps(f["geometry"]) for f in batch], on_invalid="raise"
        )
        valid = sh.is_valid(geometries)
        bounds = sh.bounds(geometries).tolist()
        nv = sh.get_num_coordinates(geometries)
        maxverts = max(maxverts, int(nv.max()))
        for i, f in enumerate(batch):
            p = f["properties"]
            code = p["commune"]
            ident = f["id"]
            if code not in names or ident != p["id"] or not ident.startswith(code):
                raise ValueError(p)
            if ident in ids:
                raise ValueError(("Doublon", p))
            ids.add(ident)
            g = f["geometry"]
            if not valid[i]:
                corrected = sh.make_valid(geometries[i])
                pieces = [
                    a
                    for a in sh.get_parts(corrected)
                    if a.geom_type in ("Polygon", "MultiPolygon")
                ]
                if not pieces:
                    raise ValueError(("Sans surface", ident))
                fixed = sh.union_all(pieces)
                g = orjson.loads(sh.to_geojson(fixed))
                repairs.append([ident, sh.is_valid_reason(geometries[i])])
            assert g["type"] in ("Polygon", "MultiPolygon")
            polys = (
                g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]
            )
            maxring = max(maxring, max(len(r) for pp in polys for r in pp))
            b = bounds[i]
            key = (math.floor(25 * (b[0] + b[2])), math.floor(25 * (b[1] + b[3])))
            if key not in groups:
                groups[key] = Blocs(db, "cadastre")
            tab = groups[key]
            attr = orjson.dumps(
                {
                    "idu": ident,
                    "code_insee": code,
                    "code_dep": "24",
                    "nom_com": names[code],
                    "section": ident[8:10],
                    "numero": ident[-4:],
                    "contenance": p.get("contenance"),
                    "arpente": p.get("arpente"),
                    "prefixe": p["prefixe"],
                    "repare": not bool(valid[i]),
                }
            )
            data = encoder(polys)
            if i == 0 and valid[i]:
                assert decoder(data) == polys
            tab.add(tuple(b), attr, data)
            if not valid[i] or nv[i] > 3999:
                warnings["a_controler"] += 1
            counts[code] += 1
        batch.clear()

    for i, f in enumerate(flux("parcelles"), 1):
        batch.append(f)
        if len(batch) == 4096:
            add()
            if i % 131072 == 0:
                db.commit()
                print(
                    i,
                    len(counts),
                    len(repairs),
                    sum(b.storage for b in groups.values()),
                    flush=True,
                )
    if batch:
        add()
    for group in groups.values():
        group.flush()
    db.commit()
    assert set(counts) == set(names)
    assert sum(counts.values()) == sum(b.count for b in groups.values()) == len(ids)
    summary = {
        "total": sum(counts.values()),
        "communes": counts,
        "rectifications": repairs,
        "max_sommets": maxverts,
        "max_anneau": maxring,
        "controle": warnings,
        "source_sha256": sha(DATA / "cad-parcelles.json.gz"),
    }
    print("Cadastre", summary["total"], len(counts), len(repairs), maxverts, maxring)
    ecrire("cadastre.json", summary)
    db.close()


if __name__ == "__main__" and sys.argv[1] == "cadastre":
    cadastre()
