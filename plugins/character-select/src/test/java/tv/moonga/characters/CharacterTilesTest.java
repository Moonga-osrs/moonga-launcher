package tv.moonga.characters;

import static org.junit.Assert.*;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import net.runelite.api.GameState;
import org.junit.Test;
import tv.moonga.launcher.JagexCharacters;

public class CharacterTilesTest {
  @Test
  public void onlyPlayNowScreenAllowsOneClickLogin() {
    for (GameState state : GameState.values())
      for (int index = 0; index < 35; index++)
        assertEquals(
            state == GameState.LOGIN_SCREEN && index == 10,
            CharacterSelectorPlugin.canPlay(state, index));
  }

  @Test
  public void tileDispatchesSelectedCharacterAndHonorsDisabledState() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          JagexCharacters.Character character =
              new com.google.gson.Gson()
                  .fromJson(
                      "{\"displayName\":\"Test character\"}", JagexCharacters.Character.class);
          AtomicInteger calls = new AtomicInteger();
          CharacterTiles panel =
              new CharacterTiles(
                  selected -> {
                    assertSame(character, selected);
                    calls.incrementAndGet();
                  },
                  () -> {});
          panel.setSize(206, 400);
          panel.characters(Collections.singletonList(character));
          click(panel, 50, 55);
          assertEquals(1, calls.get());
          panel.setActionsEnabled(false);
          click(panel, 50, 55);
          assertEquals(1, calls.get());
        });
  }

  @Test
  public void tilePaintsLabelsAndPreservesViewportClip() {
    BufferedImage image = new BufferedImage(178, 66, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setClip(0, 0, 178, 55);
    CharacterTiles.drawTile(graphics, "Example Hero", 178, 66, true, false);
    graphics.dispose();
    int white = 0, yellow = 0;
    for (int y = 0; y < 66; y++)
      for (int x = 0; x < 178; x++) {
        int pixel = image.getRGB(x, y) & 0xffffff;
        if (pixel == 0xffffff) white++;
        if (pixel == 0xffff00) yellow++;
        if (y >= 55) assertEquals("Do not paint past viewport", 0, pixel);
      }
    assertTrue("Play Now label", white > 20);
    assertTrue("Character label", yellow > 20);
  }

  private static void click(CharacterTiles panel, int x, int y) {
    panel.dispatchEvent(
        new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
    panel.dispatchEvent(
        new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, 1, 0, x, y, 1, false, MouseEvent.BUTTON1));
  }
}
