package tv.moonga.launcher;

import java.lang.reflect.Field;
import java.net.URLClassLoader;
import java.util.Collections;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class HubStateTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    private static Field field(String name) throws Exception {Field field=LibraryPanel.class.getDeclaredField(name);field.setAccessible(true);return field;}
    @Test public void externalRuneLiteToggleUpdatesHubAndPersistsAcrossRestart() throws Exception {
        Catalog.Source source=Catalog.bundled();Catalog.Entry entry=source.catalog.plugins.get(0);
        PluginStore store=new PluginStore(temporary.newFolder().toPath());store.install(source,entry);
        try(URLClassLoader loader=new URLClassLoader(new java.net.URL[]{store.jar(entry).toUri().toURL()},getClass().getClassLoader())) {
            Plugin plugin=Class.forName(entry.entryClass,true,loader).asSubclass(Plugin.class).getDeclaredConstructor().newInstance();
            PluginManager manager=mock(PluginManager.class);when(manager.getPlugins()).thenReturn(Collections.singletonList(plugin));when(manager.isPluginEnabled(plugin)).thenReturn(true);
            LibraryPanel[] panel={null};SwingUtilities.invokeAndWait(()->panel[0]=new LibraryPanel(true,new LivePlugins(manager)));
            boolean[] busy={true};long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
            while(busy[0]&&System.nanoTime()<deadline){SwingUtilities.invokeAndWait(()->{try{busy[0]=field("busy").getBoolean(panel[0]);}catch(Exception e){throw new RuntimeException(e);}});if(busy[0])Thread.sleep(10);}
            assertFalse("Catalog load did not complete",busy[0]);
            SwingUtilities.invokeAndWait(()->{try{field("store").set(panel[0],store);field("installed").set(panel[0],store.read().plugins);}catch(Exception e){throw new RuntimeException(e);}});
            when(manager.isPluginEnabled(plugin)).thenReturn(false);
            SwingUtilities.invokeAndWait(()->panel[0].pluginStateChanged());SwingUtilities.invokeAndWait(()->{});
            assertFalse(store.read().plugins.get(0).enabled);
            when(manager.isPluginEnabled(plugin)).thenReturn(true);
            SwingUtilities.invokeAndWait(()->panel[0].pluginStateChanged());SwingUtilities.invokeAndWait(()->{});
            assertTrue(store.read().plugins.get(0).enabled);
        }
    }
}
