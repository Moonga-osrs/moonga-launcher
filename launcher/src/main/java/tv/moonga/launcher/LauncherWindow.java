package tv.moonga.launcher;

import java.awt.*;
import java.io.IOException;
import java.net.URL;
import java.util.*;
import javax.swing.*;

final class LauncherWindow {
    private final JFrame frame = new JFrame("Moonga Launcher");
    private final AccountsPanel accounts = new AccountsPanel();
    private final JCheckBox separate = new JCheckBox("Use a separate RuneLite profile", false);
    private final JButton start = new Theme.Button("Play", true);
    private final JButton safe = new Theme.Button("Start without Moonga plugins", false);
    private final JTextArea status = Theme.text("Preparing launcher...", 2);
    private final JButton retry = new Theme.Button("Retry", false);
    private boolean launching;
    private LibraryPanel library;
    private final CardLayout pages = new CardLayout();
    private final JPanel content = Theme.panel(pages, Theme.BACK);
    private final java.util.List<NavButton> navigation = new ArrayList<>();
    static void open() { new LauncherWindow().show(); }
    private void show() {
        URL icon = Main.class.getResource("/moonga.png"); if (icon != null) frame.setIconImage(new ImageIcon(icon).getImage());
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JPanel shell = Theme.panel(new BorderLayout(), Theme.BACK);
        shell.add(sidebar(), BorderLayout.WEST);
        content.add(play(), "Play"); content.add(library = new LibraryPanel(), "Plugin Hub"); content.add(about(), "About");
        shell.add(content, BorderLayout.CENTER);
        start.addActionListener(e -> launch(false)); safe.addActionListener(e -> launch(true));
        frame.setContentPane(shell); frame.setSize(940, 760); frame.setMinimumSize(new Dimension(820, 710));
        frame.setLocationRelativeTo(null); select("Play"); frame.setVisible(true);
        LaunchStatus.listen(message->SwingUtilities.invokeLater(()->status.setText(message)));
        retry.addActionListener(e->prepare());
        prepare();
    }
    private void prepare() {
        retry.setVisible(false);status.setToolTipText(null);
        status.setText("Updating plugins...");
        PluginUpdates.start().whenComplete((unused,error)->SwingUtilities.invokeLater(()->{
            if(library!=null)library.refresh();
            if(launching)return;
            if(error==null)status.setText("Ready — installed plugins are up to date.");
            else showFailure(error);
        }));
    }
    private void showFailure(Throwable error) {
        while((error instanceof java.util.concurrent.CompletionException||error instanceof java.util.concurrent.ExecutionException)&&error.getCause()!=null)error=error.getCause();
        status.setText("Not ready — " + error.getMessage());status.setToolTipText(error.getMessage());retry.setVisible(true);
    }
    private JPanel sidebar() {
        JPanel side = Theme.panel(new BorderLayout(0, 28), Theme.PANEL);
        side.setPreferredSize(new Dimension(190, 0)); side.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.BORDER));
        JPanel inner = Theme.panel(new BorderLayout(0, 30), side.getBackground()); inner.setBorder(Theme.inset(20)); side.add(inner);
        JPanel brand = Theme.panel(new BorderLayout(0, 9), side.getBackground());
        JLabel emblem = new JLabel(Theme.pluginIcon("moonga", 66)); brand.add(emblem, BorderLayout.NORTH);
        brand.add(Theme.label("MOONGA", Theme.title(24), Theme.TEXT), BorderLayout.CENTER);
        brand.add(Theme.label("RuneLite Launcher", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED), BorderLayout.SOUTH); inner.add(brand, BorderLayout.NORTH);
        JPanel menu = Theme.panel(new GridLayout(0, 1, 0, 8), side.getBackground());
        for (String name : new String[]{"Play", "Plugin Hub", "About"}) {
            NavButton button = new NavButton(name); button.addActionListener(e -> select(name)); navigation.add(button); menu.add(button);
        }
        JPanel menuHolder = Theme.panel(new BorderLayout(), side.getBackground()); menuHolder.add(menu, BorderLayout.NORTH); inner.add(menuHolder, BorderLayout.CENTER);
        JPanel footer = Theme.panel(new GridLayout(0, 1, 0, 6), side.getBackground());
        footer.add(Theme.label("Your characters.", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED));
        footer.add(Theme.label("Your plugins.", net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.MUTED));
        footer.add(Theme.label("v" + AppConfig.INSTANCE.version, net.runelite.client.ui.FontManager.getRunescapeSmallFont(), Theme.TEXT)); inner.add(footer, BorderLayout.SOUTH);
        return side;
    }
    private void select(String page) {
        pages.show(content, page);
        for (NavButton button : navigation) { button.active = button.getText().equals(page); button.repaint(); }
    }
    private JPanel play() {
        JPanel page = Theme.panel(new BorderLayout(0, 18), Theme.BACK); page.setBorder(Theme.inset(26));
        JPanel heading = Theme.panel(new BorderLayout(0, 7), Theme.BACK);
        heading.add(Theme.label("WELCOME BACK", Theme.title(24), Theme.TEXT), BorderLayout.NORTH);
        heading.add(Theme.label("Choose your character. Begin your adventure.", Theme.BODY, Theme.MUTED), BorderLayout.SOUTH); page.add(heading, BorderLayout.NORTH);
        JPanel body = Theme.panel(new GridBagLayout(), Theme.BACK);
        GridBagConstraints c = new GridBagConstraints(); c.gridx = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.NORTH; c.insets = new Insets(0, 0, 16, 0);
        Theme.StonePanel hero = new Theme.StonePanel(new BorderLayout(16, 0)); hero.setBorder(Theme.inset(18));
        hero.add(new JLabel(Theme.pluginIcon("moonga", 62)), BorderLayout.WEST);
        JPanel heroText = Theme.panel(new BorderLayout(0, 7), Theme.PANEL); heroText.setOpaque(false);
        heroText.add(Theme.label("A world of adventures", Theme.title(20), Theme.TEXT), BorderLayout.NORTH);
        heroText.add(Theme.text("RuneLite, your characters and your Moonga plugins. All in one place.", 2), BorderLayout.CENTER); hero.add(heroText, BorderLayout.CENTER);
        c.gridy = 0; body.add(hero, c);
        JPanel accountCard = Theme.panel(new BorderLayout(0, 12), Theme.PANEL); accountCard.setBorder(Theme.frame(16));
        accountCard.add(Theme.label("YOUR CHARACTER", Theme.BODY.deriveFont(Font.BOLD, 12), Theme.TEXT), BorderLayout.NORTH); accountCard.add(accounts, BorderLayout.CENTER);
        c.gridy = 1; body.add(accountCard, c);
        JPanel launch = Theme.panel(new BorderLayout(0, 10), Theme.BACK);
        separate.setOpaque(false); separate.setForeground(Theme.MUTED); separate.setFont(Theme.BODY); separate.setFocusPainted(false);
        Theme.checkbox(separate);
        launch.add(separate, BorderLayout.NORTH);
        JPanel buttons = Theme.panel(new BorderLayout(0, 9), Theme.BACK); start.setPreferredSize(new Dimension(400, 40)); buttons.add(start, BorderLayout.NORTH);
        safe.setPreferredSize(new Dimension(400, 34)); buttons.add(safe, BorderLayout.SOUTH); launch.add(buttons, BorderLayout.CENTER);
        c.gridy = 2; body.add(launch, c);
        c.gridy = 3; c.weighty = 1; c.insets = new Insets(0, 0, 0, 0); body.add(Theme.panel(new BorderLayout(), Theme.BACK), c);
        JPanel progress=Theme.panel(new BorderLayout(8,0),Theme.BACK);progress.add(status,BorderLayout.CENTER);retry.setVisible(false);progress.add(retry,BorderLayout.EAST);
        page.add(body, BorderLayout.CENTER); page.add(progress, BorderLayout.SOUTH); return page;
    }
    private void launch(boolean safeMode) {
        final Map<String, String> environment;
        try { environment = accounts.launchEnvironment(); }
        catch (IOException e) { JOptionPane.showMessageDialog(frame, e.getMessage(), "Jagex account", JOptionPane.INFORMATION_MESSAGE); return; }
        final boolean useSeparateProfile = separate.isSelected();
        launching=true;retry.setVisible(false);start.setEnabled(false); safe.setEnabled(false); status.setText("Preparing client...");
        new SwingWorker<Process, Void>() {
            @Override protected Process doInBackground() throws Exception {
                return Main.launch(AppConfig.INSTANCE.installDir, safeMode ? java.util.List.of("--client", "--safe-mode") : java.util.List.of("--client"), useSeparateProfile, environment);
            }
            @Override protected void done() {
                launching=false;start.setEnabled(true); safe.setEnabled(true);
                try { get(); status.setText("RuneLite started. You can choose another character."); }
                catch (Exception e) {
                    showFailure(e); Throwable cause = e.getCause() == null ? e : e.getCause();
                    JOptionPane.showMessageDialog(frame, cause.getMessage(), "Launch failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }
    private JPanel about() {
        JPanel page = Theme.panel(new BorderLayout(0, 18), Theme.BACK); page.setBorder(Theme.inset(26));
        page.add(Theme.label("ABOUT MOONGA", Theme.title(24), Theme.TEXT), BorderLayout.NORTH);
        JTextArea text = Theme.text("An independent, open-source launcher for RuneLite.\n\nManage your Jagex characters and discover plugins from the Moonga Plugin Hub.\n\nMoonga plugins are distributed separately from RuneLite's official Plugin Hub.\n\nMoonga " + AppConfig.INSTANCE.version + "\nBundled RuneLite " + AppConfig.INSTANCE.runeLiteVersion + " (official updates checked before Play)" + "\n\nLauncher updates\n" + (AppConfig.INSTANCE.updateUrl.isEmpty() ? "This build uses the bundled catalog. Online updates have not been configured." : "Signed updates are checked when the launcher starts.") + "\n\nYour data and logs\n" + AppConfig.INSTANCE.dataDir, 16);
        text.setForeground(Theme.TEXT); text.setBorder(Theme.frame(18)); text.setOpaque(true); text.setBackground(Theme.PANEL);
        JScrollPane scroll = new JScrollPane(text); Theme.scroll(scroll); page.add(scroll, BorderLayout.CENTER);
        JPanel updates=Theme.panel(new BorderLayout(0,8),Theme.BACK);
        JTextArea result=Theme.text(Updates.status(),3);
        JButton check=new Theme.Button("Check launcher updates",false);
        check.addActionListener(e->{
            check.setEnabled(false);result.setText("Checking launcher updates...");
            new SwingWorker<java.nio.file.Path,Void>() {
                protected java.nio.file.Path doInBackground() throws Exception{return Updates.selectPayload();}
                protected void done(){
                    check.setEnabled(true);
                    try{
                        java.nio.file.Path selected=get();result.setText(Updates.status());
                        if(!selected.equals(AppConfig.INSTANCE.installDir)&&JOptionPane.showConfirmDialog(frame,"The launcher update is verified. Restart the launcher now? Open game clients will stay running.","Launcher update",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
                            Process updated=Main.launch(selected,java.util.List.of("--ui"),false);
                            if(updated.waitFor(1500,java.util.concurrent.TimeUnit.MILLISECONDS)){Updates.rollback(selected);result.setText(Updates.status());}
                            else frame.dispose();
                        }
                    }catch(Exception failure){result.setText("Launcher update failed. Your installed version and data have been retained.");}
                }
            }.execute();
        });
        updates.add(result,BorderLayout.CENTER);updates.add(check,BorderLayout.SOUTH);page.add(updates,BorderLayout.SOUTH);return page;
    }
    private static final class NavButton extends JButton {
        boolean active;
        NavButton(String text) { super(text); setPreferredSize(new Dimension(150, 42)); setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (active || getModel().isRollover()) { g.setColor(Theme.PANEL); g.fillRoundRect(0, 0, getWidth(), getHeight(), 6, 6); }
            if (active) { g.setColor(Theme.TEXT); g.fillRect(0, 9, 3, getHeight() - 18); }
            g.setFont(Theme.BODY.deriveFont(Font.BOLD, 14f)); g.setColor(active ? Theme.TEXT : Theme.MUTED); g.drawString(getText(), 16, 26);
            if (isFocusOwner()) { g.setColor(Theme.TEXT); g.drawRect(3, 3, getWidth() - 7, getHeight() - 7); } g.dispose();
        }
    }
}
