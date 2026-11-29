package tv.moonga.launcher;

import com.sun.jna.*;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.platform.win32.*;
import com.sun.jna.win32.StdCallLibrary;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Reads only JX_SESSION_ID from the current user's installed Jagex Launcher. */
final class WindowsJagexSession {
    private static final int MAX_ENVIRONMENT = 1024 * 1024;
    public interface ProcessQuery extends StdCallLibrary {
        int NtQueryInformationProcess(WinNT.HANDLE process, int infoClass, Pointer result, int length, IntByReference returned);
    }
    private static final class NativeQuery {
        static final ProcessQuery INSTANCE = Native.load("ntdll", ProcessQuery.class);
    }
    private static final class Buffer extends Memory implements AutoCloseable {
        Buffer(long size) { super(size); clear(); }
        @Override public void close() { clear(); dispose(); }
    }
    private WindowsJagexSession() {}

    static List<String> sessions() throws IOException {
        if (!System.getProperty("os.name").startsWith("Windows") || Native.POINTER_SIZE != 8)
            throw new IOException("Direct Jagex import requires 64-bit Windows. Existing session login remains available.");
        Path installed = JagexIntegration.findJagex();
        if (installed == null) throw new IOException("Jagex Launcher was not found. Install it and sign in, then import characters again.");
        Set<String> sessions = new LinkedHashSet<>();
        try (java.util.stream.Stream<ProcessHandle> processes = ProcessHandle.allProcesses()) {
            List<ProcessHandle> candidates = processes.filter(process -> process.info().command()
                .map(command -> samePath(Path.of(command), installed)).orElse(false)).limit(32).collect(Collectors.toList());
            for (ProcessHandle process : candidates) {
                try { read(process.pid(), installed).ifPresent(sessions::add); }
                catch (IOException | RuntimeException ignored) { /* An exited/inaccessible process is not a session source. */ }
            }
        }
        if (sessions.isEmpty()) throw new IOException("No launch session is available from Jagex Launcher. Sign in there and start a game once, then click Import Jagex characters again.");
        return new ArrayList<>(sessions);
    }

    static Optional<String> read(long pid, Path expectedExecutable) throws IOException {
        WinNT.HANDLE process = Kernel32.INSTANCE.OpenProcess(0x0400 | 0x0010, false, Math.toIntExact(pid));
        if (process == null) throw new IOException("Jagex Launcher is not accessible under the current Windows user.");
        try {
            if (!owner(process).equals(owner(Kernel32.INSTANCE.GetCurrentProcess())))
                throw new IOException("The launcher belongs to another Windows user.");
            char[] image = new char[32768];
            IntByReference imageLength = new IntByReference(image.length);
            if (!Kernel32.INSTANCE.QueryFullProcessImageName(process, 0, image, imageLength)
                || !samePath(Path.of(new String(image, 0, imageLength.getValue())), expectedExecutable))
                throw new IOException("The process is not the installed Jagex Launcher.");
            IntByReference wow64 = new IntByReference();
            if (!Kernel32.INSTANCE.IsWow64Process(process, wow64)) throw new IOException("Could not determine launcher architecture.");
            boolean x86 = wow64.getValue() != 0;
            long peb;
            try (Buffer info = new Buffer(48)) {
                int status = NativeQuery.INSTANCE.NtQueryInformationProcess(process, x86 ? 26 : 0, info, x86 ? 8 : 48, new IntByReference());
                if (status != 0) throw new IOException("The launcher session is not accessible on this Windows version.");
                peb = info.getLong(x86 ? 0 : 8);
            }
            if (peb == 0) return Optional.empty();
            // Windows x86/x64 PEB.ProcessParameters and RTL_USER_PROCESS_PARAMETERS.Environment.
            // These internal layouts are bounded/validated and fail closed if Windows changes them.
            long parameters = pointer(process, peb + (x86 ? 0x10 : 0x20), x86);
            if (parameters == 0) return Optional.empty();
            long environment = pointer(process, parameters + (x86 ? 0x48 : 0x80), x86);
            if (environment == 0) return Optional.empty();
            WinNT.MEMORY_BASIC_INFORMATION region = new WinNT.MEMORY_BASIC_INFORMATION();
            if (Kernel32.INSTANCE.VirtualQueryEx(process, new Pointer(environment), region, new BaseTSD.SIZE_T(region.size())).longValue() == 0)
                return Optional.empty();
            long available = region.regionSize.longValue() - (environment - Pointer.nativeValue(region.baseAddress));
            int length = (int)Math.min(MAX_ENVIRONMENT, available) & ~1;
            if (length < 4) return Optional.empty();
            try (Buffer memory = new Buffer(length)) {
                IntByReference count = new IntByReference();
                if (!Kernel32.INSTANCE.ReadProcessMemory(process, new Pointer(environment), memory, length, count) || count.getValue() < 4)
                    throw new IOException("The launcher session could not be read. Try importing again.");
                byte[] bytes = memory.getByteArray(0, count.getValue());
                try { return extract(bytes); }
                finally { Arrays.fill(bytes, (byte)0); }
            }
        } finally { Kernel32.INSTANCE.CloseHandle(process); }
    }
    private static String owner(WinNT.HANDLE process) throws IOException {
        WinNT.HANDLEByReference token = new WinNT.HANDLEByReference();
        if (!Advapi32.INSTANCE.OpenProcessToken(process, WinNT.TOKEN_QUERY, token)) throw new IOException("The launcher owner could not be verified.");
        try { return Advapi32Util.getTokenAccount(token.getValue()).sidString; }
        finally { Kernel32.INSTANCE.CloseHandle(token.getValue()); }
    }
    private static long pointer(WinNT.HANDLE process, long address, boolean x86) throws IOException {
        try (Buffer memory = new Buffer(8)) {
            IntByReference count = new IntByReference(); int size = x86 ? 4 : 8;
            if (!Kernel32.INSTANCE.ReadProcessMemory(process, new Pointer(address), memory, size, count) || count.getValue() != size)
                throw new IOException("The launcher session layout is unavailable.");
            return x86 ? Integer.toUnsignedLong(memory.getInt(0)) : memory.getLong(0);
        }
    }
    private static boolean samePath(Path first, Path second) {
        try { return first.toRealPath().toString().equalsIgnoreCase(second.toRealPath().toString()); }
        catch (IOException failure) { return false; }
    }
    static Optional<String> extract(byte[] bytes) {
        byte[] prefix = "JX_SESSION_ID=".getBytes(StandardCharsets.UTF_16LE);
        int start = 0;
        for (int end = 0; end + 1 < bytes.length; end += 2) {
            if (bytes[end] != 0 || bytes[end + 1] != 0) continue;
            if (end == start) break;
            if (end - start > prefix.length && Arrays.equals(bytes, start, start + prefix.length, prefix, 0, prefix.length)) {
                String session = new String(bytes, start + prefix.length, end - start - prefix.length, StandardCharsets.UTF_16LE);
                if (!session.isBlank()) return Optional.of(session);
            }
            start = end + 2;
        }
        return Optional.empty();
    }
}
