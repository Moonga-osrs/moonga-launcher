package tv.moonga.launcher;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

/** Local Moonga-only adapter: RuneLite does not expose public settings navigation. */
final class PluginSettings {
 private PluginSettings(){}
  static void open(Object configuration,ClientToolbar toolbar,Plugin target) throws IOException {
  open(configuration,toolbar,target,true);
 }
 static void open(Object configuration,ClientToolbar toolbar,Plugin target,boolean hasConfiguration) throws IOException {
  if(!SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Open settings on the EDT");
  try {
   Field tab=field(configuration.getClass(),"navButton");tab.setAccessible(true);
   Field panelField=field(configuration.getClass(),"topLevelConfigPanel");panelField.setAccessible(true);
   Object panel=panelField.get(configuration);NavigationButton navigation=(NavigationButton)tab.get(configuration);
   if(panel==null||navigation==null)throw new IOException("RuneLite configuration is not ready yet.");
   Field listField=field(panel.getClass(),"pluginListPanel");listField.setAccessible(true);
   Object list=listField.get(panel);
   Method rebuild=method(list.getClass(),"rebuildPluginList");rebuild.setAccessible(true);rebuild.invoke(list);
      Method open=method(panel.getClass(),hasConfiguration?"openConfigurationPanel":"openWithFilter",hasConfiguration?Plugin.class:String.class);open.setAccessible(true);
   toolbar.openPanel(navigation);
   if(hasConfiguration)open.invoke(panel,target);
   else {
    net.runelite.client.plugins.PluginDescriptor descriptor=target.getClass().getAnnotation(net.runelite.client.plugins.PluginDescriptor.class);
    open.invoke(panel,descriptor==null?target.getClass().getSimpleName():descriptor.name());
   }
  }catch(ReflectiveOperationException|RuntimeException e){throw new IOException("Could not open plugin settings. See the client log for details.",e);}
 }
 private static Field field(Class<?> type,String name) throws NoSuchFieldException {
  for(Class<?> current=type;current!=null;current=current.getSuperclass()) {
   try{return current.getDeclaredField(name);}catch(NoSuchFieldException ignored){}
  }
  throw new NoSuchFieldException(name);
 }
 private static Method method(Class<?> type,String name,Class<?>... arguments) throws NoSuchMethodException {
  for(Class<?> current=type;current!=null;current=current.getSuperclass()) {
   try{return current.getDeclaredMethod(name,arguments);}catch(NoSuchMethodException ignored){}
  }
  throw new NoSuchMethodException(name);
 }
}
