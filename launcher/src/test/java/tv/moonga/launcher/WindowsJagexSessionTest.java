package tv.moonga.launcher;

import com.sun.jna.Native;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.io.*;
import java.util.Optional;
import org.junit.*;
import static org.junit.Assert.*;

public class WindowsJagexSessionTest {
    @Test public void extractsOnlyExactSessionKey() {
        assertEquals(Optional.of("synthetic-session"), block("OTHER=value\0JX_SESSION_ID_EXTRA=wrong\0JX_SESSION_ID=synthetic-session\0JX_REFRESH_TOKEN=ignored\0\0"));
    }
    @Test public void stopsAtEnvironmentTerminatorAndRejectsMissingOrEmptyValues() {
        assertEquals(Optional.empty(), block("JX_CHARACTER_ID=character\0\0JX_SESSION_ID=outside-environment\0"));
        assertEquals(Optional.empty(), block("JX_SESSION_ID=\0\0"));
        assertEquals(Optional.empty(), block("JX_SESSION_ID=unterminated"));
    }
    @Test public void nativeReadUsesTrustedExecutableAndSameUserProcess() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && Native.POINTER_SIZE == 8);
        Path java = Path.of(System.getProperty("java.home"), "bin", "java.exe");
        Path classes = Path.of(WindowsJagexSessionTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ProcessBuilder builder = new ProcessBuilder(java.toString(), "-cp", classes.toString(), Child.class.getName());
        builder.environment().put("JX_SESSION_ID", "synthetic-child-session");
        Process process = builder.start();
        try {
            assertEquals("READY", new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)).readLine());
            assertEquals(Optional.of("synthetic-child-session"), WindowsJagexSession.read(process.pid(), java));
            assertThrows(IOException.class, () -> WindowsJagexSession.read(process.pid(), java.resolveSibling("untrusted.exe")));
        } finally { process.destroyForcibly(); process.waitFor(); }
    }
    private Optional<String> block(String value) { return WindowsJagexSession.extract(value.getBytes(StandardCharsets.UTF_16LE)); }
    public static final class Child {
        public static void main(String[] ignored) throws Exception {
            System.out.println("READY"); System.out.flush();
            new java.util.concurrent.CountDownLatch(1).await();
        }
    }
}
