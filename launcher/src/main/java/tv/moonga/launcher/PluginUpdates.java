package tv.moonga.launcher;
import java.util.concurrent.*;
final class PluginUpdates {
 private static final PluginUpdateGate GATE=new PluginUpdateGate(()->{
  PluginStore store=new PluginStore(AppConfig.INSTANCE.dataDir);
  LaunchStatus.report("Updating plugins...");
  Catalog.Source catalog=Catalog.load();
  store.installDefaults(catalog,AppConfig.INSTANCE.installDir.resolve("hub"));
  store.updateInstalledStrict(catalog);
  store.read();
  LaunchStatus.report("Checking RuneLite...");
  RuneLiteUpdates.select(AppConfig.INSTANCE.installDir);
  return null;
 },ForkJoinPool.commonPool());
 private PluginUpdates(){}
 static CompletableFuture<Void> start(){return GATE.ensure();}
 static void awaitReady() throws Exception {
  try{start().get();}catch(ExecutionException e){Throwable cause=e.getCause();while(cause instanceof CompletionException&&cause.getCause()!=null)cause=cause.getCause();throw new java.io.IOException("Startup preparation failed: "+cause.getMessage(),cause);}
 }
}
