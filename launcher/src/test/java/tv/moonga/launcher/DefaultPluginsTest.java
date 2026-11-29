package tv.moonga.launcher;
import java.nio.file.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
public class DefaultPluginsTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @Test public void includedSelectorInstallsOfflineOnceAndRemovalIsRespected() throws Exception {
        Catalog.Source source = Catalog.bundled();
        PluginStore store = new PluginStore(temporary.newFolder().toPath());
        store.installDefaults(source, Path.of(System.getProperty("moonga.releaseDir"), "hub"));
        assertEquals(1, store.read().plugins.size());
        assertEquals("character-select", store.read().plugins.get(0).entry.id);
        assertTrue(store.read().plugins.get(0).enabled);
        store.remove("character-select");
        store.installDefaults(source, Path.of(System.getProperty("moonga.releaseDir"), "hub"));
        assertTrue(store.read().plugins.isEmpty());
    }
    @Test public void defaultsDoNotReenableAnExistingDisabledPlugin() throws Exception {
        Catalog.Source source=Catalog.bundled();PluginStore store=new PluginStore(temporary.newFolder().toPath());
        Catalog.Entry selector=source.catalog.plugins.stream().filter(p->p.id.equals("character-select")).findFirst().get();
        store.install(source,selector);store.enabled(selector.id,false);
        store.installDefaults(source,Path.of(System.getProperty("moonga.releaseDir"),"hub"));
        assertFalse(store.read().plugins.get(0).enabled);
    }
}
