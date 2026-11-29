package tv.moonga.characters;

import java.util.*;
import java.util.function.BooleanSupplier;
import javax.inject.Inject;
import net.runelite.client.config.*;

/** Reuses RuneLite's existing character-to-profile defaults; never guesses by profile name. */
final class CharacterProfiles {
  private final ConfigManager config;
  private final ProfileManager manager;

  @Inject
  CharacterProfiles(ConfigManager config, ProfileManager manager) {
    this.config = config;
    this.manager = manager;
  }

  void apply(
      long accountHash,
      String displayName,
      RuneScapeProfileType type,
      BooleanSupplier stillLoggedIn) {
    if (!stillLoggedIn.getAsBoolean()) return;
    ConfigProfile target;
    try (ProfileManager.Lock lock = manager.lock()) {
      target = resolve(config.getRSProfiles(), lock.getProfiles(), accountHash, displayName, type);
      if (target == null || !stillLoggedIn.getAsBoolean()) return;
      ConfigProfile current = config.getProfile();
      if (current != null && current.getId() == target.getId()) return;
      // Match RuneLite's own profile activation: persist the active flag under its lock,
      // then call switchProfile outside it because synced profiles acquire the same lock.
      lock.getProfiles().forEach(p -> p.setActive(p.getId() == target.getId()));
      lock.dirty();
    }
    if (stillLoggedIn.getAsBoolean()) config.switchProfile(target);
  }

  static ConfigProfile resolve(
      List<RuneScapeProfile> characters,
      List<ConfigProfile> profiles,
      long accountHash,
      String displayName,
      RuneScapeProfileType type) {
    if (type == null || displayName == null || displayName.isBlank()) return null;
    Set<String> keys = new HashSet<>();
    if (accountHash != RuneScapeProfile.ACCOUNT_HASH_INVALID) {
      for (RuneScapeProfile character : characters) {
        if (character.getType() == type && character.getAccountHash() == accountHash)
          keys.add(character.getKey());
      }
    }
    // The actual logged-in player name is the fallback for an existing character
    // whose account hash has not yet been discovered in this client session.
    if (keys.isEmpty())
      for (RuneScapeProfile character : characters) {
        if (character.getType() == type
            && normalize(displayName).equals(normalize(character.getDisplayName())))
          keys.add(character.getKey());
      }
    ConfigProfile target = null;
    for (ConfigProfile profile : profiles) {
      List<String> defaults = profile.getDefaultForRsProfiles();
      if (profile.isInternal() || defaults == null || Collections.disjoint(defaults, keys))
        continue;
      if (target != null && target.getId() != profile.getId()) return null;
      target = profile;
    }
    return target;
  }

  private static String normalize(String name) {
    return name == null
        ? ""
        : name.replace('\u00a0', ' ').replace('_', ' ').trim().toLowerCase(Locale.ROOT);
  }
}
