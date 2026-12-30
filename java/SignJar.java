import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;

/** Signs a jar for ZombieBuddy: java SignJar.java <jar> <private key> <SteamID64>. Creates the key when it is missing. */
public final class SignJar {
    private static final HexFormat HEX = HexFormat.of();

    public static void main(String[] arguments) throws Exception {
        Path jar = Path.of(arguments[0]);
        Path keyFile = Path.of(arguments[1]);
        String steamId = arguments[2];
        Path publicFile = keyFile.resolveSibling(keyFile.getFileName() + ".pub");
        if (!Files.exists(keyFile)) {
            KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Files.createDirectories(keyFile.getParent());
            Files.write(keyFile, pair.getPrivate().getEncoded(), StandardOpenOption.CREATE_NEW);
            Files.write(publicFile, pair.getPublic().getEncoded());
        }
        KeyFactory keys = KeyFactory.getInstance("Ed25519");
        PrivateKey privateKey = keys.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(keyFile)));
        byte[] publicKey = Files.readAllBytes(publicFile);

        String hash = HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
        byte[] message = ("ZBS:" + steamId + ":" + hash).getBytes("UTF-8");
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(privateKey);
        signer.update(message);
        byte[] signature = signer.sign();

        signer.initVerify(keys.generatePublic(new X509EncodedKeySpec(publicKey)));
        signer.update(message);
        if (!signer.verify(signature)) {
            throw new IllegalStateException(publicFile + " does not belong to " + keyFile);
        }
        Files.writeString(jar.resolveSibling(jar.getFileName() + ".zbs"),
                "ZBS\nSteamID64:" + steamId + "\nSignature:" + HEX.formatHex(signature) + "\n");
        // The raw key is the last 32 bytes of its X.509 form.
        System.out.println("JavaModZBS:" + HEX.formatHex(publicKey, publicKey.length - 32, publicKey.length));
    }
}
