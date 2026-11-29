package tv.moonga.launcher;
import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
public class OnlineCatalogActivationTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @Test public void pluginAddedAfterBootstrapCanLoadFromCurrentCatalog() throws Exception {
        Catalog.Source bundled=Catalog.bundled();
        Catalog.Entry added=new Gson().fromJson(new Gson().toJson(bundled.catalog.plugins.get(0)),Catalog.Entry.class);
        added.id="new-after-release";added.name="Synthetic new plugin";added.installByDefault=false;
        PluginStore store=new PluginStore(temporary.newFolder().toPath());store.install(bundled,added);
        assertTrue(store.enabledPlugins(bundled).isEmpty());
        Catalog current=new Catalog();current.schemaVersion=1;current.plugins=Collections.singletonList(added);
        Catalog.Source online=new Catalog.Source(current,bundled.base);
        assertEquals(1,store.enabledPlugins(online).size());
        List<String> activated=new ArrayList<>();
        assertTrue(store.activateInstalled(online,(entry,enabled)->activated.add(entry.id)).isEmpty());
        assertEquals(Collections.singletonList("new-after-release"),activated);
    }
}
