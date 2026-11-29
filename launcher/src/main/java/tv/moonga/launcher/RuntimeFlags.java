package tv.moonga.launcher;

import java.util.List;

/** Enable development checks for Moonga and the external-plugin loader guard only. */
final class RuntimeFlags {
    private RuntimeFlags() {}
    static List<String> arguments() {
        return List.of("-ea:tv.moonga...", "-ea:net.runelite.client.externalplugins.ExternalPluginManager");
    }
}
