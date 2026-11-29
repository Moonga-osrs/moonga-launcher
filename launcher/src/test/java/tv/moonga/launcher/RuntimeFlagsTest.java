package tv.moonga.launcher;

import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RuntimeFlagsTest {
    @Test public void configuredProductionProcessKeepsLoaderGuardWithoutGpuAssertions() throws Exception {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(RuntimeFlags.arguments());
        command.add("-Djava.awt.headless=true");
        command.add("-jar");
        command.add(Path.of(System.getProperty("moonga.installDir"), "lib", "launcher-" + AppConfig.INSTANCE.version + ".jar").toString());
        command.add("--verify-runtime");
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        // Ambient Java options must not accidentally alter this subprocess assertion test.
        builder.environment().remove("JAVA_TOOL_OPTIONS"); builder.environment().remove("JDK_JAVA_OPTIONS"); builder.environment().remove("_JAVA_OPTIONS");
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(output, 0, process.waitFor());
        assertTrue(output, output.contains("loader=true, Moonga=true, RuneLite GPU=false"));
    }
}
