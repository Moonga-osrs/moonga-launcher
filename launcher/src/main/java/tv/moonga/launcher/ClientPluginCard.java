package tv.moonga.launcher;
import java.awt.*;
import javax.swing.*;
import net.runelite.client.ui.FontManager;
/** Compact client-only card; the launcher's larger library layout is unchanged. */
final class ClientPluginCard extends JPanel {
 ClientPluginCard(Catalog.Entry entry,PluginStore.Installed installed,boolean compatible,boolean busy,Runnable install,Runnable remove){
  this(entry,installed,compatible,busy,install,remove,null);
 }
 ClientPluginCard(Catalog.Entry entry,PluginStore.Installed installed,boolean compatible,boolean busy,Runnable install,Runnable remove,Runnable settings){
  this(entry,installed,compatible,busy,install,remove,settings,null);
 }
 ClientPluginCard(Catalog.Entry entry,PluginStore.Installed installed,boolean compatible,boolean busy,Runnable install,Runnable remove,Runnable settings,java.util.function.Consumer<Boolean> enabled){
  super(new BorderLayout(7,0));setBackground(Theme.CARD);setBorder(Theme.inset(7));
  JLabel icon=new JLabel(Theme.pluginIcon(entry.id,48));icon.setVerticalAlignment(SwingConstants.CENTER);
  JPanel identity=Theme.panel(new BorderLayout(0,4),Theme.CARD);
  JPanel image=Theme.panel(new BorderLayout(),Theme.CARD);image.add(icon,BorderLayout.CENTER);
  JLabel version=Theme.label(installed==null?entry.version:installed.entry.version,FontManager.getRunescapeSmallFont(),Theme.MUTED);version.setHorizontalAlignment(SwingConstants.CENTER);version.setName("plugin-version");image.add(version,BorderLayout.SOUTH);
  identity.add(image,BorderLayout.CENTER);add(identity,BorderLayout.WEST);
  JPanel text=Theme.panel(new BorderLayout(0,5),Theme.CARD),heading=Theme.panel(new BorderLayout(5,0),Theme.CARD);
  String display=entry.name.replace("Moonga ","").replace("Login Character Selector (Beta)","Character Select").replace(" (Experimental)","");
  JLabel title=Theme.label(display,FontManager.getRunescapeBoldFont(),Theme.TEXT);title.setToolTipText(entry.name);heading.add(title,BorderLayout.CENTER);
  heading.add(Theme.label("Moonga",FontManager.getRunescapeSmallFont(),Theme.MUTED),BorderLayout.EAST);text.add(heading,BorderLayout.NORTH);
  JTextArea description=Theme.text(entry.description,3);description.setFont(FontManager.getRunescapeFont());description.setToolTipText(entry.description);text.add(description,BorderLayout.CENTER);
  JPanel bottom=Theme.panel(new BorderLayout(4,0),Theme.CARD);
  JPanel actions=Theme.panel(new FlowLayout(FlowLayout.RIGHT,5,0),Theme.CARD);
  if(installed!=null&&enabled!=null){
   java.awt.image.BufferedImage on=net.runelite.client.util.ImageUtil.loadImageResource(net.runelite.client.plugins.config.ConfigPlugin.class,"switcher_on.png");
   java.awt.image.BufferedImage off=net.runelite.client.util.ImageUtil.flipImage(net.runelite.client.util.ImageUtil.luminanceScale(net.runelite.client.util.ImageUtil.grayscaleImage(on),0.61f),true,false);
   JToggleButton toggle=new JToggleButton(new ImageIcon(off));toggle.setSelectedIcon(new ImageIcon(on));toggle.setSelected(installed.enabled);
   net.runelite.client.util.SwingUtil.removeButtonDecorations(toggle);toggle.setPreferredSize(new Dimension(25,22));toggle.setEnabled(!busy);
   toggle.getAccessibleContext().setAccessibleName("Enable plugin");toggle.setToolTipText(installed.enabled?"Disable plugin":"Enable plugin");
   toggle.addActionListener(e->enabled.accept(toggle.isSelected()));actions.add(toggle);
  }
  if(installed!=null&&settings!=null){
  JButton gear=new JButton(new ImageIcon(net.runelite.client.util.ImageUtil.loadImageResource(net.runelite.client.plugins.config.ConfigPlugin.class,"config_edit_icon.png")));
  gear.setBorderPainted(false);gear.setContentAreaFilled(false);gear.setFocusPainted(false);gear.setMargin(new Insets(0,2,0,2));gear.setPreferredSize(new Dimension(22,22));
  gear.getAccessibleContext().setAccessibleName("Plugin settings");gear.setToolTipText(installed==null?"Install this plugin to open its settings":"Open settings for "+entry.name);gear.setEnabled(!busy&&installed!=null&&settings!=null);gear.addActionListener(e->{if(settings!=null)settings.run();});actions.add(gear); }
  JButton action=new Theme.Button(installed==null?"Install":"Remove",installed==null);action.setFont(FontManager.getRunescapeFont());action.setBackground(installed==null?new Color(0,180,30):new Color(190,40,40));action.setBorder(BorderFactory.createEmptyBorder(1,8,1,8));action.setPreferredSize(new Dimension(82,23));action.setEnabled(!busy&&(installed!=null||compatible));action.setToolTipText(installed==null?(compatible?"Install plugin":"Waiting for a compatible plugin release"):"Remove plugin");action.addActionListener(e->{if(installed==null)install.run();else remove.run();});actions.add(action);bottom.add(actions,BorderLayout.EAST);text.add(bottom,BorderLayout.SOUTH);add(text,BorderLayout.CENTER);
  setAlignmentX(Component.LEFT_ALIGNMENT);setPreferredSize(new Dimension(260,128));setMinimumSize(new Dimension(0,128));setMaximumSize(new Dimension(Integer.MAX_VALUE,128));
 }
}
