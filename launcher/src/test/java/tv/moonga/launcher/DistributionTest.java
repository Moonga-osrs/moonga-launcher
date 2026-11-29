package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.*;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.channels.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import net.runelite.client.plugins.Plugin;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class DistributionTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @Test public void signedFeedRejectsChangedContentAndWrongKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair(); byte[] data = "{\"schemaVersion\":1}".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA"); signer.initSign(pair.getPrivate()); signer.update(data);
        byte[] signature = Base64.getEncoder().encode(signer.sign());
        SignedFeed.verify(data, signature, pair.getPublic());
        assertThrows(Exception.class, () -> SignedFeed.verify("changed".getBytes(StandardCharsets.UTF_8), signature, pair.getPublic()));
        assertThrows(Exception.class, () -> SignedFeed.verify(data, signature, generator.generateKeyPair().getPublic()));
    }
    @Test public void installRealPluginVerifyClassAndPersistDisableRemove() throws Exception {
        Catalog.Source source = Catalog.bundled();
        PluginStore store = new PluginStore(temporary.newFolder().toPath());
        Catalog.Entry entry = source.catalog.plugins.get(0);
        store.install(source, entry);
        assertEquals(1, store.enabledPlugins().size());
        try (URLClassLoader loader = new URLClassLoader(new java.net.URL[]{store.jar(entry).toUri().toURL()}, getClass().getClassLoader())) {
            Class<?> type = loader.loadClass(entry.entryClass);
            assertTrue(Plugin.class.isAssignableFrom(type));
        }
        store.enabled(entry.id, false); assertTrue(store.enabledPlugins().isEmpty());
        store.enabled(entry.id, true); assertEquals(1, store.enabledPlugins().size());
        store.remove(entry.id); assertTrue(store.read().plugins.isEmpty());
    }
    @Test public void corruptedDownloadDoesNotRegisterPlugin() throws Exception {
        Catalog.Source bundled = Catalog.bundled();
        Catalog.Entry entry = new Gson().fromJson(new Gson().toJson(bundled.catalog.plugins.get(0)), Catalog.Entry.class);
        entry.sha256 = "0".repeat(64);
        PluginStore store = new PluginStore(temporary.newFolder().toPath());
        assertThrows(IOException.class, () -> store.install(bundled, entry));
        assertTrue(store.read().plugins.isEmpty());
    }
    @Test public void freshInstallNeverDownloadsOrEnablesPlugins() throws Exception {
        PluginStore store = new PluginStore(temporary.newFolder().toPath());
        assertTrue(store.updateInstalled(Catalog.bundled()).isEmpty());
        assertTrue(store.read().plugins.isEmpty());
        assertTrue(store.enabledPlugins().isEmpty());
    }
    @Test public void differentBuildVersionStillLoadsWithoutLosingSettings() throws Exception {
        Catalog.Source source=Catalog.bundled();PluginStore store=new PluginStore(temporary.newFolder().toPath());
        Catalog.Entry entry=source.catalog.plugins.get(0);store.install(source,entry);
        Path state=store.jar(entry).getParent().getParent().getParent().resolve("plugins.json");
        Files.writeString(state,Files.readString(state).replace(entry.runeliteVersion,"0.0.1"));
        assertEquals(1, store.enabledPlugins().size());
        assertTrue(store.read().plugins.get(0).enabled);
        assertEquals("0.0.1",store.read().plugins.get(0).entry.runeliteVersion);
    }
    @Test public void corruptedInstalledJarBlocksLoading() throws Exception {
        Catalog.Source bundled = Catalog.bundled(); Catalog.Entry entry = bundled.catalog.plugins.get(0);
        PluginStore store = new PluginStore(temporary.newFolder().toPath()); store.install(bundled, entry);
        Files.writeString(store.jar(entry), "corrupted");
        assertThrows(IOException.class, store::enabledPlugins);
    }
    @Test public void automaticUpdatesPreserveDisabledStateAndDoNotInstallOtherPlugins() throws Exception {
        Catalog.Source source = Catalog.bundled();
        Catalog.Entry entry = new Gson().fromJson(new Gson().toJson(source.catalog.plugins.get(0)), Catalog.Entry.class);
        String latestVersion = entry.version; entry.version = "0.0.1";
        PluginStore store = new PluginStore(temporary.newFolder().toPath()); store.install(source, entry);
        store.enabled(entry.id, false);
        assertEquals(1, store.updateInstalled(source).size());
        assertEquals(1, store.read().plugins.size());
        assertEquals(latestVersion, store.read().plugins.get(0).entry.version);
        assertFalse(store.read().plugins.get(0).enabled);
        assertTrue(store.updateInstalled(source).isEmpty());
        store.remove(entry.id); assertTrue(store.updateInstalled(source).isEmpty());
        assertTrue(store.read().plugins.isEmpty());
    }
    @Test public void invalidAutomaticUpdateKeepsLastVerifiedVersion() throws Exception {
        Catalog.Source source = Catalog.bundled();
        Catalog.Entry entry = new Gson().fromJson(new Gson().toJson(source.catalog.plugins.get(0)), Catalog.Entry.class);
        entry.version = "0.0.1";
        PluginStore store = new PluginStore(temporary.newFolder().toPath()); store.install(source, entry);
        Catalog bad = Catalog.parse(new Gson().toJson(source.catalog).getBytes(StandardCharsets.UTF_8));
        bad.plugins.get(0).sha256 = "0".repeat(64);
        assertTrue(store.updateInstalled(new Catalog.Source(bad, source.base)).isEmpty());
        assertEquals("0.0.1", store.enabledPlugins().get(0).entry.version);
    }
    @Test public void requiredUpdateFailureBlocksLaunchAndRetainsPreviousArtifact() throws Exception {
        Catalog.Source source=Catalog.bundled();
        Catalog.Entry previous=new Gson().fromJson(new Gson().toJson(source.catalog.plugins.get(0)),Catalog.Entry.class);previous.version="0.0.1";
        PluginStore store=new PluginStore(temporary.newFolder().toPath());store.install(source,previous);
        Catalog bad=Catalog.parse(new Gson().toJson(source.catalog).getBytes(StandardCharsets.UTF_8));bad.plugins.get(0).sha256="0".repeat(64);
        assertThrows(IOException.class,()->store.updateInstalledStrict(new Catalog.Source(bad,source.base)));
        assertEquals("0.0.1",store.read().plugins.get(0).entry.version);assertTrue(Files.exists(store.jar(previous)));
        assertEquals(1,store.updateInstalledStrict(source).size());assertEquals(source.catalog.plugins.get(0).version,store.read().plugins.get(0).entry.version);
    }
    @Test public void differentRuneLiteBuildVersionCanBeInstalled() throws Exception {
        Catalog.Source bundled = Catalog.bundled();
        Catalog.Entry entry = new Gson().fromJson(new Gson().toJson(bundled.catalog.plugins.get(0)), Catalog.Entry.class);
        entry.runeliteVersion = "unsupported";
        PluginStore store = new PluginStore(temporary.newFolder().toPath());
        store.install(bundled, entry);
        assertEquals(1,store.enabledPlugins().size());
    }
    @Test public void concurrentStoreWriterCannotOverwriteState() throws Exception {
        Path root = temporary.newFolder().toPath(); PluginStore store = new PluginStore(root);
        try (FileChannel channel = FileChannel.open(root.resolve("plugins.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE); FileLock lock = channel.lock()) {
            assertThrows(IOException.class, () -> store.remove("npc-mute"));
        }
        assertFalse(Files.exists(root.resolve("plugins.json")));
    }
    @Test public void catalogRejectsDuplicateIdsAndPathTraversal() throws Exception {
        Catalog.Source bundled = Catalog.bundled();
        Catalog catalog = Catalog.parse(new Gson().toJson(bundled.catalog).getBytes(StandardCharsets.UTF_8));
        catalog.plugins.add(catalog.plugins.get(0));
        assertThrows(IOException.class, () -> Catalog.parse(new Gson().toJson(catalog).getBytes(StandardCharsets.UTF_8)));
        Catalog.Entry entry = bundled.catalog.plugins.get(0); entry.url = "../../outside.jar";
        assertThrows(IOException.class, () -> bundled.download(entry));
    }
    @Test public void transportRejectsInsecureAndCredentialBearingUrls() {
        for (String url : new String[]{"http://example.com", "https://user:secret@example.com/a", "file:///tmp/a", "https://example.com/a#fragment"})
            assertThrows(IOException.class, () -> AppConfig.https(url));
    }
    @Test public void updateArchiveCannotEscapeDestination() throws Exception {
        Path archive = temporary.newFile().toPath(), destination = temporary.newFolder().toPath();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive))) { out.putNextEntry(new ZipEntry("../escape.txt")); out.write(1); out.closeEntry(); }
        assertThrows(IOException.class, () -> Updates.extract(archive, destination));
        assertFalse(Files.exists(destination.getParent().resolve("escape.txt")));
    }
    @Test public void updateArchivePreservesValidPayloadAndRejectsDuplicateTargets() throws Exception {
        Path archive = temporary.newFile().toPath(), destination = temporary.newFolder().toPath();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive))) { out.putNextEntry(new ZipEntry("release/lib/test.jar")); out.write(new byte[]{1,2}); out.closeEntry(); }
        Updates.extract(archive, destination); assertArrayEquals(new byte[]{1,2}, Files.readAllBytes(destination.resolve("release/lib/test.jar")));
        Path duplicate = temporary.newFile().toPath();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(duplicate))) {
            out.putNextEntry(new ZipEntry("same.txt")); out.write(1); out.closeEntry();
            out.putNextEntry(new ZipEntry("folder/../same.txt")); out.write(2); out.closeEntry();
        }
        assertThrows(IOException.class, () -> Updates.extract(duplicate, temporary.newFolder().toPath()));
    }
    @Test public void releaseVersionsAreNumericAndRejectPaths() throws Exception {
        assertTrue(Updates.compare("0.10.0", "0.9.0") > 0);
        assertEquals(0, Updates.compare("1.0.0", "1.0.0"));
        assertThrows(IOException.class, () -> Updates.compare("../1", "1.0.0"));
    }
}
