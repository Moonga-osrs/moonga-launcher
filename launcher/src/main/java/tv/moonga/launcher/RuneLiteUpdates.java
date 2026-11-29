package tv.moonga.launcher;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.util.*;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

/** Official signed RuneLite runtime updates, isolated from running clients. */
final class RuneLiteUpdates {
    static final URI BOOTSTRAP = URI.create("https://static.runelite.net/bootstrap.json");
    static final URI SIGNATURE = URI.create("https://static.runelite.net/bootstrap.json.sha256");
    private static final Set<String> HARDENED = Set.of("logback-classic", "logback-core", "slf4j-api", "gson",
        "guava", "protobuf-javalite", "okhttp", "okio", "okio-jvm", "commons-lang3", "json");
    static final class Artifact { String name, path, hash; long size; List<Platform> platform; }
    static final class Platform { String name, arch; }
    static final class Manifest { String version, requiredJVMVersion; List<Artifact> artifacts; }
    static final class Envelope { String manifest, signature; }
    static final class Selection {
        final String version;
        final List<Path> jars;
        Selection(String version, List<Path> jars) { this.version=version; this.jars=List.copyOf(jars); }
        String classpath() { return jars.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)); }
    }
    private RuneLiteUpdates() { }
    static Manifest verify(byte[] data, byte[] signature) throws Exception {
        try (InputStream certificate=RuneLiteUpdates.class.getResourceAsStream("/runelite.crt")) {
            if(certificate==null)throw new IOException("Missing RuneLite update trust certificate");
            Signature verifier=Signature.getInstance("SHA256withRSA");
            verifier.initVerify(CertificateFactory.getInstance("X.509").generateCertificate(certificate));
            verifier.update(data);
            if(!verifier.verify(signature))throw new SignatureException("RuneLite update signature is invalid");
        }
        Manifest manifest=new Gson().fromJson(new String(data,java.nio.charset.StandardCharsets.UTF_8),Manifest.class);
        validate(manifest);
        return manifest;
    }
    static String module(Artifact artifact) {
        String[] parts=URI.create(artifact.path).getPath().split("/");
        if(parts.length<4)throw new IllegalArgumentException("Invalid Maven artifact path");
        return parts[parts.length-3];
    }
    static void validate(Manifest manifest) throws IOException {
        if(manifest==null || manifest.version==null || !manifest.version.matches("[0-9]+(?:\\.[0-9]+){2,3}")
            || manifest.artifacts==null || manifest.artifacts.isEmpty() || manifest.artifacts.size()>150)
            throw new IOException("Invalid RuneLite bootstrap");
        if(manifest.requiredJVMVersion!=null && Runtime.Version.parse(manifest.requiredJVMVersion).feature()>Runtime.version().feature())
            throw new IOException("RuneLite requires a newer Java runtime; install a new Moonga installer");
        Set<String> names=new HashSet<>();
        for(Artifact a:manifest.artifacts) {
            if(a==null || a.name==null || !a.name.matches("[A-Za-z0-9_.-]+\\.jar") || a.name.contains("..") || !names.add(a.name)
                || a.hash==null || !a.hash.matches("[a-f0-9]{64}") || a.size<=0 || a.size>100L*1024*1024)
                throw new IOException("Invalid RuneLite artifact");
            URI uri;
            try { uri=AppConfig.https(a.path); }catch(Exception e){throw new IOException("Invalid RuneLite artifact URL",e);}
            if(!"repo.runelite.net".equals(uri.getHost()) || uri.getPort()!=-1 || uri.getQuery()!=null
                || !uri.getPath().endsWith("/"+a.name) || uri.getPath().contains(".."))
                throw new IOException("Unexpected RuneLite artifact source");
        }
        if(manifest.artifacts.stream().noneMatch(a -> a.name.equals("client-"+manifest.version+".jar")))
            throw new IOException("RuneLite bootstrap is missing the client");
    }
    static boolean matches(Artifact artifact, String os, String arch) {
        if(artifact.platform==null || artifact.platform.isEmpty())return true;
        String platform=os.startsWith("Windows")?"win":os.startsWith("Mac")?"macos":"linux";
        String architecture=arch.equals("amd64")?"x86_64":arch.equals("arm64")?"aarch64":arch;
        for(Platform p:artifact.platform) {
            if(p==null || !platform.equals(p.name))continue;
            if(p.arch!=null ? p.arch.equals(architecture) : architecture.equals("x86_64"))return true;
        }
        return false;
    }
    static Selection select(Path payload) throws Exception {
        Path root=AppConfig.INSTANCE.dataDir.resolve("runelite-runtime"); Files.createDirectories(root);
        Path envelope=root.resolve("bootstrap.cache");
        byte[] data, signature;
        try {
            data=SignedFeed.get(BOOTSTRAP,2*1024*1024);
            signature=SignedFeed.get(SIGNATURE,16384);
        } catch(Exception network) {
            if(!Files.isRegularFile(envelope))throw new IOException("Cannot check RuneLite updates and no verified runtime is cached. Try again when online.",network);
            Envelope saved=new Gson().fromJson(Files.readString(envelope),Envelope.class);
            data=Base64.getDecoder().decode(saved.manifest); signature=Base64.getDecoder().decode(saved.signature);
            System.err.println("RuneLite update check unavailable; validating the cached runtime.");
        }
        Manifest manifest=verify(data,signature);
        Selection selected=prepare(payload,root,manifest,true);
        Envelope saved=new Envelope();saved.manifest=Base64.getEncoder().encodeToString(data);saved.signature=Base64.getEncoder().encodeToString(signature);
        FilesSupport.atomicWrite(envelope,new Gson().toJson(saved).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return selected;
    }
    static Selection prepare(Path payload, Path root, Manifest manifest, boolean download) throws Exception {
        validate(manifest);
        Path lib=payload.resolve("lib");
        // Use the reviewed Moonga replacements for the dependency versions flagged
        // in our release audit. Never silently downgrade those to upstream versions.
        Map<String,String> modules=new HashMap<>();
        Path inventory=payload.resolve("third-party/dependency-inventory.txt");
        if(!Files.isRegularFile(inventory))throw new IOException("Missing runtime dependency inventory");
        for(String row:Files.readAllLines(inventory)) {
            String[] columns=row.split(" \\| "); if(columns.length<2)continue;
            String[] coordinate=columns[0].split(":"); if(coordinate.length!=3)throw new IOException("Invalid runtime dependency inventory");
            modules.put(columns[1],coordinate[1]);
        }
        List<Path> jars=new ArrayList<>();
        Path launcher=lib.resolve("launcher-"+AppConfig.INSTANCE.version+".jar");
        if(!Files.isRegularFile(launcher))throw new IOException("Moonga launcher JAR is missing");
        jars.add(isolateLauncher(launcher, root));
        Set<String> officialModules=manifest.artifacts.stream().map(RuneLiteUpdates::module).collect(Collectors.toSet());
        Set<String> supplied=new HashSet<>();
        List<Path> extras;
        try(java.util.stream.Stream<Path> paths=Files.list(lib)) { extras=paths.filter(p->p.getFileName().toString().endsWith(".jar")).sorted().collect(Collectors.toList()); }
        for(Path path:extras) {
            String name=path.getFileName().toString(), module=modules.get(name);
            if(path.equals(launcher))continue;
            if(module==null)throw new IOException("Unlisted runtime dependency: "+name);
            if(HARDENED.contains(module) || (!officialModules.contains(module) && !Set.of("client","injected-client","runelite-api","http-api","jshell").contains(module))) {
                jars.add(path); supplied.add(module);
            }
        }
        if(supplied.contains("okio-jvm"))supplied.add("okio");
        for(Artifact a:manifest.artifacts) {
            if(!matches(a,System.getProperty("os.name"),System.getProperty("os.arch")))continue;
            if(HARDENED.contains(module(a))) {
                if(!supplied.contains(module(a)))throw new IOException("Missing reviewed dependency override: "+module(a));
                continue;
            }
            Path directory=root.resolve("artifacts").resolve(a.hash);Files.createDirectories(directory);
            Path jar=directory.resolve(a.name);
            if(!Files.isRegularFile(jar)) {
                if(!download)throw new IOException("RuneLite runtime is incomplete");
                Path temporary=Files.createTempFile(directory,"download-",".tmp");
                try {
                    SignedFeed.download(URI.create(a.path),temporary,100L*1024*1024);
                    if(Files.size(temporary)!=a.size)throw new IOException("RuneLite artifact size mismatch");
                    FilesSupport.verify(temporary,a.hash);
                    // Content-addressed cache is immutable; concurrent downloads may reuse it.
                    try { Files.move(temporary,jar,StandardCopyOption.ATOMIC_MOVE); }
                    catch(FileAlreadyExistsException race) { FilesSupport.verify(jar,a.hash); }
                }finally{Files.deleteIfExists(temporary);}
            }
            FilesSupport.verify(jar,a.hash);
            if(module(a).equals("client"))checkJava(jar,"net/runelite/client/RuneLite.class");
            if(module(a).equals("injected-client"))checkJava(jar,"client.class");
            if(module(a).equals("runelite-api"))checkJava(jar,"net/runelite/api/Client.class");
            jars.add(jar);
        }
        return new Selection(manifest.version,jars);
    }
    static Path isolateLauncher(Path source, Path root) throws Exception {
        // The -jar manifest contains the bundled dependency paths. Leaving that
        // Class-Path active would silently load the old core before the updated
        // explicit classpath. Copy our own JAR with only that attribute removed.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JarFile input = new JarFile(source.toFile())) {
            java.util.jar.Manifest manifest = input.getManifest() == null
                ? new java.util.jar.Manifest() : new java.util.jar.Manifest(input.getManifest());
            manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
            manifest.getMainAttributes().remove(java.util.jar.Attributes.Name.CLASS_PATH);
            try (java.util.jar.JarOutputStream output = new java.util.jar.JarOutputStream(bytes)) {
                java.util.jar.JarEntry manifestEntry = new java.util.jar.JarEntry("META-INF/MANIFEST.MF");
                manifestEntry.setTime(0); output.putNextEntry(manifestEntry);
                manifest.write(output); output.closeEntry();
                Enumeration<java.util.jar.JarEntry> entries = input.entries();
                while (entries.hasMoreElements()) {
                    java.util.jar.JarEntry entry = entries.nextElement();
                    if (entry.getName().equalsIgnoreCase("META-INF/MANIFEST.MF")) continue;
                    java.util.jar.JarEntry copy = new java.util.jar.JarEntry(entry.getName());
                    copy.setTime(0); output.putNextEntry(copy);
                    if (!entry.isDirectory()) try (InputStream stream = input.getInputStream(entry)) { stream.transferTo(output); }
                    output.closeEntry();
                }
            }
        }
        byte[] content = bytes.toByteArray();
        StringBuilder hex = new StringBuilder();
        for (byte value : MessageDigest.getInstance("SHA-256").digest(content)) hex.append(String.format("%02x", value));
        String hash = hex.toString();
        Path output = root.resolve("launchers").resolve(hash + ".jar");
        if (!Files.isRegularFile(output)) FilesSupport.atomicWrite(output, content);
        FilesSupport.verify(output, hash);
        return output;
    }
    private static void checkJava(Path jar, String entry) throws IOException {
        try(JarFile archive=new JarFile(jar.toFile());DataInputStream input=new DataInputStream(archive.getInputStream(archive.getJarEntry(entry)))) {
            if(input.readInt()!=0xcafebabe)throw new IOException("Invalid RuneLite class");
            input.readUnsignedShort(); int major=input.readUnsignedShort();
            if(major>Runtime.version().feature()+44)throw new IOException("RuneLite requires a newer Java runtime; update the Moonga installer");
        }
    }
}
