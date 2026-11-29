package tv.moonga.launcher;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.*;

@PluginDescriptor(name = "Moonga Plugins", description = "Install plugins from the Moonga Plugin Hub")
public final class HubPlugin extends Plugin {
    @Inject private ClientToolbar toolbar;
    @Inject private net.runelite.client.plugins.PluginManager pluginManager;
    @Inject private net.runelite.client.eventbus.EventBus eventBus;
    private NavigationButton navigation;
    private LibraryPanel library;
    private LivePlugins live;
    @Override protected void startUp() {
        PluginPanel panel = new PluginPanel(false) {};
        live=new LivePlugins(pluginManager,eventBus);
        panel.setLayout(new BorderLayout()); panel.add(library=new LibraryPanel(true, live, this::openSettings), BorderLayout.CENTER);
        BufferedImage icon = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        g.setColor(new Color(44, 190, 172)); g.fillRoundRect(1, 1, 22, 22, 6, 6);
        g.setColor(Color.WHITE); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16)); g.drawString("M", 5, 18); g.dispose();
        navigation = NavigationButton.builder().tooltip("Moonga Plugins").icon(icon).panel(panel).priority(0).build();
        toolbar.addNavigation(navigation);
        library.setStarting(!Boolean.getBoolean("moonga.safeMode"));
        if(!Boolean.getBoolean("moonga.safeMode"))SwingUtilities.invokeLater(()->new javax.swing.SwingWorker<java.util.List<String>,Void>() {
            protected java.util.List<String> doInBackground() throws Exception {
                PluginStore store=new PluginStore(AppConfig.INSTANCE.dataDir);
                return store.activateInstalled((entry,enabled)->live.install(store,entry,enabled));
            }
            protected void done() {
                try {java.util.List<String> notices=get();if(!notices.isEmpty())JOptionPane.showMessageDialog(null,String.join("\n",notices),"Plugin recovery",JOptionPane.WARNING_MESSAGE);}
                catch(Exception error){org.slf4j.LoggerFactory.getLogger(HubPlugin.class).warn("Plugin startup failed",error);JOptionPane.showMessageDialog(null,"Moonga plugins could not start. Open the hub to retry. RuneLite remains available.","Plugin startup",JOptionPane.WARNING_MESSAGE);}
                if(library!=null){library.setStarting(false);library.refresh();}
            }
        }.execute());
    }
    @net.runelite.client.eventbus.Subscribe
    public void onPluginChanged(net.runelite.client.events.PluginChanged event) {
        if(library!=null)library.pluginStateChanged();
    }
    @net.runelite.client.eventbus.Subscribe
    public void onConfigChanged(net.runelite.client.events.ConfigChanged event) {
        if(library!=null&&"runelite".equals(event.getGroup()))library.pluginStateChanged();
    }
    private void openSettings(Catalog.Entry entry) {
        Runnable open = () -> {
            net.runelite.client.plugins.Plugin target = pluginManager.getPlugins().stream()
                .filter(plugin -> plugin.getClass().getName().equals(entry.entryClass)).findFirst().orElse(null);
            net.runelite.client.plugins.Plugin config = pluginManager.getPlugins().stream()
                .filter(plugin -> plugin instanceof net.runelite.client.plugins.config.ConfigPlugin).findFirst().orElse(null);
            if (target == null || config == null) {
                JOptionPane.showMessageDialog(null, "This plugin's settings are not available in this client. Install the plugin or start a new client first.", "Plugin settings", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            try { PluginSettings.open(config, toolbar, target, pluginManager.getPluginConfigProxy(target) != null); }
            catch (java.io.IOException error) { org.slf4j.LoggerFactory.getLogger(HubPlugin.class).warn("Unable to open Moonga plugin settings", error); JOptionPane.showMessageDialog(null, error.getMessage(), "Plugin settings", JOptionPane.ERROR_MESSAGE); }
        };
        if (SwingUtilities.isEventDispatchThread()) open.run(); else SwingUtilities.invokeLater(open);
    }
    @Override protected void shutDown() { if (navigation != null) toolbar.removeNavigation(navigation); navigation = null; }
}
