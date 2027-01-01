"""Cas synthétiques en mémoire pour le contrôle Android 16 Ko."""

import io
import struct
import unittest
import zipfile
from contextlib import redirect_stdout
from unittest.mock import patch

from verifier_pages_android import main


ARM = "lib/arm64-v8a/libcamera.so"
X86 = "lib/x86_64/libsqlcipher.so"


def elf(*alignements, machine=183, adresse=0, type_segment=1):
    identification = b"\x7fELF\x02\x01\x01"
    entete = struct.pack(
        "<16sHHIQQQIHHHHHH", identification, 3, machine, 1, 0, 64, 0, 0,
        64, 56, len(alignements), 0, 0, 0,
    )
    return entete + b"".join(
        struct.pack("<IIQQQQQQ", type_segment, 5, 0, adresse, 0, 64, 64, alignement)
        for alignement in alignements
    )


def paquet(*entrees):
    flux = io.BytesIO()
    with zipfile.ZipFile(flux, "w") as archive:
        for nom, contenu, mode in entrees:
            fiche = zipfile.ZipInfo(nom)
            if mode == "compressé":
                fiche.compress_type = zipfile.ZIP_DEFLATED
            elif mode == "aligné":
                taille = -(flux.tell() + 30 + len(nom.encode()) + 4) % 16384
                fiche.extra = struct.pack("<HH", 0xCAFE, taille) + bytes(taille)
            archive.writestr(fiche, contenu)
            # Le remplissage local de zipalign peut manquer dans le répertoire central.
            fiche.extra = b""
    return flux


class VerificationPagesAndroid(unittest.TestCase):
    def verifier(self, archives, attendu, *motifs):
        sortie = io.StringIO()
        with patch("pathlib.Path.open", side_effect=archives.values()), redirect_stdout(sortie):
            code = main(list(archives))
        self.assertEqual(code, attendu, sortie.getvalue())
        for motif in motifs:
            self.assertIn(motif, sortie.getvalue())

    def test_accepte_les_deux_abi_et_le_remplissage_local(self):
        apk = paquet((ARM, elf(16384, 65536), "aligné"), (X86, elf(16384, machine=62), "aligné"))
        self.verifier({"app.apk": apk}, 0, ARM, X86)

    def test_controle_le_zip_des_bibliotheques_stockees_y_compris_32_bits(self):
        arm32 = "lib/armeabi-v7a/libcamera.so"
        apk = paquet((ARM, elf(16384), "stocké"), (arm32, b"32 bits", "stocké"))
        self.verifier({"app.apk": apk}, 1, ARM, arm32, "ZIP")

    def test_compression_dispense_seulement_du_controle_zip(self):
        self.verifier({"ok.apk": paquet((ARM, elf(16384), "compressé"))}, 0)
        apk = paquet((ARM, elf(16384, 4096), "compressé"))
        self.verifier({"ko.apk": apk}, 1, "PT_LOAD", "4096")

    def test_signale_les_deux_erreurs_d_une_meme_bibliotheque(self):
        apk = paquet((ARM, elf(4096), "stocké"), (X86, elf(16384, machine=62), "compressé"))
        self.verifier({"app.apk": apk}, 1, "ELF 64 bits en échec — 1/2",
                      "Alignements ZIP en échec — 1/1", "Total des bibliothèques en échec — 1")

    def test_aab_controle_tous_les_modules_sans_imposer_le_zip(self):
        aab = paquet(("base/" + ARM, elf(16384), "stocké"))
        self.verifier({"app.aab": aab}, 0, "bundletool dump config", "PAGE_ALIGNMENT_16K")
        aab = paquet(("base/" + ARM, elf(16384), "stocké"),
                     ("carte/" + X86, elf(8192, machine=62), "stocké"))
        self.verifier({"app.aab": aab}, 1, "carte/" + X86, "8192", "bundletool")

    def test_refuse_un_paquet_sans_bibliotheque_native_64_bits(self):
        apk = paquet(("lib/x86/liba.so", b"x86", "aligné"), ("assets/" + ARM, elf(16384), "aligné"))
        self.verifier({"app.apk": apk}, 1, "64 bits")

    def test_refuse_les_elf_invalides_ou_incompatibles(self):
        for contenu in (
            b"faux ELF", elf(16384)[:-1], elf(16384, machine=62), elf(16384, type_segment=2),
            elf(16384, adresse=4096), elf(24576), elf(0),
        ):
            with self.subTest(contenu=contenu):
                self.verifier({"app.apk": paquet((ARM, contenu, "aligné"))}, 1, ARM)

    def test_poursuit_apres_un_paquet_illisible_et_conserve_lechec(self):
        apk = paquet((ARM, elf(16384), "aligné"))
        self.verifier({"vide.apk": io.BytesIO(), "suite.apk": apk}, 1, "vide.apk", "suite.apk", ARM)


if __name__ == "__main__":
    unittest.main()
