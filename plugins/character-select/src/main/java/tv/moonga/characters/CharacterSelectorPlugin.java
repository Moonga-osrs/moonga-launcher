package tv.moonga.characters;

import java.awt.Canvas;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.Properties;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.swing.*;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.RuneScapeProfileType;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import tv.moonga.launcher.JagexCharacters;

@PluginDescriptor(
    name = "Login Character Selector",
    description = "Choose a linked Jagex character on the logged-out Play Now screen")
public class CharacterSelectorPlugin extends Plugin {
  @Inject private Client client;
  @Inject private ClientThread clientThread;
  @Inject private CharacterProfiles profiles;
  @Inject private ScheduledExecutorService executor;
  private CharacterSwitchBridge bridge;
  private JagexCharacters session;
  private CharacterTiles panel;
  private JLayeredPane layer;
  private Timer layoutTimer;
  private SwingWorker<JagexCharacters, Void> loader;
  private volatile boolean running;
  private boolean busy;
  private boolean profilePending = true;
  private volatile long loginGeneration;

  @Override
  protected void startUp() {
    running = true;
    SwingUtilities.invokeLater(
        () -> {
          if (!running) return;
          panel = new CharacterTiles(this::play, this::load);
          layoutTimer = new Timer(100, e -> positionPanel());
          layoutTimer.start();
          try {
            bridge = new CharacterSwitchBridge(client);
            org.slf4j.LoggerFactory.getLogger(getClass())
                .info("Login character selector verified the client build");
            load();
          } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(getClass())
                .warn("Character switching is unavailable for this client build", e);
            panel.status("Unsupported client version. Update Moonga Characters.");
            panel.setActionsEnabled(false);
          }
        });
  }

  static boolean canPlay(GameState state, int loginIndex) {
    return state == GameState.LOGIN_SCREEN && loginIndex == 10;
  }

  @Subscribe
  public void onGameStateChanged(GameStateChanged event) {
    if (event.getGameState() == GameState.LOGIN_SCREEN) {
      loginGeneration++;
      profilePending = true;
    }
  }

  @Subscribe
  public void onGameTick(GameTick event) {
    if (!running || !profilePending || client.getGameState() != GameState.LOGGED_IN) return;
    Player player = client.getLocalPlayer();
    if (player == null || player.getName() == null) return;
    profilePending = false;
    long generation = loginGeneration;
    long accountHash = client.getAccountHash();
    String displayName = player.getName();
    RuneScapeProfileType type = RuneScapeProfileType.getCurrent(client);
    executor.execute(
        () -> {
          try {
            profiles.apply(
                accountHash,
                displayName,
                type,
                () ->
                    running
                        && loginGeneration == generation
                        && client.getGameState() == GameState.LOGGED_IN);
          } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(getClass())
                .warn("Could not activate the character's linked RuneLite profile", e);
          }
        });
  }

  // Standard game overlays do not render at login. The Swing layer also works
  // above the GPU canvas. Components and layout are only accessed on the EDT.
  private void positionPanel() {
    Canvas canvas = client.getCanvas();
    JRootPane root = SwingUtilities.getRootPane(canvas);
    if (root == null) {
      panel.setVisible(false);
      return;
    }
    if (layer != root.getLayeredPane()) {
      if (layer != null) layer.remove(panel);
      layer = root.getLayeredPane();
      layer.add(panel, JLayeredPane.PALETTE_LAYER);
    }
    Point origin = SwingUtilities.convertPoint(canvas, 0, 0, layer);
    panel.setBounds(
        origin.x + 12, origin.y + 38, 206, Math.max(140, Math.min(500, canvas.getHeight() - 104)));
    panel.setVisible(running && canPlay(client.getGameState(), client.getLoginIndex()));
  }

  private void load() {
    if (busy || bridge == null) return;
    busy = true;
    panel.setActionsEnabled(false);
    panel.status("Loading characters...");
    loader =
        new SwingWorker<JagexCharacters, Void>() {
          @Override
          protected JagexCharacters doInBackground() throws Exception {
            return JagexCharacters.load();
          }

          @Override
          protected void done() {
            if (!running || isCancelled()) return;
            try {
              session = get();
              panel.characters(session.list());
              panel.status("Choose a character to play.");
            } catch (Exception e) {
              session = null;
              panel.characters(java.util.Collections.emptyList());
              panel.status("Refresh login in Jagex Launcher.");
            }
            busy = false;
            panel.setActionsEnabled(true);
          }
        };
    loader.execute();
  }

  private void play(JagexCharacters.Character selected) {
    if (busy
        || session == null
        || bridge == null
        || !canPlay(client.getGameState(), client.getLoginIndex())) return;
    Properties values = session.credentials(selected);
    busy = true;
    panel.setActionsEnabled(false);
    panel.status("Starting " + selected + "...");
    clientThread.invoke(
        () -> {
          if (!running) return;
          try {
            if (!canPlay(client.getGameState(), client.getLoginIndex()))
              throw new IllegalStateException();
            bridge.select(client, values);
            SwingUtilities.invokeLater(
                () -> {
                  if (!running) return;
                  Canvas canvas = client.getCanvas();
                  canvas.requestFocusInWindow();
                  // Let focus transfer before sending the game's normal Play Now key.
                  SwingUtilities.invokeLater(
                      () -> {
                        if (!running) return;
                        if (canPlay(client.getGameState(), client.getLoginIndex())) {
                          long now = System.currentTimeMillis();
                          canvas.dispatchEvent(
                              new KeyEvent(
                                  canvas, KeyEvent.KEY_PRESSED, now, 0, KeyEvent.VK_ENTER, '\n'));
                          canvas.dispatchEvent(
                              new KeyEvent(
                                  canvas,
                                  KeyEvent.KEY_RELEASED,
                                  now + 1,
                                  0,
                                  KeyEvent.VK_ENTER,
                                  '\n'));
                        }
                        busy = false;
                        panel.setActionsEnabled(true);
                        panel.status("Selected: " + selected);
                      });
                });
          } catch (Exception e) {
            SwingUtilities.invokeLater(
                () -> {
                  if (!running) return;
                  busy = false;
                  panel.setActionsEnabled(true);
                  panel.status("Could not switch. Retry while logged out.");
                });
          }
        });
  }

  @Override
  protected void shutDown() {
    running = false;
    loginGeneration++;
    SwingUtilities.invokeLater(
        () -> {
          if (loader != null) loader.cancel(true);
          if (layoutTimer != null) layoutTimer.stop();
          if (layer != null && panel != null) {
            layer.remove(panel);
            layer.repaint();
          }
          session = null;
          bridge = null;
        });
  }
}
