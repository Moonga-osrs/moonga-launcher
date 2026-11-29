package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.*;
import java.net.URI;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

final class PluginStore {
    static final class Installed { Catalog.Entry entry, previous; boolean enabled, pendingActivation; String rejectedHash, rejectedVersion, recoveryMessage; }
    static final class State { int schemaVersion = 1; List<Installed> plugins = new ArrayList<>(); }
    private final Path root;
    PluginStore(Path root) throws IOException { this.root = root; Files.createDirectories(root); }
    Path jar(Catalog.Entry entry) { return root.resolve("plugins").resolve(entry.id).resolve(entry.version + "-" + entry.sha256 + ".jar"); }
    synchronized State read() throws IOException {
        Path file = root.resolve("plugins.json");
        if (!Files.exists(file)) return new State();
        try {
            State state = new Gson().fromJson(Files.readString(file), State.class);
            if (state == null || state.schemaVersion != 1 || state.plugins == null) throw new IOException("Unsupported plugin state");
            Set<String> seen = new HashSet<>();
            for (Installed installed : state.plugins) { Catalog.validate(installed.entry);if(installed.previous!=null){Catalog.validate(installed.previous);if(!installed.previous.id.equals(installed.entry.id))throw new IOException("Invalid recovery plugin");} if (!seen.add(installed.entry.id)) throw new IOException("Duplicate installed plugin"); }
            return state;
        } catch (RuntimeException e) { throw new IOException("Cannot read installed plugins", e); }
    }
    private void save(State state) throws IOException { FilesSupport.atomicWrite(root.resolve("plugins.json"), new Gson().toJson(state).getBytes(StandardCharsets.UTF_8)); }
    private interface Change { void apply(State state) throws Exception; }
    private synchronized void change(Change action) throws Exception {
        try (FileChannel channel = FileChannel.open(root.resolve("plugins.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            try (FileLock lock = channel.tryLock()) {
                if (lock == null) throw new IOException("Another Moonga window is changing plugins. Try again.");
                State state = read(); action.apply(state); save(state);
            } catch (OverlappingFileLockException e) { throw new IOException("Another plugin operation is in progress", e); }
        }
    }
    void install(Catalog.Source source, Catalog.Entry entry) throws Exception {
        install(source, entry, false, null);
    }
    void install(Catalog.Source source, Catalog.Entry entry, LivePlugins live) throws Exception {
        install(source, entry, false, live);
    }
    private void install(Catalog.Source source, Catalog.Entry entry, boolean updateOnly, LivePlugins live) throws Exception {
        Catalog.validate(entry);
        Path target = jar(entry); Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "download-", ".tmp");
        try {
            URI uri = source.download(entry);
            if ("file".equals(uri.getScheme())) Files.copy(Path.of(uri), temporary, StandardCopyOption.REPLACE_EXISTING);
            else SignedFeed.download(uri, temporary, 64 * 1024 * 1024);
            FilesSupport.verify(temporary, entry.sha256);
            try (JarFile jar = new JarFile(temporary.toFile())) {
                if (jar.getJarEntry(entry.entryClass.replace('.', '/') + ".class") == null) throw new IOException("Plugin entry class is missing");
            }
            if (Files.exists(target)) {
                // A loaded plugin JAR can be locked on Windows. Content-addressed
                // targets are immutable; verify and reuse the identical file.
                FilesSupport.verify(target, entry.sha256);
            } else {
                FilesSupport.move(temporary, target);
            }
            change(state -> {
                Installed previous = state.plugins.stream().filter(p -> p.entry.id.equals(entry.id)).findFirst().orElse(null);
                // A removal or a newer concurrent update must win over an in-flight download.
                if (updateOnly && (previous == null || Updates.compare(entry.version, previous.entry.version) <= 0)) return;
                if (previous != null && (Updates.compare(entry.version, previous.entry.version) < 0 ||
                    (Updates.compare(entry.version, previous.entry.version) == 0 && !entry.sha256.equals(previous.entry.sha256)))) {
                    throw new IOException("Publish a higher plugin version; existing releases cannot be replaced or downgraded.");
                }
                boolean enabled = state.plugins.stream().filter(p -> p.entry.id.equals(entry.id)).findFirst().map(p -> p.enabled).orElse(true);
                state.plugins.removeIf(p -> p.entry.id.equals(entry.id));
                Installed installed = new Installed(); installed.entry = entry; installed.enabled = enabled;
                installed.pendingActivation=true;
                if(previous!=null)installed.previous=previous.entry.version.equals(entry.version)?previous.previous:
                    previous.pendingActivation&&previous.previous!=null?previous.previous:previous.entry;
                // Activate before committing the registration. A failed activation leaves the
                // previous on-disk version intact and LivePlugins restores the old instance.
                if (live != null) installed.enabled = live.install(this, entry, enabled);
                state.plugins.add(installed);
            });
        } finally { Files.deleteIfExists(temporary); }
    }
    void enabled(String id, boolean enabled) throws Exception {
        change(state -> { Installed plugin = state.plugins.stream().filter(p -> p.entry.id.equals(id)).findFirst().orElseThrow(() -> new IOException("Plugin is no longer installed")); plugin.enabled = enabled; });
    }
    void remove(String id) throws Exception {
        // Loaded jars may be locked on Windows. Removing registration is immediate;
        // files remain cached and are no longer loaded on the next client start.
        change(state -> state.plugins.removeIf(p -> p.entry.id.equals(id)));
    }
    /** Install the advertised included plugin once; a subsequent user removal is respected. */
    void installDefaults(Catalog.Source source, Path bundledHub) throws Exception {
        Path initialized = root.resolve("defaults-initialized");
        if (Files.isRegularFile(initialized)) return;
        for (Catalog.Entry entry : source.catalog.plugins) {
            if (!entry.installByDefault || read().plugins.stream().anyMatch(p -> p.entry.id.equals(entry.id))) continue;
            Path bundled = bundledHub.resolve("plugins/" + entry.id + "-" + entry.version + ".jar");
            if (Files.isRegularFile(bundled) && FilesSupport.sha256(bundled).equals(entry.sha256)) {
                Catalog.Entry local = new Gson().fromJson(new Gson().toJson(entry), Catalog.Entry.class);
                local.url = "plugins/" + bundled.getFileName();
                install(new Catalog.Source(source.catalog, bundledHub.resolve("catalog.json").toUri()), local);
            } else install(source, entry);
            if (!entry.defaultEnabled) enabled(entry.id, false);
        }
        FilesSupport.atomicWrite(initialized, new byte[]{1});
    }
    List<Catalog.Entry> updateInstalled(Catalog.Source source) throws Exception {
        return updateInstalled(source, null);
    }
    List<Catalog.Entry> updateInstalledStrict(Catalog.Source source) throws Exception {
        return updateInstalled(source, null, true);
    }
    List<Catalog.Entry> updateInstalled(Catalog.Source source, LivePlugins live) throws Exception {
        return updateInstalled(source, live, false);
    }
    private List<Catalog.Entry> updateInstalled(Catalog.Source source, LivePlugins live, boolean strict) throws Exception {
        Map<String, Installed> installed = new HashMap<>();
        for (Installed plugin : read().plugins) installed.put(plugin.entry.id, plugin);
        List<Catalog.Entry> updated = new ArrayList<>();
        for (Catalog.Entry entry : source.catalog.plugins) {
            Installed previous = installed.get(entry.id);
            if (previous == null || (entry.sha256.equals(previous.rejectedHash)&&entry.version.equals(previous.rejectedVersion)) || Updates.compare(entry.version, previous.entry.version) <= 0) continue;
            try {
                install(source, entry, true, live);
                if (read().plugins.stream().anyMatch(p -> p.entry.id.equals(entry.id) && p.entry.version.equals(entry.version))) updated.add(entry);
            } catch (Exception failure) {
                if (strict) throw new IOException("Could not update " + entry.name + ". Please retry before starting the client.", failure);
                // Keep the last verified version usable if a download is unavailable or invalid.
                System.err.println("Moonga plugin update unavailable: " + entry.id + " (" + failure.getClass().getSimpleName() + ").");
            }
        }
        return updated;
    }
    List<Installed> enabledPlugins() throws Exception {
        return enabledPlugins(Catalog.load());
    }
    List<Installed> enabledPlugins(Catalog.Source catalog) throws Exception {
        List<Installed> result = new ArrayList<>();
        Set<String> offered = new HashSet<>();
        for (Catalog.Entry entry : catalog.catalog.plugins) offered.add(entry.id);
        for (Installed p : read().plugins) if (p.enabled && offered.contains(p.entry.id)) {
            FilesSupport.verify(jar(p.entry), p.entry.sha256); result.add(p);
        }
        return result;
    }
    interface Activation { void start(Catalog.Entry entry,boolean enabled) throws Exception; }
    /** Each plugin is isolated: failure restores its previous verified artifact or disables it. */
    List<String> activateInstalled(Activation activation) throws Exception {
        return activateInstalled(Catalog.load(),activation);
    }
    List<String> activateInstalled(Catalog.Source catalog,Activation activation) throws Exception {
        Set<String> offered=new HashSet<>();for(Catalog.Entry entry:catalog.catalog.plugins)offered.add(entry.id);
        List<String> notices=new ArrayList<>();
        for(Installed installed:read().plugins) {
            if(!offered.contains(installed.entry.id))continue;
            if(installed.entry.sha256.equals(installed.rejectedHash)&&installed.entry.version.equals(installed.rejectedVersion))continue;
            try {
                FilesSupport.verify(jar(installed.entry),installed.entry.sha256);activation.start(installed.entry,installed.enabled);
                if(installed.pendingActivation)change(state->{for(Installed current:state.plugins)if(current.entry.id.equals(installed.entry.id)&&current.entry.sha256.equals(installed.entry.sha256))current.pendingActivation=false;});
            }
            catch(Exception|LinkageError failure) {
                Catalog.Entry failed=installed.entry;
                boolean restored=false;
                if(installed.previous!=null)try {
                    FilesSupport.verify(jar(installed.previous),installed.previous.sha256);
                    activation.start(installed.previous,installed.enabled);restored=true;
                }catch(Exception|LinkageError recoveryFailure){failure.addSuppressed(recoveryFailure);}
                final boolean recovered=restored;
                String message=failed.name+": "+(restored?"restored previous version "+installed.previous.version:"could not load and was disabled")+". The failed release will not be retried automatically.";
                change(state->{
                    Installed current=state.plugins.stream().filter(p->p.entry.id.equals(failed.id)).findFirst().orElse(null);
                    if(current==null||!current.entry.sha256.equals(failed.sha256))return;
                    current.rejectedHash=failed.sha256;current.rejectedVersion=failed.version;current.recoveryMessage=message;
                    current.pendingActivation=false;
                    if(recovered){current.entry=installed.previous;current.previous=null;}else current.enabled=false;
                });
                notices.add(message);
                org.slf4j.LoggerFactory.getLogger(PluginStore.class).warn("Moonga plugin activation failed: " + failed.id,failure);
            }
        }
        return notices;
    }
}
