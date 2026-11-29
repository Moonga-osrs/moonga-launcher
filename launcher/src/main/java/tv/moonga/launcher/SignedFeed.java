package tv.moonga.launcher;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;

final class SignedFeed {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    private SignedFeed() {}
    static byte[] get(URI uri, long limit) throws Exception {
        URI current = uri;
        for (int redirect = 0; redirect <= 5; redirect++) {
            AppConfig.https(current.toString());
            HttpRequest request = HttpRequest.newBuilder(current).timeout(Duration.ofSeconds(60)).header("User-Agent", "Moonga-Launcher").GET().build();
            HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() >= 300 && response.statusCode() < 400) {
                    current = current.resolve(response.headers().firstValue("location").orElseThrow(() -> new IOException("Missing redirect URL")));
                    continue;
                }
                if (response.statusCode() != 200) throw new IOException("Server returned HTTP " + response.statusCode());
                return FilesSupport.readLimited(in, limit);
            }
        }
        throw new IOException("Too many feed redirects");
    }
    static PublicKey publicKey() throws Exception {
        try (InputStream in = SignedFeed.class.getResourceAsStream("/release-public-key.pem")) {
            if (in == null) throw new IOException("No release trust key configured");
            String pem = new String(in.readAllBytes(), StandardCharsets.US_ASCII).replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
            if (pem.isEmpty()) throw new IOException("No release trust key configured");
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pem)));
        }
    }
    static void verify(byte[] content, byte[] signature, PublicKey key) throws Exception {
        Signature verifier = Signature.getInstance("SHA256withRSA"); verifier.initVerify(key); verifier.update(content);
        byte[] decoded;
        try { decoded = Base64.getMimeDecoder().decode(signature); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid feed signature", e); }
        if (!verifier.verify(decoded)) throw new IOException("Feed signature verification failed");
    }
    static byte[] load(URI uri, Path cache) throws Exception {
        PublicKey key = publicKey();
        // Cache as a single envelope so a crash never pairs new JSON with an old signature.
        try {
            byte[] body = get(uri, 2 * 1024 * 1024);
            byte[] signature = get(URI.create(uri.toString() + ".sig"), 16384);
            verify(body, signature, key);
            String envelope = Base64.getEncoder().encodeToString(signature) + "\n" + Base64.getEncoder().encodeToString(body);
            FilesSupport.atomicWrite(cache, envelope.getBytes(StandardCharsets.US_ASCII));
            return body;
        } catch (Exception onlineError) {
            if (!Files.isRegularFile(cache)) throw onlineError;
            String[] envelope = Files.readString(cache, StandardCharsets.US_ASCII).split("\n", -1);
            if (envelope.length != 2) throw new IOException("Invalid cached feed", onlineError);
            byte[] signature = Base64.getDecoder().decode(envelope[0]), body = Base64.getDecoder().decode(envelope[1]);
            verify(body, signature, key); return body;
        }
    }
    static void download(URI uri, Path target, long limit) throws Exception {
        AppConfig.https(uri.toString());
        // GitHub release assets redirect to its download CDN. Follow HTTPS redirects only.
        URI current = uri;
        for (int redirect = 0; redirect <= 5; redirect++) {
            AppConfig.https(current.toString());
            HttpResponse<InputStream> response = HTTP.send(HttpRequest.newBuilder(current).timeout(Duration.ofMinutes(5)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() >= 300 && response.statusCode() < 400) {
                    String location = response.headers().firstValue("location").orElseThrow(() -> new IOException("Missing redirect URL"));
                    current = current.resolve(location); continue;
                }
                if (response.statusCode() != 200) throw new IOException("Download returned HTTP " + response.statusCode());
                try (OutputStream out = Files.newOutputStream(target)) { FilesSupport.copyLimited(in, out, limit); }
                return;
            }
        }
        throw new IOException("Too many download redirects");
    }
}
