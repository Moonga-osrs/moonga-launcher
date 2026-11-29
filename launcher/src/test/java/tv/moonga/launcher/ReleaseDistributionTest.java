package tv.moonga.launcher;

import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.jar.JarFile;
import net.runelite.client.plugins.Plugin;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ReleaseDistributionTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void onlyDeclaredPluginsAndAnonymousArtifactsAreReleased() throws Exception {
        Path release = Path.of(System.getProperty("moonga.releaseDir"));
        Catalog catalog = Catalog.parse(java.nio.file.Files.readAllBytes(release.resolve("hub/catalog.json")));
        java.util.Set<String> actual = new java.util.HashSet<>();
        for (Catalog.Entry entry : catalog.plugins) {
            actual.add(entry.id);
            if (entry.id.equals("character-select")) assertTrue(entry.installByDefault);
            assertTrue(entry.url.startsWith("https://github.com/"));
            Path jar = release.resolve("hub/plugins/" + entry.id + "-" + entry.version + ".jar"); FilesSupport.verify(jar, entry.sha256);
            try (JarFile archive = new JarFile(jar.toFile())) {
                assertNotNull(archive.getJarEntry(entry.entryClass.replace('.', '/') + ".class"));
                assertNull(archive.getJarEntry("net/runelite/client/RuneLite.class"));
                assertNull(archive.getJarEntry("credentials.properties"));
            }
        }
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(System.getProperty("moonga.expectedPlugins").split(","))), actual);
        assertFalse(java.nio.file.Files.exists(release.resolve("hub/local-catalog.json")));
    }
}
