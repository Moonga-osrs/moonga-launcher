package tv.moonga.launcher;

import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccountsPanelTest {
    private static JagexCharacters characters(String id) throws IOException {
        return JagexCharacters.parse("synthetic-session", "[{\"accountId\":\"" + id + "\",\"displayName\":\"Synthetic character\"}]");
    }
    private static JButton button(Container container, String text) {
        for (Component child : container.getComponents()) {
            if (child instanceof JButton && text.equals(((JButton)child).getText())) return (JButton)child;
            if (child instanceof Container) { JButton result = button((Container)child, text); if (result != null) return result; }
        }
        return null;
    }
    private static JComboBox<?> list(AccountsPanel panel) { return (JComboBox<?>)panel.getComponent(2); }
    private static void awaitList(AccountsPanel panel, int count) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        boolean[] ready = {false};
        while (!ready[0] && System.nanoTime() < end) {
            SwingUtilities.invokeAndWait(() -> ready[0] = list(panel).getItemCount() == count && button(panel, "Link Jagex Launcher").isEnabled());
            if (!ready[0]) Thread.sleep(10);
        }
        assertTrue("Character load did not settle", ready[0]);
    }

    @Test public void resetClearsLoadedCredentialsAndForcesFreshDirectImport() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AccountsPanel[] panel = new AccountsPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = new AccountsPanel(direct -> {
            if (calls.incrementAndGet() > 1) assertTrue("Reset must bypass saved/inherited session sources", direct);
            return characters("synthetic-" + calls.get());
        }, () -> false));
        awaitList(panel[0], 1);
        SwingUtilities.invokeAndWait(() -> {
            button(panel[0], "Reset character list").doClick();
            assertEquals(0, list(panel[0]).getItemCount()); assertFalse(list(panel[0]).isEnabled());
            assertThrows(IOException.class, panel[0]::launchEnvironment);
            button(panel[0], "Link Jagex Launcher").doClick();
        });
        awaitList(panel[0], 1);
        SwingUtilities.invokeAndWait(() -> {
            try { assertEquals("synthetic-2", panel[0].launchEnvironment().get("JX_CHARACTER_ID")); }
            catch (IOException e) { throw new AssertionError(e); }
        });
        assertEquals(2, calls.get());
    }

    @Test public void resetRejectsAnOlderLoadCompletingAfterANewImport() throws Exception {
        AtomicInteger calls = new AtomicInteger(); CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        AccountsPanel[] panel = new AccountsPanel[1];
        try {
            SwingUtilities.invokeAndWait(() -> panel[0] = new AccountsPanel(direct -> {
                if (calls.incrementAndGet() == 1) {
                    started.countDown(); boolean finished = false;
                    while (!finished) try { release.await(); finished = true; } catch (InterruptedException ignored) { }
                    return characters("stale-character");
                }
                assertTrue(direct); return characters("fresh-character");
            }, () -> false));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                button(panel[0], "Reset character list").doClick();
                button(panel[0], "Link Jagex Launcher").doClick();
            });
            awaitList(panel[0], 1); release.countDown();
            SwingUtilities.invokeAndWait(() -> {
                try { assertEquals("fresh-character", panel[0].launchEnvironment().get("JX_CHARACTER_ID")); }
                catch (IOException e) { throw new AssertionError(e); }
            });
        } finally { release.countDown(); }
    }

    @Test public void failedRefreshAfterResetCannotRestoreThePreviousList() throws Exception {
        AtomicInteger calls = new AtomicInteger(); AccountsPanel[] panel = new AccountsPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = new AccountsPanel(direct -> {
            if (calls.incrementAndGet() == 1) return characters("old-character");
            assertTrue("Refresh after reset must also use direct import", direct);
            throw new IOException("Synthetic unavailable session");
        }, () -> false));
        awaitList(panel[0], 1);
        SwingUtilities.invokeAndWait(() -> {
            button(panel[0], "Reset character list").doClick(); button(panel[0], "Refresh characters").doClick();
        });
        awaitList(panel[0], 0);
        SwingUtilities.invokeAndWait(() -> assertThrows(IOException.class, panel[0]::launchEnvironment));
    }
}
