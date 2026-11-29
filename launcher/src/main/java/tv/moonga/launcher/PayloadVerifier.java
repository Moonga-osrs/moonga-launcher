package tv.moonga.launcher;

import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/** Smoke-test an update using isolated data, never the user's accounts or profiles. */
final class PayloadVerifier {
    private PayloadVerifier() {}
    static void verify(Path payload,Path scratch) throws Exception {
        Files.createDirectories(scratch);
        Path log=scratch.resolve("verification.log");
        String executable=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"javaw.exe":"java").toString();
        ProcessBuilder builder=new ProcessBuilder(executable,"-Djava.awt.headless=true","-Dmoonga.installDir="+payload.toAbsolutePath(),
            "-Dmoonga.dataDir="+scratch.resolve("data").toAbsolutePath(),"-Duser.home="+scratch.resolve("home").toAbsolutePath(),
            "-cp",payload.resolve("lib").toAbsolutePath()+java.io.File.separator+"*",Main.class.getName(),"--verify-install");
        builder.environment().keySet().removeIf(key->key.startsWith("JX_")||key.equals("JAVA_TOOL_OPTIONS")||key.equals("_JAVA_OPTIONS")||key.equals("JDK_JAVA_OPTIONS"));
        builder.directory(scratch.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
        Process process=builder.start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();process.waitFor(5,TimeUnit.SECONDS);throw new IOException("Launcher update validation timed out; previous version retained.");}
        if(process.exitValue()!=0)throw new IOException("Launcher update failed its startup check; previous version retained.");
    }
}
