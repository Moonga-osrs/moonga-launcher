package tv.moonga.launcher;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

/** A RuneLite-like plugin browser, shared by the launcher and client sidebar. */
final class LibraryPanel extends JPanel {
    private final boolean compact;
    private final LivePlugins live;
    private final java.util.function.Consumer<Catalog.Entry> openSettings;
    private final PluginList rows = new PluginList();
    private final JScrollPane scroll = new JScrollPane(rows);
    private final JTextField search = new JTextField();
    private final JComboBox<String> filter = new JComboBox<>(new String[]{"All plugins", "Installed", "Updates"});
    private final JLabel count = Theme.label("Loading catalog...", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED);
    private final JTextArea status = Theme.text("Loading Moonga Plugin Hub...", 2);
    private final JButton refresh = new Theme.Button("Refresh hub", false);
    private Catalog.Source source;
    private PluginStore store;
    private List<PluginStore.Installed> installed = Collections.emptyList();
    private boolean busy;
    private boolean starting;
    private boolean stateRefreshPending;
    private final Map<String,String> errors = new HashMap<>();
    private final Map<String,Runnable> retries = new HashMap<>();
    private final javax.swing.Timer updateTimer = new javax.swing.Timer(5 * 60 * 1000, e -> { if (!busy) refresh(); });
    LibraryPanel() { this(false); }
    LibraryPanel(boolean compact) { this(compact, null); }
    LibraryPanel(boolean compact, LivePlugins live) { this(compact, live, null); }
    LibraryPanel(boolean compact, LivePlugins live, java.util.function.Consumer<Catalog.Entry> openSettings) {
        this.compact = compact; this.live = live; this.openSettings = openSettings;
        setLayout(new BorderLayout(0, 8)); setBackground(Theme.BACK); setBorder(Theme.inset(compact ? 6 : 22));
        JPanel header = Theme.panel(new BorderLayout(0, 10), Theme.BACK);
        JPanel heading = Theme.panel(new BorderLayout(5, 4), Theme.BACK);
        heading.add(Theme.label("MOONGA PLUGIN HUB", Theme.title(compact ? 18 : 24), Theme.TEXT), BorderLayout.NORTH);
        if (!compact) heading.add(count, BorderLayout.SOUTH); header.add(heading, BorderLayout.NORTH);
        JPanel controls = Theme.panel(new BorderLayout(0, 8), Theme.BACK);
        search.setFont(Theme.BODY); search.setForeground(Theme.TEXT); search.setCaretColor(Theme.TEXT); search.setBackground(Theme.CARD);
        search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.BORDER), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        search.setToolTipText("Search plugins by name or description"); search.getAccessibleContext().setAccessibleName("Search plugins");
        JPanel searchBox = Theme.panel(new BorderLayout(0, 4), Theme.BACK);
        search.putClientProperty("JTextField.placeholderText", "Search plugins...");
        searchBox.add(search, BorderLayout.CENTER); controls.add(searchBox, BorderLayout.NORTH);
        Theme.combo(filter); if (!compact) controls.add(filter, BorderLayout.SOUTH); header.add(controls, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS)); rows.setBackground(Theme.BACK);
        Theme.scroll(scroll); add(scroll, BorderLayout.CENTER);
        JPanel footer = Theme.panel(new BorderLayout(0, 8), Theme.BACK);
        status.setFont(net.runelite.client.ui.FontManager.getRunescapeSmallFont()); footer.add(status, BorderLayout.NORTH); JPanel refreshRow = Theme.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), Theme.BACK); refreshRow.add(refresh); footer.add(refreshRow, BorderLayout.SOUTH); add(footer, BorderLayout.SOUTH);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { render(); }
            public void removeUpdate(DocumentEvent e) { render(); }
            public void changedUpdate(DocumentEvent e) { render(); }
        });
        filter.addActionListener(e -> render()); refresh.addActionListener(e -> refresh()); refresh();
    }
    private interface Work { void run() throws Exception; }
    void setStarting(boolean value){starting=value;render();}
    void pluginStateChanged() {
        if(stateRefreshPending)return;stateRefreshPending=true;
        SwingUtilities.invokeLater(()->{
            stateRefreshPending=false;if(busy||starting)return;
            if(live!=null&&store!=null)for(PluginStore.Installed plugin:installed) {
                boolean enabled=live.isEnabled(plugin.entry,plugin.enabled);
                if(enabled!=plugin.enabled)try {store.enabled(plugin.entry.id,enabled);plugin.enabled=enabled;}
                catch(Exception failure){status.setText("Could not save plugin state. Refresh to retry.");}
            }
            render();
        });
    }
    @Override public void addNotify() { super.addNotify(); updateTimer.start(); }
    @Override public void removeNotify() { updateTimer.stop(); super.removeNotify(); }
    private void task(String message, Work work) {
        task(null,message,work);
    }
    private void task(String id,String message, Work work) {
        if (busy||starting) return;
        if(id!=null){errors.remove(id);retries.put(id,()->task(id,message,work));}
        busy = true; refresh.setEnabled(false); enableButtons(rows, false); status.setText(message);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                try { work.run(); } finally { if (store != null) installed = new ArrayList<>(store.read().plugins); } return null;
            }
            @Override protected void done() {
                try { get(); if(id!=null)retries.remove(id);status.setText(live == null ? "Changes apply when you next start RuneLite." : "Plugin changes apply immediately to this client."); }
                catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    status.setText("Could not complete the operation."); status.setToolTipText(cause.getMessage());
                    if(id!=null)errors.put(id,cause.getMessage()==null?"Operation failed. Please retry.":cause.getMessage());
                    else JOptionPane.showMessageDialog(LibraryPanel.this, cause.getMessage(), "Moonga Plugin Hub", JOptionPane.ERROR_MESSAGE);
                }
                busy = false; refresh.setEnabled(true); render();
            }
        }.execute();
    }
    void refresh() {
        task("Loading plugin catalog...", () -> {
            if (store == null) store = new PluginStore(AppConfig.INSTANCE.dataDir);
            source = Catalog.load();
            // Installed plugins update in the launcher startup/Play gate, not during sidebar browsing.
        });
    }
    private void render() {
        if (source == null) return;
        Point position=scroll.getViewport().getViewPosition();
        rows.removeAll(); Map<String, PluginStore.Installed> local = new LinkedHashMap<>();
        for (PluginStore.Installed p : installed) local.put(p.entry.id, p);
        int shown = 0, total = 0;
        for (Catalog.Entry entry : source.catalog.plugins) {
            PluginStore.Installed p = local.remove(entry.id); total++;
            if(p!=null&&p.recoveryMessage!=null&&!errors.containsKey(entry.id)){
                errors.put(entry.id,p.recoveryMessage);
                retries.put(entry.id,()->task(entry.id,"Retrying " + entry.name + "...",()->store.install(source,entry,live)));
            }
            if (matches(entry, p, true)) {
                JPanel card=card(entry,p,true);
                if(errors.containsKey(entry.id)) {
                    JPanel wrapper=Theme.panel(new BorderLayout(0,4),Theme.CARD);wrapper.add(card,BorderLayout.CENTER);
                    JPanel failure=Theme.panel(new BorderLayout(5,0),Theme.CARD);
                    JTextArea detail=Theme.text(errors.get(entry.id),2);detail.setForeground(new Color(240,130,110));failure.add(detail,BorderLayout.CENTER);
                    JButton retry=new Theme.Button("Retry",false);retry.setEnabled(!busy);retry.addActionListener(e->{Runnable action=retries.get(entry.id);if(action!=null)action.run();});failure.add(retry,BorderLayout.EAST);
                    wrapper.add(failure,BorderLayout.SOUTH);wrapper.setMaximumSize(new Dimension(Integer.MAX_VALUE,card.getPreferredSize().height+65));wrapper.setAlignmentX(Component.LEFT_ALIGNMENT);rows.add(wrapper);
                }else rows.add(card);
                rows.add(Box.createVerticalStrut(10)); shown++;
            }
        }
        count.setText(shown + " of " + total + " plugins  |  " + ("file".equals(source.base.getScheme()) ? "Bundled catalog" : "Moonga catalog"));
        if (shown == 0) {
            JPanel empty = Theme.panel(new BorderLayout(0, 8), Theme.PANEL); empty.setBorder(Theme.frame(16));
            empty.add(Theme.label("No plugins found", Theme.BODY.deriveFont(Font.BOLD), Theme.TEXT), BorderLayout.NORTH);
            empty.add(Theme.text("Try another search or filter.", 2), BorderLayout.CENTER); empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, 100)); rows.add(empty);
        }
        rows.revalidate(); rows.repaint();
        SwingUtilities.invokeLater(() -> scroll.getViewport().setViewPosition(new Point(0,Math.min(position.y,Math.max(0,rows.getHeight()-scroll.getViewport().getHeight())))));
    }
    private boolean updateAvailable(Catalog.Entry entry, PluginStore.Installed p, boolean available) {
        if (!available || p == null) return false;
        try { return Updates.compare(entry.version, p.entry.version) > 0; }
        catch (java.io.IOException invalid) { return false; }
    }
    private boolean matches(Catalog.Entry entry, PluginStore.Installed p, boolean available) {
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        if (!(entry.name + " " + entry.description + " " + entry.id).toLowerCase(Locale.ROOT).contains(query)) return false;
        return filter.getSelectedIndex() == 0 || (filter.getSelectedIndex() == 1 && p != null) || (filter.getSelectedIndex() == 2 && updateAvailable(entry, p, available));
    }
    private JPanel card(Catalog.Entry entry, PluginStore.Installed p, boolean available) {
        if(compact) { if(p!=null&&live!=null)p.enabled=live.isEnabled(entry,p.enabled); return new ClientPluginCard(entry,p,true,busy||starting,
            ()->task(entry.id,"Installing " + entry.name + "...",()->store.install(source,entry,live)),
            ()->task(entry.id,"Removing plugin...",()->{if(live!=null)live.remove(p.entry);store.remove(entry.id);}),
                        openSettings==null||live==null||!live.hasConfiguration(entry)?null:()->openSettings.accept(entry),
            enabled->task(entry.id,enabled?"Enabling plugin...":"Disabling plugin...",()->{
                boolean before=p.enabled;
                store.enabled(entry.id,enabled);
                try {if(live!=null)live.enabled(store,p.entry,enabled);}
                catch(Exception failure){store.enabled(entry.id,before);throw failure;}
            })); }
        boolean update = updateAvailable(entry, p, available);
        JPanel card = Theme.panel(new BorderLayout(7, 0), Theme.CARD); card.setBorder(Theme.inset(compact ? 5 : 9));
        JLabel icon = new JLabel(Theme.pluginIcon(entry.id, compact ? 44 : 48));
        icon.setVerticalAlignment(SwingConstants.CENTER); card.add(icon, BorderLayout.WEST);
        JPanel details = Theme.panel(new BorderLayout(4, 4), Theme.CARD);
        JPanel heading = Theme.panel(new BorderLayout(4, 0), Theme.CARD);
        String displayName = entry.name.replace("Moonga ", "").replace("Login Character Selector (Beta)", "Character Select").replace(" (Experimental)", "");
        JLabel name = Theme.label(displayName, net.runelite.client.ui.FontManager.getRunescapeBoldFont(), Theme.TEXT);
        name.setToolTipText(entry.name); heading.add(name, BorderLayout.CENTER);
        heading.add(Theme.label("Moonga", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED), BorderLayout.EAST);
        details.add(heading, BorderLayout.NORTH);
        JTextArea description = Theme.text(entry.description, 2); description.setToolTipText(entry.description);
        description.setFont(Theme.BODY); details.add(description, BorderLayout.CENTER);
        card.add(details, BorderLayout.CENTER);
        JPanel actions = Theme.panel(new FlowLayout(FlowLayout.RIGHT, 4, 0), Theme.CARD);
        boolean compatible = true;
        if (available && compatible && (p == null || update)) {
            JButton install = new Theme.Button(p == null ? "Install" : "Update", true);
            install.addActionListener(e -> task(entry.id,"Installing " + entry.name + "...", () -> { store.install(source, entry, live); })); actions.add(install);
        }
        if (p != null) {
            JButton remove = new Theme.Button("Remove", false); remove.setBackground(new Color(190, 40, 40)); remove.setToolTipText("Remove " + entry.name);
            remove.addActionListener(e -> task(entry.id,"Removing plugin...", () -> { if (live != null) live.remove(p.entry);store.remove(entry.id); })); actions.add(remove);
        }
        for (Component child : actions.getComponents()) {
            if (child instanceof JButton) {
                JButton button = (JButton)child;
                button.setMargin(new Insets(0, 7, 0, 7));
                button.setPreferredSize(new Dimension(button.getPreferredSize().width, 23));
            }
        }
        enableButtons(actions, !busy);
        JPanel bottom = Theme.panel(new BorderLayout(4, 0), Theme.CARD);
        bottom.add(Theme.label(compatible ? "v" + entry.version : "Awaiting compatible update", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED), BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST); details.add(bottom, BorderLayout.SOUTH);
        int height = compact ? 108 : 106;
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setPreferredSize(new Dimension(compact ? 220 : 500, height));
        card.setMinimumSize(new Dimension(0, height));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return card;
    }
    private static void enableButtons(Container c, boolean enabled) {
        for (Component child : c.getComponents()) { if (child instanceof AbstractButton) child.setEnabled(enabled); if (child instanceof Container) enableButtons((Container)child, enabled); }
    }
    private static final class PluginList extends JPanel implements Scrollable {
        public Dimension getPreferredScrollableViewportSize() { return new Dimension(400, 400); }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 22; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(22, visible.height - 22); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
