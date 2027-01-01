"""Vérification locale du bundle GeoSylva. Aucune connexion à Play et aucune signature."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

from verifier_pages_android import verifier

RACINE = Path(__file__).resolve().parents[2]
A = "{http://schemas.android.com/apk/res/android}"
PAQUET = "com.forestry.counter"
TERRAIN = {"CAMERA", "INTERNET", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
           "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_LOCATION", "POST_NOTIFICATIONS"}
AUTRES = {"VIBRATE", "ACCESS_NETWORK_STATE", "USE_BIOMETRIC", "USE_FINGERPRINT",
          "ACCESS_WIFI_STATE", "WAKE_LOCK", "RECEIVE_BOOT_COMPLETED"}
PREVUS = {"android.permission." + p for p in TERRAIN | AUTRES} | {
    PAQUET + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
}
GPS = {
    PAQUET + ".data.service.MartelageGpsService",
    PAQUET + ".data.location.trace.MapTraceForegroundService",
}


def exiger(condition, message):
    if not condition:
        raise ValueError(message)


def manifeste(xml, dernier_code=None):
    racine = ET.fromstring(xml)
    exiger(racine.get("package") == PAQUET, "Identifiant d’application inattendu")
    version = int(racine.get(A + "versionCode", "0"))
    exiger(0 < version <= 2_100_000_000, "Code de version invalide")
    if dernier_code is not None:
        exiger(0 <= dernier_code < version, "Code déjà utilisé ou dernière version inconnue")
    sdk = racine.find("uses-sdk")
    exiger(sdk is not None and int(sdk.get(A + "targetSdkVersion", "0")) >= 36, "Cible Android inférieure à 36")
    exiger(sdk.get(A + "minSdkVersion") == "26", "Minimum Android différent de la référence")
    app = racine.find("application")
    exiger(app is not None, "Application absente")
    for flag in ("debuggable", "testOnly", "usesCleartextTraffic"):
        exiger(app.get(A + flag, "false") == "false", f"Attribut à vérifier {flag}")
    exiger(app.get(A + "allowBackup") == "false", "Sauvegarde Android non désactivée")
    droits = {e.get(A + "name", "") for e in racine if e.tag.startswith("uses-permission")}
    refus = sorted(droits - PREVUS)
    exiger(not refus, "Accès à examiner — " + ", ".join(refus))
    permanents = {e.get(A + "name") for e in racine.findall("uses-permission") if A + "maxSdkVersion" not in e.attrib}
    exiger({"android.permission." + p for p in TERRAIN} <= permanents, "Permission terrain manquante ou limitée")
    camera = [e for e in racine.findall("uses-feature") if e.get(A + "name") == "android.hardware.camera"]
    exiger(len(camera) == 1 and camera[0].get(A + "required") == "false", "Caméra rendue obligatoire")
    for feature in racine.findall("uses-feature"):
        if feature.get(A + "name", "").startswith("android.hardware.camera."):
            exiger(feature.get(A + "required") == "false", "Matériel photo supplémentaire obligatoire")
    services = set()
    for e in app.findall("service"):
        nom = e.get(A + "name", "")
        if nom.startswith("."):
            nom = PAQUET + nom
        if e.get(A + "foregroundServiceType") or nom in GPS:
            # Le manifeste compilé est restitué en hexadécimal par bundletool 1.18.2.
            type_service = e.get(A + "foregroundServiceType")
            exiger(type_service in ("location", "0x00000008", "8") and e.get(A + "exported") == "false",
                   "Service de premier plan public ou de type inattendu")
            services.add(nom)
    exiger(services == GPS, "Services de localisation différents du dossier Play")
    return dict(code=version, nom=racine.get(A + "versionName"), droits=sorted(droits), services=sorted(services))


def verifier_notice(etiquette, contenu, reference):
    exiger(contenu.replace(b"\r\n", b"\n") == reference.replace(b"\r\n", b"\n"),
           f"Notice discordante — {etiquette}")


def ressources(archive):
    reference = (RACINE / "PRIVACY_POLICY.md").read_bytes()
    verifier_notice("source", (RACINE / "app/src/main/res/raw/privacy_policy.md").read_bytes(), reference)
    verifier_notice("bundle", archive.read("base/res/raw/privacy_policy.md"), reference)
    noms = archive.namelist()
    exiger(len(noms) == len(set(noms)), "Entrée dupliquée")
    for nom in noms:
        exiger(not nom.lower().endswith((".jks", ".p12", ".keystore", "/keystore.properties", "/local.properties")),
               "Fichier de configuration ou de signature inattendu")
    for lib in ("libsqlcipher.so", "libimage_processing_util_jni.so"):
        exiger("base/lib/arm64-v8a/" + lib in noms, f"Bibliothèque ARM64 absente — {lib}")
    repertoire = "base/assets/photos-essences/"
    catalogue = json.loads(archive.read(repertoire + "index.json"))
    exiger(bool(catalogue), "Catalogue vide")
    sans_url = []
    for photo in catalogue:
        contenu = archive.read(repertoire + photo["fichier"])
        exiger(hashlib.sha256(contenu).hexdigest() == photo["sha256"], "Photo différente du catalogue")
        exiger(all(photo.get(cle, "").strip() for cle in ("auteur", "licence", "source")), "Attribution manquante")
        if not photo.get("licenceUrl", "").startswith("https://"):
            sans_url.append(photo["code"])
    return len(catalogue), sans_url


def verifier_configuration(config):
    optimisations = config["optimizations"]
    natif = optimisations["uncompressNativeLibraries"]
    exiger(natif.get("enabled") and natif.get("alignment") == "PAGE_ALIGNMENT_16K", "Alignement du bundle")
    dimensions = optimisations.get("splitsConfig", {}).get("splitDimension", [])
    langues = [d.get("negate") for d in dimensions if d.get("value") == "LANGUAGE"]
    exiger(langues == [True], "Langues séparées par Play, changement hors ligne à contrôler")


def controle(args):
    def commande(*options):
        return subprocess.run(["java", "-Dfile.encoding=UTF-8", *map(str, options)], check=True, stdout=subprocess.PIPE,
                              encoding="utf-8", timeout=240).stdout

    def bundle(*options):
        return commande("-jar", args.bundletool, *options, f"--bundle={args.aab}")

    bundle("validate")
    xml = bundle("dump", "manifest", "--module=base")
    rapport = manifeste(xml, args.dernier_code)
    config = json.loads(bundle("dump", "config"))
    verifier_configuration(config)
    exiger(verifier(args.aab), "Alignement des bibliothèques 64 bits")
    with zipfile.ZipFile(args.aab) as archive:
        nombre, manquantes = ressources(archive)
        signature = any(n.upper().startswith("META-INF/") and n.upper().endswith((".RSA", ".DSA", ".EC"))
                        for n in archive.namelist())
    rapport.update(photos=nombre, licences_sans_url=len(manquantes), certificat_verifie=False)
    if args.certificat_import:
        print(commande(Path(__file__).with_name("VerifierSignature.java"), args.aab, args.certificat_import).strip())
        rapport["certificat_verifie"] = True
    print(json.dumps(rapport, ensure_ascii=False, indent=2))
    if manquantes:
        print("Crédits des photos à rapprocher des licences d’origine avant diffusion.")
    if args.preparation:
        print("PRÉPARATION LOCALE — aucune autorisation de diffusion.")
        if not signature:
            print("Bundle non signé.")
    else:
        exiger(signature and rapport["certificat_verifie"], "Signature ou empreinte du certificat d’importation absente")
        exiger(args.dernier_code is not None, "Dernier code attribué dans Play Console à renseigner")
        print("Contrôles techniques réussis. Vérifier séparément les droits, la fiche et les essais terrain.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("aab", type=Path)
    parser.add_argument("--bundletool", type=Path, required=True, help="Fichier JAR de bundletool")
    parser.add_argument("--preparation", action="store_true", help="Accepter une répétition sans signature")
    parser.add_argument("--certificat-import", help="Empreinte SHA-256 publique du certificat d’importation attendu")
    parser.add_argument("--dernier-code", type=int, help="Plus grand code déjà attribué, 0 si aucun")
    try:
        controle(parser.parse_args())
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, zipfile.BadZipFile, subprocess.SubprocessError) as err:
        print(f"CONTRÔLE BLOQUÉ — {err}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
