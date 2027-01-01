"""Régressions du contrôle local de la variante destinée à Play."""
import unittest
from xml.etree import ElementTree as ET

from verifier_publication import A, GPS, PAQUET, manifeste, verifier_configuration, verifier_notice


def exemple():
    racine = ET.Element("manifest", {"package": PAQUET, A + "versionCode": "11"})
    ET.SubElement(racine, "uses-sdk", {A + "targetSdkVersion": "36", A + "minSdkVersion": "26"})
    for nom in ("CAMERA", "INTERNET", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
                "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_LOCATION", "POST_NOTIFICATIONS"):
        ET.SubElement(racine, "uses-permission", {A + "name": "android.permission." + nom})
    ET.SubElement(racine, "uses-feature", {A + "name": "android.hardware.camera", A + "required": "false"})
    app = ET.SubElement(racine, "application", {A + "allowBackup": "false"})
    for nom in GPS:
        ET.SubElement(app, "service", {A + "name": nom, A + "exported": "false", A + "foregroundServiceType": "location"})
    return racine


class TestPublication(unittest.TestCase):
    def test_manifeste_valide(self):
        self.assertEqual(11, manifeste(ET.tostring(exemple()), 10)["code"])

    def test_version_deja_diffusee(self):
        for valeur in (11, 12, -1):
            with self.subTest(valeur=valeur), self.assertRaises(ValueError):
                manifeste(ET.tostring(exemple()), valeur)

    def test_autorisation_ajoutee_par_une_dependance(self):
        for nom in ("READ_MEDIA_IMAGES", "READ_EXTERNAL_STORAGE", "ACCESS_BACKGROUND_LOCATION", "MANAGE_EXTERNAL_STORAGE"):
            for element in ("uses-permission", "uses-permission-sdk-23"):
                doc = exemple()
                ET.SubElement(doc, element, {A + "name": "android.permission." + nom, A + "maxSdkVersion": "32"})
                with self.subTest(droit=nom, element=element), self.assertRaises(ValueError):
                    manifeste(ET.tostring(doc))

    def test_permission_camera_limitée_aux_anciens_appareils(self):
        doc = exemple()
        doc.find("uses-permission").set(A + "maxSdkVersion", "26")
        with self.assertRaises(ValueError):
            manifeste(ET.tostring(doc))

    def test_camera_imposee_par_une_autre_declaration(self):
        doc = exemple()
        ET.SubElement(doc, "uses-feature", {A + "name": "android.hardware.camera.any"})
        with self.assertRaises(ValueError):
            manifeste(ET.tostring(doc))

    def test_service_gps_expose_ou_incomplet(self):
        for attribut, valeur in (("exported", "true"), ("foregroundServiceType", "dataSync"),
                                ("foregroundServiceType", "0x00000009"), ("name", "autre")):
            doc = exemple()
            doc.find("application/service").set(A + attribut, valeur)
            with self.subTest(attribut=attribut), self.assertRaises(ValueError):
                manifeste(ET.tostring(doc))

    def test_forme_compilee_des_services_de_localisation(self):
        doc = exemple()
        for service in doc.findall("application/service"):
            service.set(A + "foregroundServiceType", "0x00000008")
        self.assertEqual(sorted(GPS), manifeste(ET.tostring(doc))["services"])

    def test_nouvel_acces_non_prevu(self):
        doc = exemple()
        ET.SubElement(doc, "uses-permission", {A + "name": "android.permission.BLUETOOTH_SCAN"})
        with self.assertRaisesRegex(ValueError, "BLUETOOTH_SCAN"):
            manifeste(ET.tostring(doc))

    def test_variantes_de_test_et_sauvegarde(self):
        for attribut in ("debuggable", "testOnly", "allowBackup", "usesCleartextTraffic"):
            doc = exemple()
            doc.find("application").set(A + attribut, "true")
            with self.subTest(attribut=attribut), self.assertRaises(ValueError):
                manifeste(ET.tostring(doc))

    def test_app_et_sdk(self):
        for chemin, attribut, valeur in ((".", "package", "incorrect"), ("uses-sdk", A + "targetSdkVersion", "35"),
                                       ("uses-sdk", A + "minSdkVersion", "30"), ("uses-feature", A + "required", "true")):
            doc = exemple()
            doc.find(chemin).set(attribut, valeur)
            with self.subTest(attribut=attribut), self.assertRaises(ValueError):
                manifeste(ET.tostring(doc))

    def test_basculement_de_langue_sans_telechargement(self):
        config = {"optimizations": {
            "uncompressNativeLibraries": {"enabled": True, "alignment": "PAGE_ALIGNMENT_16K"},
            "splitsConfig": {"splitDimension": [{"value": "LANGUAGE", "negate": True}]},
        }}
        verifier_configuration(config)
        for variantes in ([], [{"value": "LANGUAGE", "negate": False}], [{"value": "ABI", "negate": True}]):
            config["optimizations"]["splitsConfig"]["splitDimension"] = variantes
            with self.subTest(variantes=variantes), self.assertRaisesRegex(ValueError, "Langues"):
                verifier_configuration(config)

    def test_notice_synchronisee_malgre_fins_de_ligne_windows(self):
        verifier_notice("AAB", b"texte\r\n", b"texte\n")
        with self.assertRaises(ValueError):
            verifier_notice("AAB", b"avant", b"apres")
