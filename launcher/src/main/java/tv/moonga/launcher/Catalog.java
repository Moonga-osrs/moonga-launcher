package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class Catalog {
    int schemaVersion;
    List<Entry> plugins;
    static final class Entry {
        String id, name, description, version, runeliteVersion, url, sha256, entryClass;
        boolean defaultEnabled;
        boolean installByDefault;
        @Override public String toString() { return name; }
    }
    static final class Source {
        final Catalog catalog; final URI base;
        Source(Catalog catalog, URI base) { this.catalog = catalog; this.base = base; }
        URI download(Entry entry) throws IOException {
            URI result = base.resolve(entry.url);
            if ("https".equalsIgnoreCase(result.getScheme())) return AppConfig.https(result.toString());
            if ("file".equals(base.getScheme())) {
                if (!"file".equals(result.getScheme()) || !Path.of(result).normalize().startsWith(Path.of(base).getParent())) throw new IOException("Invalid bundled plugin path");
            } else AppConfig.https(result.toString());
            return result;
        }
    }
    static Source load() throws Exception {
        AppConfig config = AppConfig.INSTANCE;
        // An explicitly installed local catalog is for private plugins only;
        // it is never part of the public release distribution.
        if (Files.isRegularFile(config.installDir.resolve("hub/local-catalog.json"))) return bundled();
        if (!config.hubUrl.isEmpty()) {
            URI uri = AppConfig.https(config.hubUrl);
            try {
                return new Source(parse(SignedFeed.load(uri, config.dataDir.resolve("catalog.cache"))), uri);
            } catch (Exception unavailable) {
                // A fresh offline installation still has a trusted bundled catalog.
                // Unverified remote bytes are never accepted as a fallback.
                System.err.println("Moonga catalog unavailable; using the bundled catalog.");
                return bundled();
            }
        }
        return bundled();
    }
    static Source bundled() throws Exception {
        Path bundled = AppConfig.INSTANCE.bundledCatalog();
        Path local = AppConfig.INSTANCE.installDir.resolve("hub/local-catalog.json");
        if (Files.isRegularFile(local)) bundled = local;
        if (!Files.isRegularFile(bundled)) throw new IOException("Bundled hub catalog not found; run installDist first.");
        return new Source(parse(Files.readAllBytes(bundled)), bundled.toUri());
    }
    static Catalog parse(byte[] data) throws IOException {
        try {
            Catalog catalog = new Gson().fromJson(new String(data, StandardCharsets.UTF_8), Catalog.class);
            if (catalog == null || catalog.schemaVersion != 1 || catalog.plugins == null || catalog.plugins.size() > 500) throw new IOException("Unsupported plugin catalog");
            Set<String> ids = new HashSet<>();
            for (Entry e : catalog.plugins) {
                validate(e);
                if (!ids.add(e.id)) throw new IOException("Duplicate plugin ID");
            }
            return catalog;
        } catch (RuntimeException e) { throw new IOException("Invalid plugin catalog", e); }
    }
    static void validate(Entry e) throws IOException {
        if (e == null || e.id == null || !e.id.matches("[a-z][a-z0-9-]{0,63}") || e.version == null || !e.version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")
            || e.sha256 == null || !e.sha256.matches("[a-f0-9]{64}") || e.name == null || e.name.length() > 100
            || e.description == null || e.description.length() > 2000 || e.runeliteVersion == null
            || e.entryClass == null || !e.entryClass.matches("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+") || e.url == null) throw new IOException("Invalid plugin metadata");
    }
}
