package tv.moonga.launcher;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ClientPluginCardTest {
 private Catalog.Entry entry(){Catalog.Entry e=new Catalog.Entry();e.id="character-select";e.name="Login Character Selector (Beta)";e.description="Switch between your Jagex characters on the login screen.";e.version="0.2.8";return e;}
 private java.util.List<JButton> buttons(Container c){java.util.List<JButton> result=new ArrayList<>();for(Component child:c.getComponents()){if(child instanceof JButton)result.add((JButton)child);if(child instanceof Container)result.addAll(buttons((Container)child));}return result;}
 @Test public void uninstalledCardOnlyOffersGreenInstall() throws Exception {SwingUtilities.invokeAndWait(()->{ClientPluginCard c=new ClientPluginCard(entry(),null,true,false,()->{},()->{});java.util.List<JButton> b=buttons(c);assertEquals(1,b.size());JButton action=b.get(0);assertEquals("Install",action.getText());assertTrue(action.getBackground().getGreen()>action.getBackground().getRed());assertTrue(action.isEnabled());});}
 @Test public void installedCardOnlyOffersRedRemoveEvenForOlderVersion() throws Exception {SwingUtilities.invokeAndWait(()->{PluginStore.Installed p=new PluginStore.Installed();p.entry=entry();p.entry.version="0.0.1";ClientPluginCard c=new ClientPluginCard(entry(),p,true,false,()->{},()->{});java.util.List<JButton> b=buttons(c);assertEquals(1,b.size());assertEquals("Remove",b.get(0).getText());assertTrue(b.get(0).getBackground().getRed()>b.get(0).getBackground().getGreen());});}
 @Test public void busyCardCannotInstallOrRemove() throws Exception {SwingUtilities.invokeAndWait(()->{ClientPluginCard c=new ClientPluginCard(entry(),null,true,true,()->{},()->{});assertFalse(buttons(c).get(0).isEnabled());});}
 @Test public void installedGearOpensTheSelectedPluginSettings() throws Exception {SwingUtilities.invokeAndWait(()->{Catalog.Entry e=entry();PluginStore.Installed p=new PluginStore.Installed();p.entry=e;java.util.concurrent.atomic.AtomicInteger opens=new java.util.concurrent.atomic.AtomicInteger();ClientPluginCard card=new ClientPluginCard(e,p,true,false,()->{},()->{},opens::incrementAndGet);JButton gear=buttons(card).get(0);assertEquals("Plugin settings",gear.getAccessibleContext().getAccessibleName());assertTrue(gear.isEnabled());gear.doClick();assertEquals(1,opens.get());});}
 @Test public void installedToggleWorksWithoutShowingGear() throws Exception {SwingUtilities.invokeAndWait(()->{
  Catalog.Entry e=entry();PluginStore.Installed p=new PluginStore.Installed();p.entry=e;p.enabled=true;
  java.util.concurrent.atomic.AtomicReference<Boolean> state=new java.util.concurrent.atomic.AtomicReference<>();
  ClientPluginCard card=new ClientPluginCard(e,p,true,false,()->{},()->{},null,state::set);
  java.util.List<JToggleButton> toggles=new ArrayList<>();collectToggles(card,toggles);assertEquals(1,toggles.size());assertTrue(toggles.get(0).isSelected());toggles.get(0).doClick();assertEquals(Boolean.FALSE,state.get());assertEquals(1,buttons(card).size());
 });}
 private void collectToggles(Container c,java.util.List<JToggleButton> result){for(Component child:c.getComponents()){if(child instanceof JToggleButton)result.add((JToggleButton)child);if(child instanceof Container)collectToggles((Container)child,result);}}
 @Test public void uninstalledGearCannotOpenSettings() throws Exception {SwingUtilities.invokeAndWait(()->{ClientPluginCard card=new ClientPluginCard(entry(),null,true,false,()->{},()->{},()->fail("Uninstalled settings must not open"));assertEquals(1,buttons(card).size());assertEquals("Install",buttons(card).get(0).getText());});}
}
