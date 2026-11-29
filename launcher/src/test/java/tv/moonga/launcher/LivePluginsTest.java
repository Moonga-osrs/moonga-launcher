package tv.moonga.launcher;

import java.util.*;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class LivePluginsTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    @PluginDescriptor(name = "Lifecycle fixture")
    public static class Fixture extends Plugin {}
    private PluginManager manager;
    private LivePlugins live;
    private Fixture fixture;
    private Catalog.Entry entry;
    private PluginStore store;
    @Before public void setup() throws Exception {
        manager = mock(PluginManager.class); live = new LivePlugins(manager); fixture = new Fixture();
        when(manager.startPlugin(any())).thenReturn(true);
        when(manager.getPlugins()).thenReturn(Collections.emptyList());
        when(manager.loadPlugins(anyList(), isNull())).thenReturn(Collections.singletonList(fixture));
        Catalog.Source source = Catalog.bundled(); entry = source.catalog.plugins.get(0);
        store = new PluginStore(temporary.newFolder().toPath()); store.install(source, entry);
    }
    @Test public void installStartsOnEdtWithDefaultConfiguration() throws Exception {
        doAnswer(call -> { assertTrue(SwingUtilities.isEventDispatchThread()); return true; }).when(manager).startPlugin(fixture);
        live.install(store, entry);
        verify(manager).loadDefaultPluginConfiguration(Collections.singletonList(fixture));
        verify(manager).setPluginEnabled(fixture, true); verify(manager).startPlugin(fixture);
    }
    @Test public void successfulLiveInstallNotifiesNativeSettingsList() throws Exception {
        net.runelite.client.eventbus.EventBus bus=mock(net.runelite.client.eventbus.EventBus.class);
        new LivePlugins(manager,bus).install(store,entry);
        verify(bus).post(any(net.runelite.client.events.ExternalPluginsChanged.class));
    }
    @Test public void disabledInstallDoesNotStartPlugin() throws Exception {
        store.enabled(entry.id, false); live.install(store, entry);
        verify(manager).setPluginEnabled(fixture, false); verify(manager, never()).startPlugin(any());
    }
    @Test public void disableAndRemoveUseEdtAndLeaveOtherPluginsAlone() throws Exception {
        entry.entryClass = Fixture.class.getName();
        Plugin unrelated = mock(Plugin.class); when(manager.getPlugins()).thenReturn(Arrays.asList(fixture, unrelated));
        doAnswer(call -> { assertTrue(SwingUtilities.isEventDispatchThread()); return true; }).when(manager).stopPlugin(fixture);
        live.enabled(store, entry, false); live.remove(entry);
        verify(manager).setPluginEnabled(fixture, false); verify(manager).remove(fixture);
        verify(manager, never()).stopPlugin(unrelated); verify(manager, never()).remove(unrelated);
    }
    @Test public void failedStartupCleansUpRegistration() throws Exception {
        when(manager.startPlugin(fixture)).thenThrow(new PluginInstantiationException(new Exception("fixture failure")));
        assertThrows(java.io.IOException.class, () -> live.install(store, entry));
        verify(manager).stopPlugin(fixture); verify(manager).remove(fixture);
    }
    @Test public void updateStopsOldInstanceBeforeStartingReplacement() throws Exception {
        try (java.net.URLClassLoader oldLoader = new java.net.URLClassLoader(new java.net.URL[]{store.jar(entry).toUri().toURL()}, Main.class.getClassLoader())) {
            Plugin old = Class.forName(entry.entryClass, true, oldLoader).asSubclass(Plugin.class).getDeclaredConstructor().newInstance();
            when(manager.getPlugins()).thenReturn(Collections.singletonList(old));
            when(manager.isPluginEnabled(old)).thenReturn(true);
            live.install(store, entry);
            org.mockito.InOrder order = inOrder(manager);
            order.verify(manager).stopPlugin(old); order.verify(manager).remove(old);
            order.verify(manager).loadPlugins(anyList(), isNull()); order.verify(manager).loadDefaultPluginConfiguration(anyList());
            order.verify(manager).setPluginEnabled(fixture, true); order.verify(manager).startPlugin(fixture);
        }
    }
    @Test public void failedLiveUpdateRestoresOldInstanceAndDiskRegistration() throws Exception {
        Catalog.Source source = Catalog.bundled();
        Catalog.Entry oldEntry = new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(entry), Catalog.Entry.class);
        oldEntry.version = "0.0.1";
        PluginStore previousStore = new PluginStore(temporary.newFolder().toPath());
        previousStore.install(source, oldEntry);
        try (java.net.URLClassLoader oldLoader = new java.net.URLClassLoader(new java.net.URL[]{previousStore.jar(oldEntry).toUri().toURL()}, Main.class.getClassLoader())) {
            Plugin old = Class.forName(entry.entryClass, true, oldLoader).asSubclass(Plugin.class).getDeclaredConstructor().newInstance();
            List<Plugin> registered = new ArrayList<>(Collections.singletonList(old));
            when(manager.getPlugins()).thenAnswer(call -> registered);
            doAnswer(call -> { registered.remove(call.getArgument(0)); return null; }).when(manager).remove(any());
            doAnswer(call -> { registered.add(call.getArgument(0)); return null; }).when(manager).add(any());
            when(manager.isPluginEnabled(old)).thenReturn(true);
            when(manager.isPluginActive(old)).thenReturn(true, false);
            when(manager.startPlugin(fixture)).thenThrow(new PluginInstantiationException(new Exception("replacement failed")));
            assertTrue(previousStore.updateInstalled(source, live).isEmpty());
            assertEquals("0.0.1", previousStore.read().plugins.get(0).entry.version);
            assertTrue(registered.contains(old));
            verify(manager).startPlugin(old);
            verify(manager).remove(fixture);
        }
    }
    @Test public void liveUpdatePreservesRuneLiteDisabledSetting() throws Exception {
        try (java.net.URLClassLoader oldLoader = new java.net.URLClassLoader(new java.net.URL[]{store.jar(entry).toUri().toURL()}, Main.class.getClassLoader())) {
            Plugin old = Class.forName(entry.entryClass, true, oldLoader).asSubclass(Plugin.class).getDeclaredConstructor().newInstance();
            when(manager.getPlugins()).thenReturn(Collections.singletonList(old));
            when(manager.isPluginEnabled(old)).thenReturn(false);
            store.install(Catalog.bundled(), entry, live);
            verify(manager).setPluginEnabled(fixture, false);
            verify(manager, never()).startPlugin(fixture);
            assertFalse(store.read().plugins.get(0).enabled);
        }
    }
    @Test public void rejectsModifiedJarBeforeLoadingClasses() throws Exception {
        java.nio.file.Files.write(store.jar(entry), new byte[]{1, 2, 3});
        assertThrows(java.io.IOException.class, () -> live.install(store, entry));
        verify(manager, never()).loadPlugins(anyList(), any());
    }
}
