package tv.moonga.launcher;

import java.awt.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.Plugin;

public final class Main {
    private Main() {}
    public static void main(String[] args) {
        try {
            if (args.length == 1 && "--verify-launcher-update".equals(args[0])) {
                Path selected=Updates.selectPayload();
                System.out.println("Launcher update check: "+(selected.equals(AppConfig.INSTANCE.installDir)?AppConfig.INSTANCE.version:selected.getFileName()));
                System.out.println(Updates.status()); return;
            }
            if (args.length == 1 && "--verify-online-hub".equals(args[0])) {
                Catalog.Source catalog=Catalog.load();
                if(!"https".equals(catalog.base.getScheme()))throw new IOException("The signed online hub was not available.");
                PluginStore store=new PluginStore(AppConfig.INSTANCE.dataDir);
                store.installDefaults(catalog,AppConfig.INSTANCE.installDir.resolve("hub"));
                java.util.List<Catalog.Entry> updated=store.updateInstalledStrict(catalog);
                store.enabledPlugins(catalog);
                System.out.println("Signed online hub verified: "+catalog.catalog.plugins.size()+" available; "+updated.size()+" updated.");
                for(PluginStore.Installed installed:store.read().plugins)
                    System.out.println(installed.entry.id+" "+installed.entry.version+" enabled="+installed.enabled);
                return;
            }
            if (args.length == 1 && "--verify-jagex-import".equals(args[0])) {
                System.out.println("Direct Jagex import verified: " + JagexCharacters.loadFromJagexLauncher().list().size() + " characters available."); return;
            }
            if (args.length == 1 && "--disconnect-jagex-link".equals(args[0])) {
                JagexIntegration.current().disconnect();
                System.out.println("Moonga Jagex link removed. Normal RuneLite startup restored."); return;
            }
            if (args.length > 0 && "--client".equals(args[0])) { client(Arrays.copyOfRange(args, 1, args.length)); return; }
            if (args.length == 1 && "--verify-runtime".equals(args[0])) {
                boolean loaderChecks = ExternalPluginManager.class.desiredAssertionStatus();
                boolean moongaChecks = Main.class.desiredAssertionStatus();
                boolean gpuChecks = Class.forName("net.runelite.client.plugins.gpu.ModelUploader", false, Main.class.getClassLoader()).desiredAssertionStatus();
                if (!loaderChecks || !moongaChecks || gpuChecks) throw new IllegalStateException("Incorrect production assertion flags");
                String selectedVersion = System.getProperty("moonga.runeliteVersion");
                if (selectedVersion != null && !RuneLite.class.getProtectionDomain().getCodeSource().getLocation().getPath()
                    .endsWith("/client-" + selectedVersion + ".jar"))
                    throw new IllegalStateException("An older bundled RuneLite shadowed the selected runtime");
                ExternalPluginManager.loadBuiltin(HubPlugin.class);
                System.out.println("Runtime checks passed: loader=true, Moonga=true, RuneLite GPU=false"); return;
            }
            if (args.length > 0 && "--verify-install".equals(args[0])) {
                Catalog.Source catalog = Catalog.bundled();
                for (Catalog.Entry entry : catalog.catalog.plugins) {
                    URI download = catalog.download(entry);
                    if ("file".equals(download.getScheme())) FilesSupport.verify(Path.of(download), entry.sha256);
                    else if (entry.installByDefault) FilesSupport.verify(AppConfig.INSTANCE.installDir.resolve("hub/plugins/"+entry.id+"-"+entry.version+".jar"),entry.sha256);
                }
                System.out.println("Moonga " + AppConfig.INSTANCE.version + ": install verified, " + catalog.catalog.plugins.size() + " catalog entries"); return;
            }
            if (args.length == 2 && "--install-plugin".equals(args[0])) {
                Catalog.Source catalog = Catalog.load();
                Catalog.Entry entry = catalog.catalog.plugins.stream().filter(p -> p.id.equals(args[1])).findFirst().orElseThrow(() -> new IOException("Unknown plugin ID"));
                new PluginStore(AppConfig.INSTANCE.dataDir).install(catalog, entry);
                System.out.println("Installed " + entry.name + " " + entry.version); return;
            }
            if (args.length == 1 && "--verify-runelite-update".equals(args[0])) {
                RuneLiteUpdates.Selection runtime = RuneLiteUpdates.select(AppConfig.INSTANCE.installDir);
                System.out.println("Verified RuneLite runtime " + runtime.version + " (" + runtime.jars.size() + " classpath entries)"); return;
            }
            if (args.length == 1 && "--verify-jagex-session".equals(args[0])) {
                System.out.println("Jagex session verified: " + JagexCharacters.load().list().size() + " characters available."); return;
            }
            Theme.installLauncherTheme();
            if (Arrays.asList(args).contains("--ui") || Arrays.asList(args).contains("--no-update")) SwingUtilities.invokeLater(Main::show);
            else SwingUtilities.invokeLater(Main::bootstrap);
        } catch (Throwable e) {
            e.printStackTrace();
            if (!GraphicsEnvironment.isHeadless()) JOptionPane.showMessageDialog(null, "Moonga could not start: " + e.getMessage(), "Moonga Launcher", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
    private static void bootstrap() {
        JFrame progress = new JFrame("Moonga Launcher");
        JPanel loading = Theme.panel(new BorderLayout(), Theme.BACK); loading.setBorder(Theme.frame(16));
        loading.add(Theme.label("Checking for updates...", Theme.title(22), Theme.GOLD), BorderLayout.CENTER); progress.add(loading);
        progress.setSize(380, 110); progress.setLocationRelativeTo(null); progress.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); progress.setVisible(true);
        new SwingWorker<Path, Void>() {
            @Override protected Path doInBackground() throws Exception { return Updates.selectPayload(); }
            @Override protected void done() {
                if (!progress.isDisplayable()) return;
                progress.dispose();
                try {
                    Path selected = get();
                    if (selected.equals(AppConfig.INSTANCE.installDir)) show();
                    else {
                        Process updated=launch(selected, java.util.List.of("--ui"), false);
                        if(updated.waitFor(1500,java.util.concurrent.TimeUnit.MILLISECONDS)) {Updates.rollback(selected);throw new IOException("Updated launcher exited during startup.");}
                        System.exit(0);
                    }
                } catch (Exception e) { show();JOptionPane.showMessageDialog(null,"The launcher update could not start. The previous version is still available.","Launcher recovery",JOptionPane.WARNING_MESSAGE); }
            }
        }.execute();
    }
    private static void show() { LauncherWindow.open(); }
    static Process launch(Path payload, java.util.List<String> arguments, boolean separateProfile) throws Exception {
        return launch(payload, arguments, separateProfile, null);
    }
    static Process launch(Path payload, java.util.List<String> arguments, boolean separateProfile, Map<String, String> accountEnvironment) throws Exception {
        if (arguments.contains("--client") && !arguments.contains("--safe-mode")) PluginUpdates.awaitReady();
        java.util.List<String> command = new ArrayList<>();
        Path executable = Path.of(System.getProperty("java.home"), "bin", System.getProperty("os.name").startsWith("Windows") ? "javaw.exe" : "java");
        command.add(executable.toString()); command.addAll(RuntimeFlags.arguments());
        command.add("-Dmoonga.installDir=" + payload); command.add("-Dmoonga.dataDir=" + AppConfig.INSTANCE.dataDir);
        if (separateProfile) command.add("-Duser.home=" + AppConfig.INSTANCE.dataDir.resolve("profile-home"));
        if (arguments.contains("--client")) {
            LaunchStatus.report("Checking RuneLite...");
            RuneLiteUpdates.Selection runtime = RuneLiteUpdates.select(payload);
            command.add("-Dmoonga.runeliteVersion=" + runtime.version);
            command.add("-Xmx768m"); command.add("-Xss2m");
            command.add("-cp"); command.add(runtime.classpath());
        } else {
            command.add("-cp"); command.add(payload.resolve("lib").toString() + File.separator + "*");
        }
        command.add(Main.class.getName()); command.addAll(arguments);
        Path logs = AppConfig.INSTANCE.dataDir.resolve("logs"); Files.createDirectories(logs);
        ProcessBuilder builder = new ProcessBuilder(command).directory(AppConfig.INSTANCE.dataDir.toFile()).redirectErrorStream(true).redirectOutput(logs.resolve("client-" + System.currentTimeMillis() + ".log").toFile());
        if (accountEnvironment != null) {
            for (String key : java.util.List.of("JX_ACCESS_TOKEN", "JX_REFRESH_TOKEN", "JX_SESSION_ID", "JX_CHARACTER_ID", "JX_DISPLAY_NAME")) builder.environment().remove(key);
            builder.environment().putAll(accountEnvironment);
        }
        if (arguments.contains("--client")) LaunchStatus.report("Starting RuneLite...");
        return builder.start();
    }
    @SuppressWarnings("unchecked") private static void client(String[] args) throws Exception {
        java.util.List<Class<? extends Plugin>> classes = new ArrayList<>(); classes.add(HubPlugin.class);
        boolean safe = Arrays.asList(args).contains("--safe-mode");
        System.setProperty("moonga.safeMode",Boolean.toString(safe));
        // The hub starts plugins individually after RuneLite's manager is ready, allowing recovery.
        ExternalPluginManager.loadBuiltin(classes.toArray(new Class[0]));
        java.util.List<String> runeLiteArgs = new ArrayList<>(Arrays.asList(args)); runeLiteArgs.remove("--safe-mode");
        RuneLite.main(runeLiteArgs.toArray(new String[0]));
    }
}
