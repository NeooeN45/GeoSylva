"""Relit l’intégralité du livrable et confronte les effectifs au PCI indépendant."""

from __future__ import annotations

import base64
import hashlib
import sqlite3
import zlib
from collections import Counter

import orjson
import shapely
from cryptography.hazmat.primitives.serialization import load_der_public_key
from paquet import OUT, decoder, ecrire, records, sha


def check() -> None:
    cert = orjson.loads((OUT / "manifeste-signe.json").read_bytes())
    der = base64.b64decode((OUT / "public.b64").read_bytes())
    assert cert["key_id"] == hashlib.sha256(der).hexdigest()
    load_der_public_key(der).verify(
        base64.b64decode(cert["signature_base64"]), cert["manifest_json"].encode()
    )
    m = orjson.loads(cert["manifest_json"])
    file = OUT / "Dordogne-24.pack"
    assert sha(file) == m["sha256"] and file.stat().st_size == m["archive_bytes"]
    annual = orjson.loads((OUT / "reference" / "cadastre.json").read_bytes())[
        "communes"
    ]
    db = sqlite3.connect(file.as_uri() + "?mode=ro", uri=True)
    by_dept = Counter()
    counts = Counter()
    exclusions = Counter()
    ids = set()
    samples = {}
    maxbloc = 0
    nblock = 0
    for layer, n, sz, x0, y0, x1, y1, compressed in db.execute(
        "select layer,n,sz,x0,y0,x1,y1,data from blocks join contents using(id) order by id"
    ):
        nblock += 1
        assert 0 < sz <= 990000 and 0 < len(compressed) <= 1000000
        data = zlib.decompress(compressed)
        assert sz == len(data)
        maxbloc = max(sz, maxbloc)
        if layer in ("relief", "porteur", "skidder"):
            assert n == 1 and sz == (131072 if layer == "relief" else 65536)
            assert x0 % 256 == y0 % 256 == 0 and x1 - x0 == y1 - y0 == 255
            if layer != "relief":
                assert max(data) <= 8
            counts[layer] += 1
            continue
        count = 0
        for b, props, geom in records(data):
            scale = (
                1e7 if layer in ("cadastre", "public_forests", "onf_parcels") else 100
            )
            assert (
                -1.001 <= b[0] - x0 * scale
                and -1.001 <= b[1] - y0 * scale
                and b[2] - x1 * scale <= 1.001
                and b[3] - y1 * scale <= 1.001
            )
            assert (
                b[0] <= b[2]
                and b[1] <= b[3]
                and 0 < len(props) <= 65536
                and len(geom) > 0
            )
            info = orjson.loads(props)
            if layer == "cadastre":
                ref = info["idu"]
                assert (
                    ref not in ids
                    and ref.startswith("24")
                    and info["code_insee"] == ref[:5]
                )
                ids.add(ref)
                by_dept[ref[:5]] += 1
                decoder(geom)
                if info["repare"]:
                    exclusions[layer] += 1
                if ref[:5] not in samples and not info["repare"]:
                    samples[ref[:5]] = (ref, info["nom_com"], b)
            elif layer in ("public_forests", "onf_parcels"):
                assert info["cinse_dep"] == "24"
                g = shapely.from_geojson(geom)
                if info.get("quarantaine"):
                    exclusions[layer] += 1
                    assert not g.is_valid
                else:
                    assert g.is_valid
            else:
                assert isinstance(info, str) and 1 <= len(info) <= 512
                assert not shapely.from_wkb(geom).is_empty
            count += 1
        assert n == count
        counts[layer] += count
        if nblock % 5000 == 0:
            print(nblock, counts, flush=True)
    assert counts == {c["layer"]: c["feature_count"] for c in m["layers"]}
    assert exclusions == Counter(
        {c["layer"]: c["quarantined_count"] for c in m["layers"]}
    )
    assert by_dept == annual and len(samples) == 503
    ecrire(
        "validation-blocs.json",
        {
            "empreinte": m["sha256"],
            "communes": len(samples),
            "comptes": counts,
            "exclusions": exclusions,
            "blocs": nblock,
            "max_bloc": maxbloc,
            "octets": file.stat().st_size,
        },
    )
    ecrire("temoins.json", samples)
    print("Toutes les couches et les 503 décomptes sont conformes.")


if __name__ == "__main__":
    check()
