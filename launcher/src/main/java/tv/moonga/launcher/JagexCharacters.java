package tv.moonga.launcher;

import com.google.gson.Gson;
import java.io.InputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

public final class JagexCharacters {
    public static final class Character {
        String accountId;
        String displayName;
        @Override public String toString() { return displayName == null ? "Unnamed character" : displayName; }
    }
    private final String session;
    private final List<Character> characters;
    private JagexCharacters(String session, List<Character> characters) {
        this.session = session; this.characters = characters;
    }
    public List<Character> list() { return java.util.Collections.unmodifiableList(characters); }
    public static JagexCharacters load() throws Exception {
        String saved;
        try { saved = session(System.getenv(), Path.of(System.getProperty("user.home"), ".runelite", "credentials.properties")); }
        catch (IOException | IllegalArgumentException unavailable) { return loadFromJagexLauncher(); }
        try { return fetch(saved); }
        catch (ExpiredSessionException expired) { return loadFromJagexLauncher(); }
    }
    public static JagexCharacters loadFromJagexLauncher() throws Exception {
        for (String active : WindowsJagexSession.sessions()) {
            try { return fetch(active); }
            catch (ExpiredSessionException expired) { /* Try a newer launcher session. */ }
        }
        throw new IOException("Jagex Launcher sessions have expired. Sign in there again, then import characters.");
    }
    private static final class ExpiredSessionException extends IOException {
        ExpiredSessionException() { super("The Jagex session has expired."); }
    }
    private static JagexCharacters fetch(String session) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://auth.jagex.com/game-session/v1/accounts"))
            .timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
            .header("Authorization", "Bearer " + session).GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 || response.statusCode() == 403)
            throw new ExpiredSessionException();
        if (response.statusCode() != 200) throw new IOException("Could not load characters (HTTP " + response.statusCode() + ").");
        return parse(session, response.body());
    }
    static String session(Map<String, String> environment, Path file) throws IOException {
        String inherited = environment.get("JX_SESSION_ID");
        if (inherited != null && !inherited.isBlank()) return inherited;
        Properties properties = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream input = Files.newInputStream(file)) { properties.load(input); }
        }
        String session = properties.getProperty("JX_SESSION_ID");
        if (session == null || session.isBlank()) throw new IOException("No Jagex launch session or saved local session is available.");
        return session;
    }
    static JagexCharacters parse(String session, String body) throws IOException {
        if (session == null || session.isBlank()) throw new IOException("No Jagex launch session or saved local session is available.");
        Character[] parsed;
        try { parsed = new Gson().fromJson(body, Character[].class); }
        catch (RuntimeException e) { throw new IOException("Invalid character list.", e); }
        if (parsed == null) throw new IOException("Invalid character list.");
        List<Character> list = Arrays.stream(parsed).filter(c -> c != null && c.accountId != null && !c.accountId.isBlank())
            .collect(Collectors.toList());
        if (list.isEmpty()) throw new IOException("No characters found.");
        return new JagexCharacters(session, list);
    }
    public Properties credentials(Character selected) {
        Map<String, String> environment = new java.util.HashMap<>();
        apply(selected, environment);
        Properties properties = new Properties();
        properties.putAll(environment);
        return properties;
    }
    void apply(Character selected, Map<String, String> environment) {
        if (!characters.contains(selected)) throw new IllegalArgumentException("Select a character from the list.");
        environment.remove("JX_ACCESS_TOKEN"); environment.remove("JX_REFRESH_TOKEN");
        environment.put("JX_SESSION_ID", session);
        environment.put("JX_CHARACTER_ID", selected.accountId);
        environment.put("JX_DISPLAY_NAME", selected.displayName == null ? "" : selected.displayName);
    }
}
