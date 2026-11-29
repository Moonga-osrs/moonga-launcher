package tv.moonga.launcher;

import com.google.gson.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.Map;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class JagexIntegrationTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private Path app, data, exe, settings;
    private JagexIntegration integration;
    @Before public void setup() throws Exception {
        Path root = temporary.getRoot().toPath();
        app = Files.createDirectories(root.resolve("Moonga with spaces/app"));
        data = root.resolve("user data");
        Files.createDirectories(app.resolve("bridge"));
        Files.write(app.resolve("bridge/moonga-jagex-bridge.jar"), new byte[]{1});
        exe = Files.createDirectories(root.resolve("RuneLite")).resolve("RuneLite.exe");
        Files.write(exe, new byte[]{1});
        settings = exe.resolveSibling("settings.json");
        integration = new JagexIntegration(app, data);
    }
    @Test public void connectionAndRemovalPreserveOtherSettingsAndLaterEdits() throws Exception {
        Files.writeString(settings, "{\"launchMode\":\"JVM\",\"jvmArguments\":[\"-Xmx1g\"],\"scale\":1.5}");
        integration.connect(exe);
        assertTrue(integration.connected());
        JagexIntegration updated = new JagexIntegration(app.getParent().resolveSibling("updated-installation").resolve("app"), data);
        assertFalse(updated.connected());
        assertTrue("A newer installation must still offer removal of an older owned startup link", updated.hasStartupLink());
        JsonObject config = read();
        assertEquals("FORK", config.get("launchMode").getAsString());
        assertEquals("-Xmx1g", config.getAsJsonArray("jvmArguments").get(0).getAsString());
        config.addProperty("scale", 2);
        config.getAsJsonArray("jvmArguments").add("-Dlater=value");
        Files.writeString(settings, config.toString());
        integration.disconnect();
        assertFalse(integration.connected());
        assertFalse(updated.hasStartupLink());
        config = read();
        assertEquals("JVM", config.get("launchMode").getAsString());
        assertEquals(2, config.get("scale").getAsInt());
        assertEquals(2, config.getAsJsonArray("jvmArguments").size());
        assertEquals("-Dlater=value", config.getAsJsonArray("jvmArguments").get(1).getAsString());
    }
    @Test public void reconnectIsIdempotentAndRemovesOnlyOwnedArgument() throws Exception {
        integration.connect(exe); integration.connect(exe);
        assertEquals(1, read().getAsJsonArray("jvmArguments").size());
        integration.disconnect(); integration.disconnect();
        assertFalse(read().has("launchMode"));
        assertEquals(0, read().getAsJsonArray("jvmArguments").size());
    }
    @Test public void invalidSettingsAreNeverOverwritten() throws Exception {
        for (String invalid : new String[]{"{oops", "[]", "{\"jvmArguments\":null}", "{\"jvmArguments\":[5]}"}) {
            Files.writeString(settings, invalid);
            assertThrows(IOException.class, () -> integration.connect(exe));
            assertEquals(invalid, Files.readString(settings));
            assertFalse(Files.exists(data.resolve("jagex-bridge.json")));
        }
    }
    @Test public void userChangedLaunchModeIsPreservedOnDisconnect() throws Exception {
        integration.connect(exe);
        JsonObject config = read(); config.addProperty("launchMode", "REFLECT");
        Files.writeString(settings, config.toString());
        integration.disconnect();
        assertEquals("REFLECT", read().get("launchMode").getAsString());
    }
    @Test public void missingAgentOrWrongExecutableCannotChangeSettings() throws Exception {
        assertThrows(IOException.class, () -> integration.connect(exe.resolveSibling("Moonga.exe")));
        Files.delete(app.resolve("bridge/moonga-jagex-bridge.jar"));
        assertThrows(IOException.class, () -> integration.connect(exe));
        assertFalse(Files.exists(settings));
    }
    @Test public void freshHandoffDoesNotReadBrokenOrOldSavedCredentials() throws Exception {
        Path credentials = temporary.getRoot().toPath().resolve("credentials.properties");
        Files.writeString(credentials, "bad=\\uNOPE\nJX_SESSION_ID=old-test-session");
        assertEquals("new-test-session", JagexCharacters.session(Map.of("JX_SESSION_ID", "new-test-session"), credentials));
    }
    @Test public void savedSessionAndNoSessionRoutesRemainAvailable() throws Exception {
        Path credentials = temporary.getRoot().toPath().resolve("credentials.properties");
        assertThrows(IOException.class, () -> JagexCharacters.session(Map.of(), credentials));
        Files.writeString(credentials, "JX_SESSION_ID=saved-test-session");
        assertEquals("saved-test-session", JagexCharacters.session(Map.of(), credentials));
    }
    private JsonObject read() throws Exception { return JsonParser.parseString(Files.readString(settings)).getAsJsonObject(); }
}
