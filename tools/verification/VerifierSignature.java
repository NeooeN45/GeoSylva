import java.io.OutputStream;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.jar.JarFile;
import javax.security.auth.x500.X500Principal;

/** Contrôle hors ligne de la signature JAR d’un bundle avec le JDK 17. Aucun accès aux clés privées. */
public class VerifierSignature {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Bundle et empreinte attendus");
        var expected = args[1].replace(":", "").toLowerCase(Locale.ROOT);
        if (!expected.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Empreinte SHA-256 invalide");
        int count = 0;
        try (var jar = new JarFile(Path.of(args[0]).toFile(), true)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName().toUpperCase(Locale.ROOT);
                if (entry.isDirectory() || name.equals("META-INF/MANIFEST.MF") ||
                    name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) continue;
                // La vérification JAR n'est complète qu'après lecture de toute l'entrée.
                try (var data = jar.getInputStream(entry)) {
                    data.transferTo(OutputStream.nullOutputStream());
                }
                var signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1)
                    throw new SecurityException("Élément non signé ou signataires multiples");
                var certificate = (X509Certificate) signers[0].getSignerCertPath().getCertificates().get(0);
                if (count == 0) {
                    certificate.checkValidity();
                    var subject = certificate.getSubjectX500Principal().getName(X500Principal.CANONICAL);
                    if (subject.contains("cn=android debug")) throw new SecurityException("Signature de débogage");
                }
                var actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
                if (!actual.equals(expected)) throw new SecurityException("Certificat d’importation différent");
                count++;
            }
        }
        if (count == 0) throw new SecurityException("Aucune entrée signée");
        System.out.println("Signature d’importation vérifiée sur " + count + " entrées.");
    }
}
