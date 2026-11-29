package tv.moonga.launcher;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.Properties;

final class AppConfig {
    static final AppConfig INSTANCE = new AppConfig();
    final String version, runeLiteVersion, hubUrl, updateUrl;
    final Path installDir, dataDir;
    private AppConfig() {
        try {
            Properties p = new Properties();
            try (InputStream in = AppConfig.class.getResourceAsStream("/launcher.properties")) {
                if (in == null) throw new IOException("Missing launcher configuration");
                p.load(in);
            }
            version = p.getProperty("version"); runeLiteVersion = System.getProperty("moonga.runeliteVersion", p.getProperty("runeliteVersion"));
            hubUrl = System.getProperty("moonga.hubUrl", p.getProperty("hubUrl", "")).trim();
            updateUrl = System.getProperty("moonga.updateUrl", p.getProperty("updateUrl", "")).trim();
            Path source = Path.of(AppConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            installDir = Path.of(System.getProperty("moonga.installDir", source.getParent().getParent().toString())).toAbsolutePath().normalize();
            String local = System.getenv("LOCALAPPDATA");
            Path defaultData = local == null ? Path.of(System.getProperty("user.home"), ".moonga") : Path.of(local, "Moonga");
            dataDir = Path.of(System.getProperty("moonga.dataDir", defaultData.toString())).toAbsolutePath().normalize();
            Files.createDirectories(dataDir);
        } catch (Exception e) { throw new IllegalStateException("Cannot initialize Moonga", e); }
    }
    Path bundledCatalog() { return installDir.resolve("hub/catalog.json"); }
    static URI https(String value) throws IOException {
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null)
                throw new IOException("A public HTTPS URL without credentials is required.");
            return uri;
        } catch (IllegalArgumentException e) { throw new IOException("Invalid URL", e); }
    }
}
