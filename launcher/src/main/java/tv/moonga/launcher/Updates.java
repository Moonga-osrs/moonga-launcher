package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.*;
import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

final class Updates {
    static final class Release { int schemaVersion; String version, minBootstrapVersion, url, sha256; }
    private Updates() {}
    private static volatile String status="Launcher updates have not been configured.";
    static String status(){return status;}
    static int compare(String left, String right) throws IOException {
        if (left == null || right == null || !left.matches("[0-9]+\\.[0-9]+\\.[0-9]+") || !right.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) throw new IOException("Invalid release version");
        String[] a = left.split("\\."), b = right.split("\\.");
        for (int i = 0; i < 3; i++) { int c = new BigInteger(a[i]).compareTo(new BigInteger(b[i])); if (c != 0) return c; }
        return 0;
    }
    static Path selectPayload() throws Exception {
        AppConfig config = AppConfig.INSTANCE;
        Path selected = config.installDir;
        String current = config.version;
        Path pointer = config.dataDir.resolve("current-version.txt");
        if (Files.isRegularFile(pointer)) {
            String saved = Files.readString(pointer).trim();
            if (compare(saved, current) > 0) {
                Path cached = config.dataDir.resolve("versions").resolve(saved);
                if (Files.isRegularFile(cached.resolve(".complete")) && Files.isDirectory(cached.resolve("lib"))) { selected = cached; current = saved; }
            }
        }
        if (config.updateUrl.isEmpty()) {status="Launcher update feed not configured. Using the installed version.";return selected;}
        try {
            Release release = new Gson().fromJson(new String(SignedFeed.load(AppConfig.https(config.updateUrl), config.dataDir.resolve("updates.cache")), StandardCharsets.UTF_8), Release.class);
            if (release == null || release.schemaVersion != 1 || compare(release.minBootstrapVersion, config.version) > 0) throw new IOException("Update requires a newer installer");
            if (compare(release.version, current) <= 0) {status="Launcher is up to date.";return selected;}
            Path rejected=config.dataDir.resolve("failed-launcher-version.txt");
            if(Files.isRegularFile(rejected)&&Files.readString(rejected).trim().equals(release.version)){
                status="Launcher release "+release.version+" previously failed to start; previous version retained.";return selected;
            }
            if (release.sha256 == null || !release.sha256.matches("[a-f0-9]{64}")) throw new IOException("Invalid update hash");
            Path versions = config.dataDir.resolve("versions"); Files.createDirectories(versions);
            Path archive = Files.createTempFile(versions, "update-", ".zip");
            Path staging = Files.createTempDirectory(versions, "staging-");
            try {
                SignedFeed.download(AppConfig.https(release.url), archive, 350L * 1024 * 1024);
                FilesSupport.verify(archive, release.sha256);
                extract(archive, staging);
                Path payload = staging.resolve("moonga-launcher-" + release.version);
                if (!Files.isDirectory(payload.resolve("lib")) || !Files.isRegularFile(payload.resolve("lib/launcher-" + release.version + ".jar")) || !Files.isRegularFile(payload.resolve("hub/catalog.json"))) throw new IOException("Invalid launcher update layout");
                PayloadVerifier.verify(payload,staging.resolve("verification"));
                Path destination = versions.resolve(release.version);
                if (Files.exists(destination)) {
                    if (!Files.isRegularFile(destination.resolve(".complete"))) throw new IOException("Incomplete previous update; reinstall or remove its incomplete version folder");
                    PayloadVerifier.verify(destination,staging.resolve("cached-verification"));
                } else {
                    Files.writeString(payload.resolve(".complete"), release.sha256, StandardCharsets.US_ASCII);
                    Files.move(payload, destination, StandardCopyOption.ATOMIC_MOVE);
                }
                FilesSupport.atomicWrite(config.dataDir.resolve("previous-version.txt"),current.getBytes(StandardCharsets.US_ASCII));
                FilesSupport.atomicWrite(pointer, release.version.getBytes(StandardCharsets.US_ASCII));
                status="Launcher update verified: " + release.version;
                return destination;
            } finally { Files.deleteIfExists(archive); deleteStaging(staging, versions); }
        } catch (Exception e) {
            status="Launcher update unavailable; previous version retained. " + e.getMessage();
            System.err.println("Moonga update unavailable: " + e.getClass().getSimpleName() + ". Using the installed version.");
            return selected;
        }
    }
    static void rollback(Path failed) throws IOException {
        AppConfig config=AppConfig.INSTANCE;
        Path versions=config.dataDir.resolve("versions").toAbsolutePath().normalize();
        Path normalized=failed.toAbsolutePath().normalize();
        if(!versions.equals(normalized.getParent()))throw new IOException("Invalid launcher recovery target");
        Path previous=config.dataDir.resolve("previous-version.txt");
        String version=Files.isRegularFile(previous)?Files.readString(previous).trim():config.version;
        compare(version,config.version);
        FilesSupport.atomicWrite(config.dataDir.resolve("current-version.txt"),version.getBytes(StandardCharsets.US_ASCII));
        FilesSupport.atomicWrite(config.dataDir.resolve("failed-launcher-version.txt"),normalized.getFileName().toString().getBytes(StandardCharsets.US_ASCII));
        status="Launcher update could not start. Previous launcher retained.";
    }
    static void extract(Path archive, Path destination) throws IOException {
        Path root = destination.toAbsolutePath().normalize();
        Set<Path> seen = new HashSet<>(); int entries = 0; long total = 0;
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > 10000 || entry.getName().contains("\\") || entry.getName().contains(":")) throw new IOException("Invalid update archive");
                Path target = root.resolve(entry.getName()).normalize();
                if (!target.startsWith(root) || target.equals(root) || !seen.add(target)) throw new IOException("Unsafe update archive path");
                if (entry.isDirectory()) { Files.createDirectories(target); continue; }
                Files.createDirectories(target.getParent());
                try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                    int n; while ((n = zip.read(buffer)) != -1) { total += n; if (total > 1024L * 1024 * 1024) throw new IOException("Update archive too large"); out.write(buffer, 0, n); }
                }
            }
        }
    }
    private static void deleteStaging(Path staging, Path expectedParent) throws IOException {
        Path path = staging.toAbsolutePath().normalize(), parent = expectedParent.toAbsolutePath().normalize();
        if (!path.getParent().equals(parent) || !path.getFileName().toString().startsWith("staging-")) throw new IOException("Invalid staging directory");
        if (Files.exists(path)) try (java.util.stream.Stream<Path> files = Files.walk(path)) {
            for (Path file : (Iterable<Path>)files.sorted(Comparator.reverseOrder())::iterator) Files.deleteIfExists(file);
        }
    }
}
