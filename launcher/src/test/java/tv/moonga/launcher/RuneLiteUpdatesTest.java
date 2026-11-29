package tv.moonga.launcher;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class RuneLiteUpdatesTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    private byte[] fixture(String name)throws Exception {try(InputStream in=getClass().getResourceAsStream("/runelite-update/"+name)){return in.readAllBytes();}}
    @Test public void officialSignatureIsRequiredAndAlteredManifestIsRejected()throws Exception {
        byte[] data=fixture("bootstrap.json"), signature=fixture("bootstrap.json.sha256");
        assertEquals("1.13.4",RuneLiteUpdates.verify(data,signature).version);
        data[data.length-2]^=1;
        assertThrows(java.security.SignatureException.class,()->RuneLiteUpdates.verify(data,signature));
    }
    private RuneLiteUpdates.Artifact client() {
        RuneLiteUpdates.Artifact a=new RuneLiteUpdates.Artifact();a.name="client-1.13.4.jar";
        a.path="https://repo.runelite.net/net/runelite/client/1.13.4/"+a.name;a.hash="a".repeat(64);a.size=20;return a;
    }
    private RuneLiteUpdates.Manifest manifest(RuneLiteUpdates.Artifact...a) {
        RuneLiteUpdates.Manifest m=new RuneLiteUpdates.Manifest();m.version="1.13.4";m.artifacts=Arrays.asList(a);return m;
    }
    @Test public void untrustedOriginsAndTraversalAndMissingClientAreRejected()throws Exception {
        RuneLiteUpdates.Artifact a=client();a.path=a.path.replace("repo.runelite.net","untrusted.example");
        assertThrows(IOException.class,()->RuneLiteUpdates.validate(manifest(a)));
        final RuneLiteUpdates.Artifact bad=client();bad.name="../client-1.13.4.jar";
        assertThrows(IOException.class,()->RuneLiteUpdates.validate(manifest(bad)));
        RuneLiteUpdates.Manifest missing=manifest(client());missing.version="1.13.5";
        assertThrows(IOException.class,()->RuneLiteUpdates.validate(missing));
    }
    @Test public void incompatibleNativeLibrariesAreNeverSelected() {
        RuneLiteUpdates.Artifact a=client();RuneLiteUpdates.Platform p=new RuneLiteUpdates.Platform();p.name="win";a.platform=List.of(p);
        assertTrue(RuneLiteUpdates.matches(a,"Windows 11","amd64"));
        assertFalse(RuneLiteUpdates.matches(a,"Windows 11","aarch64"));
        assertFalse(RuneLiteUpdates.matches(a,"Linux","amd64"));
        p.arch="aarch64";assertTrue(RuneLiteUpdates.matches(a,"Windows 11","arm64"));
    }
    @Test public void cachedJarsAreReverifiedAndOldCoreIsExcludedFromClasspath()throws Exception {
        Path payload=temporary.newFolder().toPath(), cache=temporary.newFolder().toPath();
        Files.createDirectories(payload.resolve("lib"));Files.createDirectories(payload.resolve("third-party"));
        Path launcher=payload.resolve("lib/launcher-"+AppConfig.INSTANCE.version+".jar");
        java.util.jar.Manifest launcherManifest=new java.util.jar.Manifest();
        launcherManifest.getMainAttributes().putValue("Manifest-Version","1.0");
        launcherManifest.getMainAttributes().putValue("Class-Path","client-1.13.1.jar");
        try(JarOutputStream out=new JarOutputStream(Files.newOutputStream(launcher),launcherManifest)) { }
        Files.write(payload.resolve("lib/client-1.13.1.jar"),new byte[]{2});
        Files.writeString(payload.resolve("third-party/dependency-inventory.txt"),"net.runelite:client:1.13.1 | client-1.13.1.jar | SHA-256 unused\n");
        Path source=temporary.newFile("client.jar").toPath();
        try(JarOutputStream out=new JarOutputStream(Files.newOutputStream(source))) {
            out.putNextEntry(new JarEntry("net/runelite/client/RuneLite.class"));
            out.write(new byte[]{(byte)0xca,(byte)0xfe,(byte)0xba,(byte)0xbe,0,0,0,55});out.closeEntry();
        }
        RuneLiteUpdates.Artifact a=client();a.hash=FilesSupport.sha256(source);a.size=Files.size(source);
        Path jar=cache.resolve("artifacts/"+a.hash+"/"+a.name);Files.createDirectories(jar.getParent());Files.copy(source,jar);
        RuneLiteUpdates.Selection selected=RuneLiteUpdates.prepare(payload,cache,manifest(a),false);
        assertEquals(2,selected.jars.size()); assertEquals(jar,selected.jars.get(1));
        assertNotEquals(launcher,selected.jars.get(0));
        try(JarFile isolated=new JarFile(selected.jars.get(0).toFile())) {
            assertNull(isolated.getManifest().getMainAttributes().getValue("Class-Path"));
        }
        assertEquals(selected.jars.get(0),RuneLiteUpdates.isolateLauncher(launcher,cache));
        Files.writeString(jar,"corrupted");
        assertThrows(IOException.class,()->RuneLiteUpdates.prepare(payload,cache,manifest(a),false));
    }
    @Test public void unknownRequiredJavaVersionFailsBeforeDownloading() {
        RuneLiteUpdates.Manifest m=manifest(client());m.requiredJVMVersion="99";
        assertThrows(IOException.class,()->RuneLiteUpdates.validate(m));
    }
}
