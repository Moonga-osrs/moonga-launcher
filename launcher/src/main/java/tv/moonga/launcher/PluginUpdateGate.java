package tv.moonga.launcher;
import java.util.concurrent.*;
/** Shares an in-flight update between startup and Play. Completed checks may be retried. */
final class PluginUpdateGate {
 private final Callable<Void> update;
 private final Executor executor;
 private CompletableFuture<Void> current;
 PluginUpdateGate(Callable<Void> update,Executor executor){this.update=update;this.executor=executor;}
 synchronized CompletableFuture<Void> ensure(){
  if(current!=null&&!current.isDone())return current;
  current=CompletableFuture.runAsync(()->{try{update.call();}catch(Exception e){throw new CompletionException(e);}},executor);
  return current;
 }
}
