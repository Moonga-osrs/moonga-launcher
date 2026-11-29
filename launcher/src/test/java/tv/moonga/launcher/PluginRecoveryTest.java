package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class PluginRecoveryTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    private Catalog.Source source;
    private PluginStore store;
    private Catalog.Entry latest,old;
    @Before public void setup() throws Exception {
        source=Catalog.bundled();latest=source.catalog.plugins.get(0);
        old=new Gson().fromJson(new Gson().toJson(latest),Catalog.Entry.class);old.version="0.0.1";
        store=new PluginStore(temporary.newFolder().toPath());store.install(source,old);
        store.activateInstalled((entry,enabled)->{});
        store.updateInstalledStrict(source);
    }
    @Test public void failedActivationRestoresOldArtifactAndRejectsOnlyFailedRelease() throws Exception {
        List<String> activated=new ArrayList<>();
        List<String> notices=store.activateInstalled((entry,enabled)->{activated.add(entry.version);if(entry.version.equals(latest.version))throw new IOException("Fixture failed");});
        assertEquals(Arrays.asList(latest.version,old.version),activated);assertEquals(1,notices.size());
        PluginStore.Installed saved=store.read().plugins.get(0);
        assertEquals(old.version,saved.entry.version);assertTrue(saved.enabled);assertNotNull(saved.recoveryMessage);
        assertTrue(Files.isRegularFile(store.jar(latest)));assertTrue(store.updateInstalledStrict(source).isEmpty());
        activated.clear();store.activateInstalled((entry,enabled)->activated.add(entry.version));assertEquals(Collections.singletonList(old.version),activated);
    }
    @Test public void bothBrokenVersionsDisableOnlyAffectedPlugin() throws Exception {
        Catalog.Entry other=source.catalog.plugins.get(1);store.install(source,other);
        List<String> working=new ArrayList<>();
        assertEquals(1,store.activateInstalled((entry,enabled)->{if(entry.id.equals(latest.id))throw new IOException("Broken");working.add(entry.id);}).size());
        assertFalse(store.read().plugins.stream().filter(p->p.entry.id.equals(latest.id)).findFirst().get().enabled);
        assertEquals(Collections.singletonList(other.id),working);
        store.activateInstalled((entry,enabled)->assertNotEquals("Quarantined release must not be retried",latest.id,entry.id));
    }
    @Test public void successKeepsRecoveryArtifactAndClearsPendingFlag() throws Exception {
        store.activateInstalled((entry,enabled)->{});
        PluginStore.Installed saved=store.read().plugins.get(0);
        assertEquals(latest.version,saved.entry.version);assertEquals(old.version,saved.previous.version);assertFalse(saved.pendingActivation);
    }
    @Test public void explicitRetryCanReplaceQuarantineWithoutLosingDisabledChoice() throws Exception {
        store.activateInstalled((entry,enabled)->{throw new IOException("Broken");});
        store.install(source,latest);
        assertNull(store.read().plugins.get(0).rejectedHash);assertFalse(store.read().plugins.get(0).enabled);
        store.activateInstalled((entry,enabled)->assertFalse(enabled));
    }
    @Test public void launcherPayloadPreflightUsesIsolatedDataAndRejectsBrokenPayload() throws Exception {
        Path scratch=temporary.newFolder().toPath();
        PayloadVerifier.verify(AppConfig.INSTANCE.installDir,scratch);
        assertTrue(Files.isRegularFile(scratch.resolve("verification.log")));
        assertThrows(IOException.class,()->PayloadVerifier.verify(temporary.newFolder().toPath(),temporary.newFolder().toPath()));
    }
}
