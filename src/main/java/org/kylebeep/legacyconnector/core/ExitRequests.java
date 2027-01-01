package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy mods that wanted to end the game while they loaded. Under Forge the mod had shown an error window of its own first; none can open here, and ending
 * the game then looked like a crash without a report. The mod is not let to end it: what it wanted to say goes to the log and, in the world, to the player.
 */
public final class ExitRequests {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Exit");
    private static final int SHOWN = 400;

    /** What a mod last said in a window or as an error, on the thread that said it. */
    private static final ThreadLocal<String> SAID = new ThreadLocal<>();
    private static final Map<String, String> REQUESTS = new LinkedHashMap<>();

    private ExitRequests() {}

    /** A mod's error text (a window's, or an error through Forge's log): the reason, should the mod end the game next. */
    public static void said(Object text) {
        if (text != null && OwnConfigFiles.started()) SAID.set(String.valueOf(text));
    }

    /** At the start of a loading step: what another mod said is not this one's reason. */
    static void forget() {
        SAID.remove();
    }

    /** A legacy mod called for the end of the game, which is not granted. */
    public static void asked(int code, String caller) {
        if (!OwnConfigFiles.started()) return;
        LegacyModRecord mod = LegacyLifecycle.running();
        if (mod == null) return; // in a running world: a button of the mod's, or its own reasons
        String said = SAID.get();
        String file = OwnConfigFiles.refused(mod, said);
        LOG.error("{} ({}) wanted to end the game while it loads (exit code {}, {}); the game goes on, the mod may not work. {}{}", mod.name(), mod.legacyId, code, caller,
                said == null ? "It gave no reason." : "Its message:\n" + said, file == null ? "" : "\n" + file);
        tell(mod, said, file);
    }

    /** A loading step of {@code mod} failed: its error may quote a settings file, too (a dedicated server has no windows, the mod throws there). */
    static void failed(LegacyModRecord mod, Throwable failure) {
        StringBuilder text = new StringBuilder();
        Throwable t = failure;
        for (int i = 0; t != null && i < 12; i++, t = t.getCause()) if (t.getMessage() != null) text.append(t.getMessage()).append('\n');
        String file = text.isEmpty() ? null : OwnConfigFiles.refused(mod, text.toString());
        if (file == null) return;
        LOG.error("{} ({}): {}", mod.name(), mod.legacyId, file);
        tell(mod, text.toString(), file);
    }

    private static void tell(LegacyModRecord mod, String said, String file) {
        synchronized (REQUESTS) {
            REQUESTS.putIfAbsent(mod.version + "/" + mod.legacyId, line(mod.name(), said, file));
        }
    }

    static String line(String mod, String said, String file) {
        String why = said == null ? "" : said.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip();
        if (why.length() > SHOWN) why = why.substring(0, SHOWN) + "...";
        return mod + " wanted to end the game while it was loading" + (why.isEmpty() ? "." : ": " + why) + (file == null ? " See logs/latest.log." : " | " + file);
    }

    /** One line for each mod, for the player who can change the mods. */
    public static List<String> lines() {
        synchronized (REQUESTS) {
            return new ArrayList<>(REQUESTS.values());
        }
    }
}
