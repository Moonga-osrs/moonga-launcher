package tv.moonga.launcher;

import com.google.gson.*;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Reversible RuneLite JVM configuration; does not inspect other processes or session files. */
final class JagexIntegration {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path app, data;
    JagexIntegration(Path app, Path data) { this.app = app; this.data = data; }
    static JagexIntegration current() { return new JagexIntegration(AppConfig.INSTANCE.installDir, AppConfig.INSTANCE.dataDir); }
    private Path stateFile() { return data.resolve("jagex-bridge.json"); }
    Path agent() { return app.resolve("bridge/moonga-jagex-bridge.jar").toAbsolutePath().normalize(); }
    private Path runtimeAgent() { return data.resolve("jagex-bridge/moonga-jagex-bridge.jar").toAbsolutePath().normalize(); }
    private Path targetFile() { return runtimeAgent().resolveSibling("target.properties"); }

    boolean connected() {
        try {
            if (!Files.isRegularFile(stateFile())) return false;
            JsonObject state = read(stateFile());
            Properties target = new Properties();
            try (java.io.InputStream input = Files.newInputStream(targetFile())) { target.load(input); }
            return app.getParent().resolve("Moonga Launcher.exe").toAbsolutePath().normalize().toString().equals(target.getProperty("launcher.path"))
                && contains(read(Path.of(state.get("settingsFile").getAsString())), state.get("argument").getAsString());
        } catch (Exception ignored) { return false; }
    }

    boolean hasStartupLink() {
        try {
            if (!Files.isRegularFile(stateFile())) return false;
            JsonObject state = read(stateFile());
            String argument = state.get("argument").getAsString();
            return isBridge(argument) && contains(read(Path.of(state.get("settingsFile").getAsString())), argument);
        } catch (Exception ignored) { return false; }
    }

    void connect(Path runeLiteExe) throws IOException {
        if (!Files.isRegularFile(runeLiteExe) || !runeLiteExe.getFileName().toString().equalsIgnoreCase("RuneLite.exe"))
            throw new IOException("Select the installed RuneLite.exe, not the Moonga executable.");
        if (!Files.isRegularFile(agent()) || runtimeAgent().toString().contains("="))
            throw new IOException("The Moonga bridge is missing or its installation path is unsupported. Reinstall this package.");
        Path settings = runeLiteExe.toAbsolutePath().getParent().resolve("settings.json");
        Files.createDirectories(data);
        try (FileChannel channel = FileChannel.open(data.resolve("jagex-bridge.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Another Moonga window is changing the connection. Try again.");
            if (Files.exists(stateFile())) disconnectLocked();
            boolean existed = Files.exists(settings);
            byte[] original = existed ? Files.readAllBytes(settings) : null;
            JsonObject config = read(settings);
            JsonArray arguments = arguments(config);
            for (JsonElement argument : arguments) {
                if (isBridge(argument.getAsString())) throw new IOException("A Moonga bridge is already configured. Disconnect it from its original installation first.");
            }
            String argument = "-javaagent:" + runtimeAgent();
            JsonObject state = new JsonObject();
            state.addProperty("settingsFile", settings.toString());
            state.addProperty("argument", argument);
            state.addProperty("hadLaunchMode", config.has("launchMode"));
            if (config.has("launchMode")) state.add("previousLaunchMode", config.get("launchMode").deepCopy());
            arguments.add(argument);
            config.add("jvmArguments", arguments);
            config.addProperty("launchMode", "FORK");
            // A stable data-directory agent survives removal/moving of the app. If its
            // target is missing it lets normal RuneLite start instead of breaking Java.
            FilesSupport.atomicWrite(runtimeAgent(), Files.readAllBytes(agent()));
            Properties target = new Properties();
            target.setProperty("launcher.path", app.getParent().resolve("Moonga Launcher.exe").toAbsolutePath().normalize().toString());
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            target.store(output, "Moonga Jagex startup target; contains no account/session data");
            FilesSupport.atomicWrite(targetFile(), output.toByteArray());
            FilesSupport.atomicWrite(stateFile(), bytes(state));
            try { FilesSupport.atomicWrite(settings, bytes(config)); }
            catch (IOException failure) {
                if (existed) FilesSupport.atomicWrite(settings, original);
                Files.deleteIfExists(stateFile());
                Files.deleteIfExists(targetFile());
                throw new IOException("RuneLite settings could not be updated. Check write access to its installation folder.");
            }
        } catch (java.nio.channels.OverlappingFileLockException failure) {
            throw new IOException("Another Moonga window is changing the connection. Try again.");
        }
    }

    void disconnect() throws IOException {
        Files.createDirectories(data);
        try (FileChannel channel = FileChannel.open(data.resolve("jagex-bridge.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Another Moonga window is changing the connection. Try again.");
            disconnectLocked();
        } catch (java.nio.channels.OverlappingFileLockException failure) {
            throw new IOException("Another Moonga window is changing the connection. Try again.");
        }
    }
    private void disconnectLocked() throws IOException {
        if (!Files.exists(stateFile())) return;
        JsonObject state = read(stateFile());
        Path settings = Path.of(state.get("settingsFile").getAsString());
        if (Files.exists(settings)) {
            JsonObject config = read(settings);
            String owned = state.get("argument").getAsString();
            boolean present = contains(config, owned);
            if (present) {
                JsonArray retained = new JsonArray();
                for (JsonElement value : arguments(config)) if (!owned.equals(value.getAsString())) retained.add(value);
                config.add("jvmArguments", retained);
                if (config.has("launchMode") && "FORK".equals(config.get("launchMode").getAsString())) {
                    if (state.get("hadLaunchMode").getAsBoolean()) config.add("launchMode", state.get("previousLaunchMode"));
                    else config.remove("launchMode");
                }
                FilesSupport.atomicWrite(settings, bytes(config));
            }
        }
        Files.deleteIfExists(stateFile());
        Files.deleteIfExists(targetFile());
    }
    private static boolean isBridge(String value) {
        return value.startsWith("-javaagent:") && value.toLowerCase(Locale.ROOT).contains("moonga-jagex-bridge.jar");
    }
    private static JsonArray arguments(JsonObject config) throws IOException {
        if (!config.has("jvmArguments")) return new JsonArray();
        JsonElement value = config.get("jvmArguments");
        if (!value.isJsonArray()) throw new IOException("RuneLite JVM settings have an unsupported format.");
        for (JsonElement argument : value.getAsJsonArray()) {
            if (!argument.isJsonPrimitive() || !argument.getAsJsonPrimitive().isString())
                throw new IOException("RuneLite JVM settings have an unsupported format.");
        }
        return value.getAsJsonArray().deepCopy();
    }
    private static boolean contains(JsonObject config, String argument) throws IOException {
        for (JsonElement value : arguments(config)) if (argument.equals(value.getAsString())) return true;
        return false;
    }
    private static JsonObject read(Path file) throws IOException {
        if (!Files.exists(file)) return new JsonObject();
        if (Files.size(file) > 1024 * 1024) throw new IOException("Launcher settings are unexpectedly large.");
        try {
            JsonElement value = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!value.isJsonObject()) throw new IllegalArgumentException();
            return value.getAsJsonObject();
        } catch (RuntimeException failure) { throw new IOException("Launcher settings could not be read. No settings were overwritten."); }
    }
    private static byte[] bytes(JsonObject value) { return (JSON.toJson(value) + "\n").getBytes(StandardCharsets.UTF_8); }

    static Path findRuneLite() { return find("RuneLite.exe", "RuneLite Launcher_is1", "RuneLite"); }
    static Path findJagex() { return find("JagexLauncher.exe", "Jagex Launcher_is1", "Jagex Launcher"); }
    private static Path find(String executable, String registryName, String folder) {
        if (!System.getProperty("os.name").startsWith("Windows")) return null;
        List<Path> candidates = new ArrayList<>();
        String uninstall = "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + registryName;
        for (WinReg.HKEY hive : new WinReg.HKEY[]{WinReg.HKEY_CURRENT_USER, WinReg.HKEY_LOCAL_MACHINE}) {
            for (String key : new String[]{uninstall, uninstall.replace("Software\\", "Software\\WOW6432Node\\")}) {
                try { candidates.add(Path.of(Advapi32Util.registryGetStringValue(hive, key, "InstallLocation")).resolve(executable)); }
                catch (RuntimeException ignored) { }
            }
        }
        for (String environment : new String[]{"LOCALAPPDATA", "ProgramFiles", "ProgramFiles(x86)"}) {
            String base = System.getenv(environment);
            if (base != null) {
                candidates.add(Path.of(base, folder, executable));
                candidates.add(Path.of(base, "Jagex Launcher", "Games", folder, executable));
            }
        }
        return candidates.stream().filter(Files::isRegularFile).findFirst().orElse(null);
    }
    static void openJagex(Path executable) throws IOException {
        if (executable == null || !Files.isRegularFile(executable) || !executable.getFileName().toString().equalsIgnoreCase("JagexLauncher.exe"))
            throw new IOException("Install Jagex Launcher, then select JagexLauncher.exe.");
        new ProcessBuilder(executable.toString(), "--launch=osrs_runelite").directory(executable.getParent().toFile()).start();
    }
}
