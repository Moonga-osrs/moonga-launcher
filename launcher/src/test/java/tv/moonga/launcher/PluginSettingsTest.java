package tv.moonga.launcher;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import org.junit.Test;
import static org.mockito.Mockito.*;
import static org.junit.Assert.*;
public class PluginSettingsTest {
 private static class PluginList {
  boolean rebuilt;
  private void rebuildPluginList(){rebuilt=true;}
 }
 private static class Panel {
  private final PluginList pluginListPanel=new PluginList();
  Plugin selected; String filter;
  public void openConfigurationPanel(Plugin plugin){assertTrue("Rebuild stale native list before looking up an instance",pluginListPanel.rebuilt);selected=plugin;} public void openWithFilter(String text){assertTrue(pluginListPanel.rebuilt);filter=text;}
 }
 private static class Configuration {
  private final NavigationButton navButton=NavigationButton.builder().tooltip("Configuration").build();
  private final Panel topLevelConfigPanel=new EnhancedPanel();
 }
 private static class EnhancedPanel extends Panel {}
 private static class EnhancedConfiguration extends Configuration {}
 @Test public void opensExistingConfigurationTabForExactPluginOnEdt() throws Exception {
  Configuration config=new EnhancedConfiguration();ClientToolbar toolbar=mock(ClientToolbar.class);Plugin target=mock(Plugin.class);
  SwingUtilities.invokeAndWait(()->{try{PluginSettings.open(config,toolbar,target);}catch(Exception e){throw new RuntimeException(e);}});
  verify(toolbar).openPanel(config.navButton);verify(toolbar,never()).addNavigation(any());assertSame(target,config.topLevelConfigPanel.selected);
 }
 @Test public void pluginWithoutConfigurationOpensFilteredList() throws Exception {
  Configuration config=new EnhancedConfiguration();ClientToolbar toolbar=mock(ClientToolbar.class);Plugin target=mock(Plugin.class);
  SwingUtilities.invokeAndWait(()->{try{PluginSettings.open(config,toolbar,target,false);}catch(Exception e){throw new RuntimeException(e);}});
  verify(toolbar).openPanel(config.navButton);assertNotNull(config.topLevelConfigPanel.filter);assertNull(config.topLevelConfigPanel.selected);
 }
 @Test public void incompatibleRuneLiteConfigurationReportsClearError() throws Exception {
  SwingUtilities.invokeAndWait(()->assertThrows(java.io.IOException.class,()->PluginSettings.open(new Object(),mock(ClientToolbar.class),mock(Plugin.class))));
 }
 @Test public void rejectsOpeningOffTheEdt(){assertThrows(IllegalStateException.class,()->PluginSettings.open(null,null,null));}
}
