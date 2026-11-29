package tv.moonga.launcher;

import java.awt.*;
import java.io.IOException;
import java.util.*;
import javax.swing.*;

/** Session/character selection is local to the user; credentials are never written by Moonga. */
final class AccountsPanel extends JPanel {
    private final JComboBox<String> mode = new JComboBox<>(new String[]{"Jagex account", "Standard login"});
    private final JComboBox<JagexCharacters.Character> characters = new JComboBox<>();
    private final JButton refresh = new Theme.Button("Refresh characters", false);
    private final JButton importJagex = new Theme.Button("Link Jagex Launcher", false);
    private final JButton resetCharacters = new Theme.Button("Reset character list", false);
    private final JLabel status = new JLabel("Loading your Jagex characters...");
    private final JButton disconnect = new Theme.Button("Remove old startup link", false);
    private final CharacterLoader characterLoader;
    private final java.util.function.BooleanSupplier legacyLinkPresent;
    private JagexCharacters session;
    private boolean loading;
    private boolean requireDirectImport;
    private long loadGeneration;
    private SwingWorker<JagexCharacters, Void> loadTask;
    interface CharacterLoader { JagexCharacters load(boolean directImport) throws Exception; }
    AccountsPanel() {
        this(direct -> direct ? JagexCharacters.loadFromJagexLauncher() : JagexCharacters.load(),
            () -> JagexIntegration.current().hasStartupLink());
    }
    AccountsPanel(CharacterLoader characterLoader, java.util.function.BooleanSupplier legacyLinkPresent) {
        this.characterLoader = characterLoader;
        this.legacyLinkPresent = legacyLinkPresent;
        setLayout(new GridLayout(0, 1, 0, 7));
        setAlignmentX(Component.LEFT_ALIGNMENT);
        setMaximumSize(new Dimension(Integer.MAX_VALUE, 320));
        setBackground(Theme.PANEL);
        Theme.combo(mode); Theme.combo(characters);
        status.setFont(net.runelite.client.ui.FontManager.getRunescapeSmallFont()); status.setForeground(Theme.MUTED);
        JPanel characterActions = new JPanel(new GridLayout(1, 2, 7, 0)); characterActions.setOpaque(false);
        characterActions.add(refresh); characterActions.add(resetCharacters);
        add(Theme.label("Login method", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED)); add(mode); add(characters); add(importJagex); add(characterActions); add(status);
        add(disconnect);
        importJagex.addActionListener(e -> load(true));
        importJagex.setToolTipText("Load your characters from your own active Jagex Launcher session, then play directly from Moonga.");
        resetCharacters.setToolTipText("Clear only Moonga's loaded character list and session, then test a fresh Jagex import. Your linked characters are unchanged.");
        resetCharacters.addActionListener(e -> resetCharacterList());
        disconnect.setToolTipText("Restore normal RuneLite startup for a link made by an older Moonga version. Your imported characters stay available.");
        disconnect.addActionListener(e -> {
            try { JagexIntegration.current().disconnect(); status.setText("Old startup link removed. Your loaded character list is unchanged."); }
            catch (Exception failure) { showConnectionError(failure); }
            updateEnabled();
        });
        characters.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                JLabel label = (JLabel)super.getListCellRendererComponent(list, value, index, selected, focus);
                label.putClientProperty("html.disable", true); label.setFont(Theme.BODY);
                label.setBackground(selected ? new Color(86, 72, 45) : Theme.CARD); label.setForeground(Theme.TEXT);
                label.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8)); return label;
            }
        });
        mode.addActionListener(e -> updateEnabled());
        refresh.addActionListener(e -> load(false)); updateEnabled(); load(false);
    }
    private void updateEnabled() {
        characters.setEnabled(mode.getSelectedIndex() == 0 && session != null && !loading);
        refresh.setEnabled(mode.getSelectedIndex() == 0 && !loading);
        importJagex.setEnabled(mode.getSelectedIndex() == 0 && !loading);
        resetCharacters.setEnabled(mode.getSelectedIndex() == 0 && (loading || session != null));
        disconnect.setVisible(legacyLinkPresent.getAsBoolean());
    }
    private void resetCharacterList() {
        loadGeneration++;
        if (loadTask != null) loadTask.cancel(true);
        loadTask = null;
        loading = false;
        session = null;
        characters.removeAllItems();
        requireDirectImport = true;
        status.setText("Character list reset. Click Link Jagex Launcher to test a fresh import.");
        status.setToolTipText(null); status.setForeground(Theme.MUTED);
        updateEnabled();
    }
    private void showConnectionError(Exception failure) {
        JOptionPane.showMessageDialog(this, failure.getMessage(), "Jagex connection", JOptionPane.ERROR_MESSAGE);
    }
    private void load(boolean directImport) {
        if (loading) return;
        final long request = ++loadGeneration;
        final boolean fromLauncher = directImport || requireDirectImport;
        loading = true; updateEnabled();
        status.setText(fromLauncher ? "Importing your characters from Jagex Launcher..." : "Loading your Jagex characters...");
        loadTask = new SwingWorker<JagexCharacters, Void>() {
            @Override protected JagexCharacters doInBackground() throws Exception { return characterLoader.load(fromLauncher); }
            @Override protected void done() {
                if (request != loadGeneration) return;
                JagexCharacters.Character old = (JagexCharacters.Character)characters.getSelectedItem();
                characters.removeAllItems();
                try {
                    session = get();
                    requireDirectImport = fromLauncher;
                    for (JagexCharacters.Character character : session.list()) {
                        characters.addItem(character);
                        if (old != null && old.accountId.equals(character.accountId)) characters.setSelectedItem(character);
                    }
                    status.setText(session.list().size() + " characters available. Select one and press Play in Moonga.");
                    status.setToolTipText(null); status.setForeground(Theme.GREEN);
                } catch (Exception error) {
                    status.setForeground(Theme.MUTED);
                    // Keep a working session when an explicit import attempt fails.
                    if (session != null) for (JagexCharacters.Character character : session.list()) characters.addItem(character);
                    status.setText(session == null ? "Open Jagex Launcher and sign in, then choose Link Jagex Launcher." : "Import failed. Your previous character list is still available.");
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    status.setToolTipText(cause.getMessage());
                    if (directImport) JOptionPane.showMessageDialog(AccountsPanel.this, cause.getMessage(), "Character import", JOptionPane.INFORMATION_MESSAGE);
                }
                loadTask = null; loading = false; updateEnabled();
            }
        };
        loadTask.execute();
    }
    Map<String, String> launchEnvironment() throws IOException {
        if (mode.getSelectedIndex() == 1) return Collections.emptyMap();
        JagexCharacters.Character selected = (JagexCharacters.Character)characters.getSelectedItem();
        if (loading) throw new IOException("Wait for the character import to finish.");
        if (session == null || selected == null) throw new IOException("Open Jagex Launcher and sign in, then choose Link Jagex Launcher in Moonga. Select a character and press Play here.");
        Map<String, String> environment = new HashMap<>();
        session.apply(selected, environment);
        return Collections.unmodifiableMap(environment);
    }
}
