package tv.moonga.launcher;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.*;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;

/** Runs explicit hub changes through RuneLite's normal plugin lifecycle. */
final class LivePlugins {
    private final PluginManager manager;
    private final net.runelite.client.eventbus.EventBus eventBus;
    private final Map<String, URLClassLoader> loaders = new HashMap<>();
    LivePlugins(PluginManager manager) { this(manager,null); }
    LivePlugins(PluginManager manager,net.runelite.client.eventbus.EventBus eventBus) { this.manager = manager;this.eventBus=eventBus; }
    private void changed() {if(eventBus!=null)eventBus.post(new net.runelite.client.events.ExternalPluginsChanged());}
    private interface Action { void run() throws Exception; }
    private static void onEdt(Action action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) { action.run(); return; }
        Exception[] failure = new Exception[1];
        SwingUtilities.invokeAndWait(() -> { try { action.run(); } catch (Exception e) { failure[0] = e; } });
        if (failure[0] != null) throw failure[0];
    }
    private List<Plugin> instances(Catalog.Entry entry) {
        List<Plugin> result = new ArrayList<>();
        for (Plugin plugin : manager.getPlugins()) if (plugin.getClass().getName().equals(entry.entryClass)) result.add(plugin);
        return result;
    }
    boolean hasConfiguration(Catalog.Entry entry) {
        return instances(entry).stream().anyMatch(plugin -> manager.getPluginConfigProxy(plugin) != null);
    }
    boolean isEnabled(Catalog.Entry entry,boolean fallback) {
        List<Plugin> plugins=instances(entry);
        return plugins.isEmpty()?fallback:manager.isPluginEnabled(plugins.get(0));
    }
    synchronized void enabled(PluginStore store, Catalog.Entry entry, boolean enabled) throws Exception {
        List<Plugin> plugins = instances(entry);
        if (enabled && plugins.isEmpty()) { install(store, entry); return; }
        onEdt(() -> {
            for (Plugin plugin : plugins) {
                boolean before=manager.isPluginEnabled(plugin);
                try {
                    manager.setPluginEnabled(plugin, enabled);
                    if (enabled) {
                        if(!manager.startPlugin(plugin)&&!manager.isPluginActive(plugin))throw new IOException("RuneLite did not enable this plugin");
                    } else manager.stopPlugin(plugin);
                }catch(Exception failure){manager.setPluginEnabled(plugin,before);throw failure;}
            }
        });
    }
    synchronized void remove(Catalog.Entry entry) throws Exception {
        List<Plugin> plugins = instances(entry);
        onEdt(() -> {
            for (Plugin plugin : plugins) { manager.stopPlugin(plugin); manager.remove(plugin); }
        });
        URLClassLoader loader = loaders.remove(entry.id);
        if (loader != null) loader.close();
        changed();
    }
    synchronized void install(PluginStore store, Catalog.Entry entry) throws Exception {
        boolean enabled = store.read().plugins.stream().filter(p -> p.entry.id.equals(entry.id))
            .findFirst().map(p -> p.enabled).orElse(false);
        install(store, entry, enabled);
    }
    synchronized boolean install(PluginStore store, Catalog.Entry entry, boolean defaultEnabled) throws Exception {
        Catalog.validate(entry);
        FilesSupport.verify(store.jar(entry), entry.sha256);
        URLClassLoader loader = new URLClassLoader(new URL[]{store.jar(entry).toUri().toURL()}, Main.class.getClassLoader());
        URLClassLoader previousLoader = loaders.get(entry.id);
        List<Plugin> previous = instances(entry);
        Map<Plugin, Boolean> enabledBefore = new IdentityHashMap<>();
        Map<Plugin, Boolean> activeBefore = new IdentityHashMap<>();
        List<Plugin> detached = new ArrayList<>();
        List<Plugin> loaded = Collections.emptyList();
        boolean[] enabled = {defaultEnabled};
        try {
            Class<? extends Plugin> type = Class.forName(entry.entryClass, false, loader).asSubclass(Plugin.class);
            onEdt(() -> {
                for (Plugin plugin : previous) {
                    enabledBefore.put(plugin, manager.isPluginEnabled(plugin));
                    activeBefore.put(plugin, manager.isPluginActive(plugin));
                }
                // RuneLite's actual setting wins over the hub's persisted default.
                if (!previous.isEmpty()) enabled[0] = enabledBefore.get(previous.get(0));
                for (Plugin plugin : previous) {
                    detached.add(plugin);
                    manager.stopPlugin(plugin);
                    manager.remove(plugin);
                }
            });
            loaded = manager.loadPlugins(Collections.singletonList(type), null);
            if (loaded.isEmpty()) throw new IOException("RuneLite did not load this plugin");
            manager.loadDefaultPluginConfiguration(loaded);
            List<Plugin> replacement = loaded;
            onEdt(() -> {
                for (Plugin plugin : replacement) {
                    manager.setPluginEnabled(plugin, enabled[0]);
                    if (enabled[0] && !manager.startPlugin(plugin) && !manager.isPluginActive(plugin))
                        throw new IOException("RuneLite did not start this plugin");
                }
            });
            loaders.put(entry.id, loader);
            changed();
        } catch (Exception | LinkageError failure) {
            List<Plugin> cleanup = loaded;
            try { onEdt(() -> {
                for (Plugin plugin : cleanup) {
                    try { manager.stopPlugin(plugin); } finally { manager.remove(plugin); }
                }
            }); } catch (Exception e) { failure.addSuppressed(e); }
            try { onEdt(() -> {
                for (Plugin plugin : detached) {
                    if (!manager.getPlugins().contains(plugin)) manager.add(plugin);
                    manager.setPluginEnabled(plugin, enabledBefore.get(plugin));
                    if (activeBefore.get(plugin) && !manager.isPluginActive(plugin)) manager.startPlugin(plugin);
                }
            }); } catch (Exception e) { failure.addSuppressed(e); }
            try { loader.close(); } catch (IOException e) { failure.addSuppressed(e); }
            throw new IOException("Plugin update failed; the previous version was retained. " + failure.getMessage(), failure);
        }
        // A cache cleanup failure must not roll back a successfully started plugin.
        if (previousLoader != null) try { previousLoader.close(); }
        catch (IOException ignored) { System.err.println("Moonga: old plugin cache could not be closed."); }
        return enabled[0];
    }
}
