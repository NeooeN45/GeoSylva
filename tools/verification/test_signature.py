"""Essais JAR avec des certificats temporaires réservés aux fichiers fictifs."""
import hashlib
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
import unittest
import zipfile


class TestSignature(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        temporaire = tempfile.TemporaryDirectory(prefix="geosylva-test-jar-")
        cls.addClassCleanup(temporaire.cleanup)
        cls.dossier = Path(temporaire.name)
        cls.env = dict(os.environ, TEST_JAR_LOCAL=secrets.token_hex(18))
        source = Path(__file__).with_name("VerifierSignature.java").resolve()
        cls.lancer("javac", "-encoding", "UTF-8", "-d", ".", str(source))
        with zipfile.ZipFile(cls.dossier / "exemple.jar", "w") as archive:
            archive.writestr("texte.txt", "Exemple artificiel")
        cls.empreintes = {}
        # Jamais de clé du développeur ni de véritable APK ou bundle.
        for nom, sujet in (("essai", "Test temporaire"), ("debug", "Android Debug")):
            magasin = ("-keystore", "essai.p12", "-storetype", "PKCS12", "-storepass:env", "TEST_JAR_LOCAL")
            cls.lancer("keytool", "-genkeypair", *magasin, "-alias", nom, "-keyalg", "EC",
                       "-groupname", "secp256r1", "-validity", "1", "-dname", f"CN={sujet},O=TEST UNIQUEMENT")
            certificat = cls.lancer("keytool", "-exportcert", *magasin, "-alias", nom)
            cls.empreintes[nom] = hashlib.sha256(certificat.stdout).hexdigest()
            cls.lancer("jarsigner", *magasin, "-signedjar", f"{nom}.jar", "exemple.jar", nom)

    @classmethod
    def lancer(cls, *commande, succes=True):
        return subprocess.run(commande, cwd=cls.dossier, env=cls.env, capture_output=True,
                              timeout=45, check=succes)

    def verifier(self, fichier, nom="essai"):
        return self.lancer("java", "-cp", ".", "VerifierSignature", fichier,
                           self.empreintes[nom], succes=False)

    def test_signature_complete_attendue(self):
        resultat = self.verifier("essai.jar")
        self.assertEqual(0, resultat.returncode, resultat.stderr)

    def test_certificat_different(self):
        resultat = self.verifier("essai.jar", "debug")
        self.assertNotEqual(0, resultat.returncode)
        self.assertIn(b"Certificat", resultat.stderr)

    def test_signature_de_debogage_meme_si_empreinte_attendue(self):
        resultat = self.verifier("debug.jar", "debug")
        self.assertNotEqual(0, resultat.returncode)
        self.assertIn(b"Signature de", resultat.stderr)

    def test_fichier_entierement_ou_partiellement_non_signe(self):
        copie = self.dossier / "incomplet.jar"
        shutil.copyfile(self.dossier / "essai.jar", copie)
        with zipfile.ZipFile(copie, "a") as archive:
            archive.writestr("piece.txt", "Contenu ajouté sans signature")
        for fichier in ("exemple.jar", "incomplet.jar"):
            with self.subTest(fichier=fichier):
                resultat = self.verifier(fichier)
                self.assertNotEqual(0, resultat.returncode)
                self.assertIn(b"SecurityException", resultat.stderr)
