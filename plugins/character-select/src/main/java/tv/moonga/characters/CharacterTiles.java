package tv.moonga.characters;

import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import net.runelite.client.ui.FontManager;
import tv.moonga.launcher.JagexCharacters;

/** One painted surface avoids heavyweight game-canvas clipping through Swing scroll panes. */
final class CharacterTiles extends JPanel {
  private static final int TOP = 32, ROW = 73, FOOTER = 58;
  private final Consumer<JagexCharacters.Character> play;
  private final Runnable reload;
  private List<JagexCharacters.Character> characters = new ArrayList<>();
  private String message = "Loading characters...";
  private int offset, hovered = -1, pressed = -1;
  private boolean actionsEnabled = true;

  CharacterTiles(Consumer<JagexCharacters.Character> play, Runnable reload) {
    this.play = play;
    this.reload = reload;
    setBackground(new Color(24, 25, 28));
    MouseAdapter input =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            hovered = hit(e.getPoint());
            repaint();
          }

          @Override
          public void mouseExited(MouseEvent e) {
            hovered = -1;
            repaint();
          }

          @Override
          public void mousePressed(MouseEvent e) {
            pressed =
                SwingUtilities.isLeftMouseButton(e) && actionsEnabled ? hit(e.getPoint()) : -1;
          }

          @Override
          public void mouseReleased(MouseEvent e) {
            int target = hit(e.getPoint());
            if (SwingUtilities.isLeftMouseButton(e) && actionsEnabled && target == pressed) {
              if (target >= 0 && target < characters.size()) play.accept(characters.get(target));
              else if (target == -2) reload.run();
            }
            pressed = -1;
          }

          @Override
          public void mouseWheelMoved(MouseWheelEvent e) {
            offset += e.getWheelRotation() * 40;
            clampScroll();
            hovered = -1;
            repaint();
            e.consume();
          }
        };
    addMouseListener(input);
    addMouseMotionListener(input);
    addMouseWheelListener(input);
  }

  private int listHeight() {
    return Math.max(0, getHeight() - TOP - FOOTER);
  }

  private void clampScroll() {
    offset = Math.max(0, Math.min(offset, Math.max(0, characters.size() * ROW - listHeight())));
  }

  private int hit(Point point) {
    if (point.x < 8 || point.x >= getWidth() - 8) return -1;
    if (point.y >= getHeight() - 32 && point.y < getHeight() - 8) return -2;
    if (point.y < TOP || point.y >= TOP + listHeight()) return -1;
    int y = point.y - TOP + offset;
    int index = y / ROW;
    return y % ROW < 66 && index < characters.size() ? index : -1;
  }

  void status(String text) {
    message = text;
    setToolTipText(text);
    repaint();
  }

  void characters(List<JagexCharacters.Character> items) {
    characters = new ArrayList<>(items);
    offset = 0;
    pressed = -1;
    repaint();
  }

  void setActionsEnabled(boolean enabled) {
    actionsEnabled = enabled;
    repaint();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    super.paintComponent(graphics);
    clampScroll();
    Graphics2D g = (Graphics2D) graphics.create();
    g.setColor(new Color(223, 194, 114));
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
    centered(g, "MOONGA CHARACTERS", getWidth(), 20, g.getColor());
    Graphics2D list = (Graphics2D) g.create(8, TOP, getWidth() - 23, listHeight());
    for (int i = 0; i < characters.size(); i++) {
      int y = i * ROW - offset;
      if (y + 66 < 0 || y >= listHeight()) continue;
      Graphics2D tile = (Graphics2D) list.create(0, y, getWidth() - 23, 66);
      drawTile(
          tile, characters.get(i).toString(), getWidth() - 23, 66, actionsEnabled, hovered == i);
      tile.dispose();
    }
    list.dispose();
    if (characters.size() * ROW > listHeight()) {
      int thumb = Math.max(22, listHeight() * listHeight() / (characters.size() * ROW));
      int y = TOP + offset * (listHeight() - thumb) / (characters.size() * ROW - listHeight());
      g.setColor(new Color(95, 96, 100));
      g.fillRoundRect(getWidth() - 10, y, 4, thumb, 4, 4);
    }
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
    g.setColor(Color.LIGHT_GRAY);
    String label = message;
    while (label.length() > 1 && g.getFontMetrics().stringWidth(label) > getWidth() - 18)
      label = label.substring(0, label.length() - 1);
    g.drawString(label, 8, getHeight() - 40);
    g.setColor(hovered == -2 ? new Color(65, 66, 70) : new Color(45, 46, 50));
    g.fillRect(8, getHeight() - 32, getWidth() - 16, 24);
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    centered(g, "Refresh", getWidth(), getHeight() - 15, actionsEnabled ? Color.WHITE : Color.GRAY);
    g.dispose();
  }

  static void drawTile(Graphics2D g, String name, int w, int h, boolean enabled, boolean hover) {
    g.setColor(Color.BLACK);
    g.fillRect(0, 0, w, h);
    g.setPaint(
        new GradientPaint(
            0,
            3,
            new Color(hover ? 86 : 65, hover ? 87 : 66, hover ? 92 : 71),
            0,
            h,
            new Color(35, 36, 40)));
    g.fillRect(3, 3, w - 6, h - 6);
    for (int y = 4; y < h - 4; y += 3)
      for (int x = 4; x < w - 4; x += 3) {
        int shade = ((x * 31 + y * 17) ^ (x * y)) & 31;
        g.setColor(new Color(150, 150, 150, shade));
        g.fillRect(x, y, 3, 2);
      }
    g.setColor(new Color(105, 105, 110));
    g.drawRect(3, 3, w - 7, h - 7);
    // Intersect the viewport clip; never replace it or tiles bleed into the footer.
    g.clipRect(6, 5, w - 12, h - 10);
    g.setFont(FontManager.getRunescapeBoldFont().deriveFont(22f));
    centered(g, "Play Now", w, 29, enabled ? Color.WHITE : Color.GRAY);
    g.setFont(FontManager.getRunescapeBoldFont().deriveFont(17f));
    centered(g, name, w, 51, enabled ? Color.YELLOW : Color.GRAY);
  }

  private static void centered(Graphics2D g, String text, int width, int y, Color color) {
    int x = (width - g.getFontMetrics().stringWidth(text)) / 2;
    g.setColor(Color.BLACK);
    g.drawString(text, x + 1, y + 1);
    g.setColor(color);
    g.drawString(text, x, y);
  }
}
