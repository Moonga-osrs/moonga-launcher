package tv.moonga.launcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/** Maintainer CLI. Never used by the end-user launcher. */
public final class ReleaseTool {
    private ReleaseTool() {}
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("keygen")) {
            Path directory = Path.of(args[1]); Files.createDirectories(directory);
            Path secret = directory.resolve("release.private.pem"), pub = directory.resolve("release-public-key.pem");
            if (Files.exists(secret) || Files.exists(pub)) throw new IllegalArgumentException("Key files already exist");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(3072); KeyPair pair = generator.generateKeyPair();
            Files.writeString(secret, pem("PRIVATE KEY", pair.getPrivate().getEncoded()), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            Files.writeString(pub, pem("PUBLIC KEY", pair.getPublic().getEncoded()), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            System.out.println("Release keys created. Keep release.private.pem outside the repository.");
        } else if (args.length == 3 && args[0].equals("sign")) {
            Path manifest = Path.of(args[1]); String value = Files.readString(Path.of(args[2]), StandardCharsets.US_ASCII).replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(value)));
            Signature signer = Signature.getInstance("SHA256withRSA"); signer.initSign(key); signer.update(Files.readAllBytes(manifest));
            Path output = manifest.resolveSibling(manifest.getFileName() + ".sig");
            Files.writeString(output, Base64.getEncoder().encodeToString(signer.sign()), StandardCharsets.US_ASCII);
            // Catch a mismatched CI secret before publishing an update nobody can verify.
            SignedFeed.verify(Files.readAllBytes(manifest), Files.readAllBytes(output), SignedFeed.publicKey());
            System.out.println("Signed and verified " + manifest.getFileName());
        } else if (args.length == 2 && args[0].equals("verify")) {
            Path manifest = Path.of(args[1]);
            SignedFeed.verify(Files.readAllBytes(manifest), Files.readAllBytes(manifest.resolveSibling(manifest.getFileName() + ".sig")), SignedFeed.publicKey());
            System.out.println("Verified " + manifest.getFileName());
        } else throw new IllegalArgumentException("Usage: keygen <private-directory> | sign <manifest.json> <private-key.pem> | verify <manifest.json>");
    }
    private static String pem(String type, byte[] value) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(value) + "\n-----END " + type + "-----\n";
    }
}
