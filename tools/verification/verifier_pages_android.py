#!/usr/bin/env python3
"""Vérifie les alignements Android de 16 Ko dans un ou plusieurs APK ou AAB.

Contrôle statique des PT_LOAD arm64-v8a et x86_64 et des .so non compressées
des APK. La configuration du bundle et les essais sur appareil restent à vérifier.
https://developer.android.com/guide/practices/page-sizes
https://developer.android.com/tools/zipalign
"""

import re
import struct
import sys
import zipfile
import zlib
from pathlib import Path


PAGE = 16 * 1024
MACHINES = {"arm64-v8a": 183, "x86_64": 62}
ENTETE_ELF = struct.Struct("<16sHHIQQQIHHHHHH")
SEGMENT = struct.Struct("<IIQQQQQQ")
PT_LOAD = 1
ENTETE_ZIP = struct.Struct("<4s4xH16xHH")
ERREURS_LECTURE = (OSError, EOFError, ValueError, RuntimeError, zipfile.BadZipFile, zlib.error)


def lire(flux, taille, description):
    contenu = flux.read(taille)
    if len(contenu) != taille:
        raise ValueError(f"{description} incomplet")
    return contenu


def position_zip(flux, entree):
    """Le remplissage local peut différer de celui du répertoire central."""
    flux.seek(entree.header_offset)
    signature, methode, nom, extra = ENTETE_ZIP.unpack(lire(flux, ENTETE_ZIP.size, "en-tête ZIP"))
    if signature != b"PK\x03\x04" or methode != entree.compress_type:
        raise ValueError("en-tête ZIP local incohérent")
    return entree.header_offset + ENTETE_ZIP.size + nom + extra


def alignements_elf(flux, taille, abi):
    entete = ENTETE_ELF.unpack(lire(flux, ENTETE_ELF.size, "en-tête ELF"))
    identifiant, nature, machine, version, _, debut, _, _, longueur, pas, nombre, *_ = entete
    if (not identifiant.startswith(b"\x7fELF\x02\x01\x01") or nature != 3
            or version != 1 or machine != MACHINES[abi]):
        raise ValueError(f"bibliothèque ELF 64 bits incompatible avec {abi}")
    if (longueur != ENTETE_ELF.size or debut < longueur or pas != SEGMENT.size
            or debut + nombre * pas > taille):
        raise ValueError("table des segments ELF invalide ou tronquée")
    flux.seek(debut)
    alignements = []
    erreurs = []
    for index in range(nombre):
        genre, _, position, adresse, _, fichier, memoire, alignement = SEGMENT.unpack(
            lire(flux, pas, "segment ELF")
        )
        if genre != PT_LOAD:
            continue
        alignements.append(alignement)
        if fichier > memoire or position + fichier > taille:
            erreurs.append(f"PT_LOAD[{index}] hors limites")
        if alignement < PAGE or alignement & (alignement - 1):
            erreurs.append(f"PT_LOAD[{index}] p_align={alignement}, puissance de 2 attendue >= {PAGE}")
        elif (adresse - position) % alignement:
            erreurs.append(f"PT_LOAD[{index}] p_vaddr et p_offset incompatibles modulo {alignement}")
    if not alignements:
        raise ValueError("aucun segment PT_LOAD")
    if erreurs:
        raise ValueError(", ".join(erreurs))
    return alignements


def verifier(chemin):
    print(f"\n{chemin}")
    extension = chemin.suffix.lower()
    if extension not in (".apk", ".aab"):
        raise ValueError("extension attendue .apk ou .aab")
    bundle = extension == ".aab"
    if bundle:
        print(f'  AAB, ELF seul. Contrôle complémentaire requis avec bundletool dump config --bundle="{chemin}"')
        print("  Vérifier PAGE_ALIGNMENT_16K pour les .so non compressées puis contrôler les APK produits.")
    prefixe = r"[^/]+/" if bundle else ""
    natif = re.compile(prefixe + r"lib/(" + "|".join(MACHINES) + r")/[^/]+\.so")
    nombre_elf = nombre_zip = echecs = 0
    echecs_elf = echecs_zip = 0
    with chemin.open("rb") as flux, zipfile.ZipFile(flux) as archive:
        for entree in archive.infolist():
            if not entree.filename.endswith(".so"):
                continue
            erreurs = []
            details = []
            if not bundle and entree.compress_type == zipfile.ZIP_STORED:
                nombre_zip += 1
                try:
                    position = position_zip(flux, entree)
                    if position % PAGE:
                        erreurs.append(f"ZIP à l’octet {position}, multiple de {PAGE} attendu")
                    else:
                        details.append(f"ZIP à l’octet {position}")
                except ERREURS_LECTURE as erreur:
                    erreurs.append(f"ZIP illisible ({erreur})")
                if erreurs:
                    echecs_zip += 1
            correspondance = natif.fullmatch(entree.filename)
            if correspondance:
                nombre_elf += 1
                try:
                    with archive.open(entree) as bibliotheque:
                        valeurs = alignements_elf(bibliotheque, entree.file_size, correspondance[1])
                    details.append(f"{len(valeurs)} PT_LOAD, p_align minimal {min(valeurs)}")
                except ERREURS_LECTURE as erreur:
                    echecs_elf += 1
                    erreurs.append(f"contrôle ELF 16 Ko en échec ({erreur})")
            if erreurs:
                echecs += 1
                print(f"  ÉCHEC {entree.filename} — {', '.join(erreurs)}")
            elif correspondance:
                print(f"  OK {entree.filename} — {', '.join(details)}")
    if not nombre_elf:
        raise ValueError("aucune bibliothèque 64 bits dans les dossiers natifs arm64-v8a ou x86_64")
    print(f"  ELF 64 bits en échec — {echecs_elf}/{nombre_elf}")
    if not bundle:
        print(f"  Alignements ZIP en échec — {echecs_zip}/{nombre_zip} .so non compressées")
    print(f"  Total des bibliothèques en échec — {echecs}")
    return echecs == 0


def main(arguments):
    if not arguments or any(arg in ("-h", "--help") for arg in arguments):
        print("Utilisation — python verifier_pages_android.py fichier.apk [fichier.aab ...]")
        print(__doc__)
        return 0 if arguments else 2
    code = 0
    for nom in arguments:
        try:
            if not verifier(Path(nom)):
                code = 1
        except ERREURS_LECTURE as erreur:
            print(f"  ÉCHEC du contrôle ({erreur})")
            code = 1
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
