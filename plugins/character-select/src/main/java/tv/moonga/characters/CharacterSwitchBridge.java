package tv.moonga.characters;

import java.io.InputStream;
import java.lang.reflect.*;
import java.util.Properties;
import net.runelite.api.Client;
import net.runelite.api.GameState;

/** Discovers credential setters from client initialisation. No direct credential-file writes. */
final class CharacterSwitchBridge {
  private final Method session, character, access, refresh, properties;
  private final Field display;

  CharacterSwitchBridge(Client client) throws Exception {
    Class<?> type = client.getClass();
    if (!type.getName().equals("client")) throw new IllegalStateException("Unsupported client");
    String[] names;
    try (InputStream in = type.getResourceAsStream("/client.class")) {
      if (in == null) throw new IllegalStateException("Cannot verify client");
      names = ClientBindings.discover(in.readAllBytes(), owner -> {
        try (InputStream helper = type.getClassLoader().getResourceAsStream(owner + ".class")) {
          return helper == null ? null : helper.readAllBytes();
        } catch (java.io.IOException error) { throw new IllegalStateException("Cannot verify client helper", error); }
      });
    }
    session = method(type, names[0], String.class);
    character = method(type, names[1], String.class);
    access = method(type, names[2], String.class);
    refresh = method(type, names[3], String.class);
    properties = method(type, names[4], Properties.class);
    display = Class.forName(names[5], false, type.getClassLoader()).getDeclaredField(names[6]);
    if (display.getType() != String.class || !Modifier.isStatic(display.getModifiers()))
      throw new IllegalStateException("Invalid client mapping");
    display.setAccessible(true);
  }

  private static Method method(Class<?> type, String name, Class<?> argument) throws Exception {
    Method m = type.getDeclaredMethod(name, argument);
    if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class)
      throw new IllegalStateException("Invalid client mapping");
    m.setAccessible(true);
    return m;
  }

  static boolean canSwitch(GameState state) {
    return state == GameState.LOGIN_SCREEN;
  }

  static Properties validated(Properties values) {
    if (values == null
        || values.getProperty("JX_SESSION_ID", "").isBlank()
        || values.getProperty("JX_CHARACTER_ID", "").isBlank())
      throw new IllegalArgumentException("Missing Jagex character session");
    Properties copy = new Properties();
    for (String key : new String[] {"JX_SESSION_ID", "JX_CHARACTER_ID", "JX_DISPLAY_NAME"})
      copy.setProperty(key, values.getProperty(key, ""));
    return copy;
  }

  void select(Client client, Properties values) throws Exception {
    if (!client.isClientThread() || !canSwitch(client.getGameState()))
      throw new IllegalStateException("Log out before switching");
    values = validated(values);
    // Resolve all methods before mutation; clear legacy OAuth credentials so the session route is
    // used.
    access.invoke(null, new Object[] {null});
    refresh.invoke(null, new Object[] {null});
    session.invoke(null, values.getProperty("JX_SESSION_ID"));
    character.invoke(null, values.getProperty("JX_CHARACTER_ID"));
    properties.invoke(null, values);
    String name = values.getProperty("JX_DISPLAY_NAME", "");
    display.set(null, name.replace("<", "").replace(">", ""));
  }
}
