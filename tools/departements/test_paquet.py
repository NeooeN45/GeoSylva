"""Contrôles sur fichiers publics et sur les blocs réellement livrés."""

import gzip
import json
import os
import sqlite3
import struct
import zlib
from pathlib import Path

import paquet as p
import pytest


@pytest.mark.parametrize(
    "polys",
    [
        [[[[0.0, 45.0], [-0.0012345, 45.0], [0.0012345, 45.1], [0.0, 45.0]]]],
        [
            [
                [[1.0, 45.0], [1.1, 45.0], [1.1, 45.1], [1.0, 45.0]],
                [[1.04, 45.01], [1.05, 45.01], [1.05, 45.02], [1.04, 45.01]],
            ],
            [[[1.15, 45.0], [1.30, 45.0], [1.30, 45.1], [1.15, 45.0]]],
        ],
    ],
)
def test_geometrie_cadastrale_sans_perte(polys):
    assert p.decoder(p.encoder(polys)) == polys


def test_troncature():
    with pytest.raises((ValueError, IndexError, struct.error)):
        p.decoder(b"\x00\x01\x00\x01\x00\x05")


def test_bloc_spatial(tmp_path):
    with sqlite3.connect(tmp_path / "test.db") as db:
        db.executescript(p.SCHEMA)
        writer = p.Blocs(db, "forets")
        writer.add((0.0, 42.0, 1.0, 44.0), b"nom", b"forme")
        writer.add((1.0, 43.0, 2.0, 45.0), b"X", b"abc")
        writer.flush()
        r = db.execute(
            "SELECT x0,y0,x1,y1,n,data FROM blocks JOIN contents USING(id)"
        ).fetchone()
        assert r[:5] == (0.0, 42.0, 2.0, 45.0, 2)
        assert [row[1:] for row in p.records(zlib.decompress(r[5]))] == [
            (b"nom", b"forme"),
            (b"X", b"abc"),
        ]


def test_inventaire_integral():
    if not os.getenv("CONTROLE_24"):
        pytest.skip("Banc départemental externe")
    f = Path(os.environ["CONTROLE_24"])
    with sqlite3.connect(f.as_uri() + "?mode=ro", uri=True) as db:
        assert db.execute("pragma integrity_check").fetchall() == [("ok",)]
        man = json.loads(
            db.execute(
                "select value from pack_metadata where key='manifest'"
            ).fetchone()[0]
        )
        assert (
            man["territory_id"] == "department:24" and f.stat().st_size <= 512 * 1024**2
        )
        for couche in man["layers"]:
            (n,) = db.execute(
                "select sum(n) from blocks where layer=?", (couche["layer"],)
            ).fetchone()
            assert n == couche["feature_count"]
        assert (
            db.execute(
                "select count(*) from blocks left join contents using(id) where data is null"
            ).fetchone()[0]
            == 0
        )
        assert (
            db.execute("select count(*) from blocks where layer='cadastre'").fetchone()[
                0
            ]
            > 500
        )
        with gzip.open(p.DATA / "cad-parcelles.json.gz") as fic:
            assert (
                sum(1 for line in fic if line.startswith(b'{"type":"Feature"'))
                == man["layers"][0]["feature_count"]
            )
