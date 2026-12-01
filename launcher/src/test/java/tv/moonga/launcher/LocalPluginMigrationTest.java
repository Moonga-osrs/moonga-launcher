package tv.moonga.launcher;
import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
public class LocalPluginMigrationTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @Test public void privatePluginSurvivesOnlineCatalogAndBootstrapChanges() throws Exception {
        Path data=temporary.newFolder().toPath(); Catalog.Source fixture=Catalog.bundled();
        Catalog.Entry local=copy(fixture.catalog.plugins.get(0));local.id="private-example";
        PluginStore store=new PluginStore(data);store.install(fixture,local);store.enabled(local.id,false);
        write(data,local);
        Catalog.Source primary=new Catalog.Source(new Catalog(),java.net.URI.create("https://example.invalid/catalog.json"));
        primary.catalog.schemaVersion=1;primary.catalog.plugins=new ArrayList<>();
        Catalog.Source merged=Catalog.withLocalPlugins(primary,data);
        assertEquals(1,merged.catalog.plugins.size());
        assertEquals(store.jar(local).toUri(),merged.download(local));
        assertFalse(store.read().plugins.get(0).enabled);
        store.enabled(local.id,true);
        assertEquals(1,store.enabledPlugins(merged).size());
        List<String> loaded=new ArrayList<>();store.activateInstalled(merged,(entry,enabled)->loaded.add(entry.id));
        assertEquals(Collections.singletonList(local.id),loaded);
        store.remove(local.id);store.installDefaults(merged,data.resolve("absent-bundle"));
        assertTrue(store.read().plugins.isEmpty());
        store.install(merged,local); assertEquals(1,store.read().plugins.size());
    }
    @Test public void signedPublicEntryWinsOverPreservedOldMetadata() throws Exception {
        Path data=temporary.newFolder().toPath();Catalog.Source primary=Catalog.bundled();
        Catalog.Entry old=copy(primary.catalog.plugins.get(0));old.version="0.0.1";write(data,old);
        Catalog.Source merged=Catalog.withLocalPlugins(primary,data);
        assertEquals(primary.catalog.plugins.size(),merged.catalog.plugins.size());
        assertSame(primary.catalog.plugins.get(0),merged.catalog.plugins.get(0));
    }
    @Test public void noPersonalCatalogLeavesNormalFeedUntouchedAndMissingJarsFailClearly() throws Exception {
        Path data=temporary.newFolder().toPath();Catalog.Source primary=Catalog.bundled();
        assertSame(primary,Catalog.withLocalPlugins(primary,data));
        Catalog.Entry local=copy(primary.catalog.plugins.get(0));local.id="missing-local";write(data,local);
        assertThrows(java.io.IOException.class,()->Catalog.withLocalPlugins(primary,data));
    }
    private Catalog.Entry copy(Catalog.Entry entry){return new Gson().fromJson(new Gson().toJson(entry),Catalog.Entry.class);}
    private void write(Path data,Catalog.Entry entry)throws Exception{
        Catalog catalog=new Catalog();catalog.schemaVersion=1;catalog.plugins=Collections.singletonList(entry);
        Files.writeString(data.resolve("local-plugins.json"),new Gson().toJson(catalog));
    }
}
