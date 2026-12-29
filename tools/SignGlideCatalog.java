import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;
import java.util.Properties;

/** Run from the Keyboard checkout: java tools/SignGlideCatalog.java catalogue.json signed.json */
class SignGlideCatalog {
    public static void main(String[] args) throws Exception {
        Properties signing = new Properties();
        try (var input = Files.newInputStream(Path.of("signing.properties"))) {
            signing.load(input);
        }
        KeyStore store = KeyStore.getInstance(Path.of(signing.getProperty("storeFile")).toFile(),
                signing.getProperty("storePassword").toCharArray());
        var key = (PrivateKey) store.getKey(signing.getProperty("keyAlias"),
                signing.getProperty("keyPassword").toCharArray());
        byte[] catalogue = Files.readAllBytes(Path.of(args[0]));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(catalogue);
        var base64 = Base64.getEncoder();
        Files.writeString(Path.of(args[1]), "{\"payload\":\"" + base64.encodeToString(catalogue)
                + "\",\"signature\":\"" + base64.encodeToString(signer.sign()) + "\"}\n");
    }
}
