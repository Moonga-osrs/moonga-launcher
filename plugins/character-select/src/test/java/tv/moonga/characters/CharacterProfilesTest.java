package tv.moonga.characters;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.*;
import net.runelite.client.config.*;
import org.junit.Test;
import org.mockito.InOrder;

public class CharacterProfilesTest {
  private ConfigProfile profile(long id, String name, String... keys) {
    ConfigProfile profile = mock(ConfigProfile.class);
    when(profile.getId()).thenReturn(id);
    when(profile.getName()).thenReturn(name);
    when(profile.getDefaultForRsProfiles()).thenReturn(Arrays.asList(keys));
    when(profile.isInternal()).thenReturn(name.startsWith("$"));
    return profile;
  }

  private RuneScapeProfile character(
      String name, long hash, RuneScapeProfileType type, String key) {
    return new RuneScapeProfile(name, type, hash, key);
  }

  @Test
  public void usesLinkedProfileEvenWhenItsNameDiffersFromCharacter() {
    ConfigProfile main = profile(1, "Main", "main"), alts = profile(2, "Alt accounts", "alt");
    assertSame(
        alts,
        CharacterProfiles.resolve(
            Arrays.asList(
                character("Character One", 11, RuneScapeProfileType.STANDARD, "main"),
                character("Character Two", 22, RuneScapeProfileType.STANDARD, "alt")),
            Arrays.asList(main, alts),
            22,
            "Character Two",
            RuneScapeProfileType.STANDARD));
  }

  @Test
  public void fallsBackToVerifiedPlayerNameWhenHashNotKnown() {
    ConfigProfile expected = profile(2, "Alt accounts", "alt");
    assertSame(
        expected,
        CharacterProfiles.resolve(
            List.of(character("Character Two", 22, RuneScapeProfileType.STANDARD, "alt")),
            List.of(expected),
            -1,
            "character_two",
            RuneScapeProfileType.STANDARD));
  }

  @Test
  public void accountRenameKeepsExistingHashAssociation() {
    ConfigProfile expected = profile(2, "Alt accounts", "alt");
    assertSame(
        expected,
        CharacterProfiles.resolve(
            List.of(character("Old Name", 22, RuneScapeProfileType.STANDARD, "alt")),
            List.of(expected),
            22,
            "New Name",
            RuneScapeProfileType.STANDARD));
  }

  @Test
  public void doesNotUseAnotherWorldTypesDefault() {
    ConfigProfile expected = profile(2, "League", "league");
    assertNull(
        CharacterProfiles.resolve(
            List.of(
                character(
                    "Character Two", 22, RuneScapeProfileType.DEMONIC_PACTS_LEAGUE, "league")),
            List.of(expected),
            22,
            "Character Two",
            RuneScapeProfileType.STANDARD));
  }

  @Test
  public void neverGuessesByProfileNameOrChoosesAnAmbiguousDefault() {
    RuneScapeProfile character =
        character("Character Two", 22, RuneScapeProfileType.STANDARD, "alt");
    assertNull(
        CharacterProfiles.resolve(
            List.of(character),
            List.of(profile(1, "Character Two")),
            22,
            "Character Two",
            RuneScapeProfileType.STANDARD));
    assertNull(
        CharacterProfiles.resolve(
            List.of(character),
            List.of(profile(1, "A", "alt"), profile(2, "B", "alt")),
            22,
            "Character Two",
            RuneScapeProfileType.STANDARD));
  }

  @Test
  public void switchesThroughNativeApiOnlyAfterReleasingProfileLock() {
    ConfigManager config = mock(ConfigManager.class);
    ProfileManager manager = mock(ProfileManager.class);
    ProfileManager.Lock lock = mock(ProfileManager.Lock.class);
    when(manager.lock()).thenReturn(lock);
    ConfigProfile old = profile(1, "Main"), target = profile(2, "Alt accounts", "alt");
    when(lock.getProfiles()).thenReturn(Arrays.asList(old, target));
    when(config.getProfile()).thenReturn(old);
    when(config.getRSProfiles())
        .thenReturn(List.of(character("Character Two", 22, RuneScapeProfileType.STANDARD, "alt")));
    new CharacterProfiles(config, manager)
        .apply(22, "Character Two", RuneScapeProfileType.STANDARD, () -> true);
    verify(old).setActive(false);
    verify(target).setActive(true);
    verify(lock).dirty();
    InOrder order = inOrder(lock, config);
    order.verify(lock).close();
    order.verify(config).switchProfile(target);
  }

  @Test
  public void doesNotSwitchAnAlreadyActiveProfileOrALoggedOutCharacter() {
    ConfigManager config = mock(ConfigManager.class);
    ProfileManager manager = mock(ProfileManager.class);
    ProfileManager.Lock lock = mock(ProfileManager.Lock.class);
    when(manager.lock()).thenReturn(lock);
    ConfigProfile target = profile(2, "Alt accounts", "alt");
    when(lock.getProfiles()).thenReturn(List.of(target));
    when(config.getProfile()).thenReturn(target);
    when(config.getRSProfiles())
        .thenReturn(List.of(character("Character Two", 22, RuneScapeProfileType.STANDARD, "alt")));
    new CharacterProfiles(config, manager)
        .apply(22, "Character Two", RuneScapeProfileType.STANDARD, () -> true);
    verify(config, never()).switchProfile(any());
    verify(lock, never()).dirty();
    reset(config, manager);
    new CharacterProfiles(config, manager)
        .apply(22, "Character Two", RuneScapeProfileType.STANDARD, () -> false);
    verifyNoInteractions(config, manager);
  }
}
