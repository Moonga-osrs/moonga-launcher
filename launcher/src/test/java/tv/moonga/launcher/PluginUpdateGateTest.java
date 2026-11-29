package tv.moonga.launcher;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;
public class PluginUpdateGateTest {
 @Test public void playWaitsForStartupWithoutStartingADuplicateDownload() throws Exception {
  Queue<Runnable> jobs=new ArrayDeque<>();AtomicInteger calls=new AtomicInteger();
  PluginUpdateGate gate=new PluginUpdateGate(()->{calls.incrementAndGet();return null;},jobs::add);
  CompletableFuture<Void> startup=gate.ensure(),play=gate.ensure();assertSame(startup,play);assertFalse(play.isDone());assertEquals(1,jobs.size());jobs.remove().run();play.get();assertEquals(1,calls.get());
  assertNotSame(startup,gate.ensure());assertEquals(1,jobs.size());
 }
 @Test public void failedUpdatesBlockLaunchAndCanBeRetried() throws Exception {
  Queue<Runnable> jobs=new ArrayDeque<>();AtomicInteger calls=new AtomicInteger();PluginUpdateGate gate=new PluginUpdateGate(()->{if(calls.getAndIncrement()==0)throw new java.io.IOException("Download failed");return null;},jobs::add);
  CompletableFuture<Void> first=gate.ensure();jobs.remove().run();assertThrows(ExecutionException.class,first::get);
  CompletableFuture<Void> retry=gate.ensure();assertNotSame(first,retry);jobs.remove().run();retry.get();assertEquals(2,calls.get());
 }
}
