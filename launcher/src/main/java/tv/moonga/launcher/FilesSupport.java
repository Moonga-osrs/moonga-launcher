package tv.moonga.launcher;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.UUID;

final class FilesSupport {
    private FilesSupport() {}
    static byte[] readLimited(InputStream in, long max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copyLimited(in, out, max); return out.toByteArray();
    }
    static void copyLimited(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buffer = new byte[32768]; long count = 0; int n;
        while ((n = in.read(buffer)) != -1) { count += n; if (count > max) throw new IOException("Download exceeds size limit"); out.write(buffer, 0, n); }
    }
    static void atomicWrite(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path temporary = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try { Files.write(temporary, bytes); move(temporary, target); }
        finally { Files.deleteIfExists(temporary); }
    }
    static void move(Path from, Path to) throws IOException {
        try { Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING); }
    }
    static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(path)) { byte[] b = new byte[32768]; int n; while ((n = in.read(b)) != -1) digest.update(b, 0, n); }
        StringBuilder text = new StringBuilder(); for (byte b : digest.digest()) text.append(String.format("%02x", b)); return text.toString();
    }
    static void verify(Path path, String expected) throws Exception {
        if (expected == null || !expected.matches("[a-f0-9]{64}") || !expected.equals(sha256(path))) throw new IOException("File integrity check failed");
    }
}
