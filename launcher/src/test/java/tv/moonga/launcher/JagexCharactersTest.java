package tv.moonga.launcher;

import java.io.IOException;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class JagexCharactersTest {
    @Test public void selectedCharacterOverridesInheritedCharacterAndLegacyTokens() throws Exception {
        JagexCharacters session = JagexCharacters.parse("test-session", "[{\"accountId\":\"character-a\",\"displayName\":\"Character One\"},{\"accountId\":\"character-b\",\"displayName\":\"Character Two\"}]");
        Map<String,String> environment = new HashMap<>();
        environment.put("JX_CHARACTER_ID", "old-character"); environment.put("JX_ACCESS_TOKEN", "old-test-token"); environment.put("JX_REFRESH_TOKEN", "old-refresh");
        session.apply(session.list().get(1), environment);
        assertEquals("character-b", environment.get("JX_CHARACTER_ID"));
        assertEquals("Character Two", environment.get("JX_DISPLAY_NAME"));
        assertEquals("test-session", environment.get("JX_SESSION_ID"));
        assertFalse(environment.containsKey("JX_ACCESS_TOKEN")); assertFalse(environment.containsKey("JX_REFRESH_TOKEN"));
    }
    @Test public void charactersOutsideSessionCannotBeSelected() throws Exception {
        JagexCharacters session = JagexCharacters.parse("test-session", "[{\"accountId\":\"character-a\"}]");
        JagexCharacters.Character unknown = new JagexCharacters.Character(); unknown.accountId = "not-in-session";
        assertThrows(IllegalArgumentException.class, () -> session.apply(unknown, new HashMap<>()));
    }
    @Test public void emptyOrInvalidSessionDoesNotCreateLoginEnvironment() {
        assertThrows(IOException.class, () -> JagexCharacters.parse("", "[]"));
        assertThrows(IOException.class, () -> JagexCharacters.parse("test-session", "[]"));
        assertThrows(IOException.class, () -> JagexCharacters.parse("test-session", "broken-json"));
    }
}
