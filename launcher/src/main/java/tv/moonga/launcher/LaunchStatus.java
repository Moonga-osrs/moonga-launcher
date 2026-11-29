package tv.moonga.launcher;

import java.util.function.Consumer;

/** Progress shared by startup preparation and Play; subscribers marshal to the EDT. */
final class LaunchStatus {
    private static volatile Consumer<String> listener = message -> {};
    private LaunchStatus() {}
    static void listen(Consumer<String> consumer) { listener = consumer; }
    static void report(String message) { listener.accept(message); }
}
