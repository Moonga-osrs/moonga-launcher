package tv.moonga.characters;

import static org.junit.Assert.*;

import net.runelite.api.GameState;
import org.junit.Test;

public class CharacterSwitchBridgeTest {
  @Test
  public void rejectsIncompleteCredentialsBeforeMutation() {
    for (java.util.Properties p : new java.util.Properties[] {null, new java.util.Properties()}) {
      try {
        CharacterSwitchBridge.validated(p);
        fail("Missing session must be rejected");
      } catch (IllegalArgumentException expected) {
      }
    }
    java.util.Properties p = new java.util.Properties();
    p.setProperty("JX_SESSION_ID", "test-session");
    p.setProperty("JX_CHARACTER_ID", "test-character");
    p.setProperty("JX_ACCESS_TOKEN", "must-not-be-carried");
    java.util.Properties copy = CharacterSwitchBridge.validated(p);
    p.setProperty("JX_SESSION_ID", "changed");
    assertEquals("test-session", copy.getProperty("JX_SESSION_ID"));
    assertNull(copy.getProperty("JX_ACCESS_TOKEN"));
  }

  @Test
  public void onlyIdleLoginScreenAllowsSwitching() {
    for (GameState state : GameState.values())
      assertEquals(
          state.name(), state == GameState.LOGIN_SCREEN, CharacterSwitchBridge.canSwitch(state));
    assertFalse(CharacterSwitchBridge.canSwitch(null));
  }
}
