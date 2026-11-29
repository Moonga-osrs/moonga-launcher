package tv.moonga.launcher;

import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import javax.swing.JOptionPane;

/** Explicitly configured startup bridge. Uses only the session inherited from Jagex. */
public final class JagexBridgeAgent {
    private JagexBridgeAgent() {}

    public static void premain(String ignored, Instrumentation instrumentation) {
        String session = System.getenv("JX_SESSION_ID");
        if (session == null || session.isBlank()) return;
        try {
            Path jar = Path.of(JagexBridgeAgent.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path target = jar.resolveSibling("target.properties");
            if (!Files.isRegularFile(target)) return;
            Properties config = new Properties();
            try (java.io.InputStream input = Files.newInputStream(target)) { config.load(input); }
            Path launcher = Path.of(config.getProperty("launcher.path"));
            if (!Files.isRegularFile(launcher)) return;
            Path installation = launcher.getParent();
            ProcessBuilder builder = new ProcessBuilder(launcher.toString()).directory(installation.toFile());
            builder.environment().put("MOONGA_JAGEX_HANDOFF", "1");
            // The launch session stays in inherited process memory, never in arguments/files.
            builder.environment().remove("JX_ACCESS_TOKEN");
            builder.environment().remove("JX_REFRESH_TOKEN");
            Process process = builder.start();
            if (process.waitFor(1200, TimeUnit.MILLISECONDS) && process.exitValue() != 0) throw new IllegalStateException();
            System.exit(0);
        } catch (Exception failure) {
            // Do not report exception details: a launcher error must not expose account data.
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null,
                    "Moonga could not open. RuneLite will start normally. Reconnect from Moonga to repair the link.",
                    "Moonga connection", JOptionPane.WARNING_MESSAGE);
            }
        }
    }
}
