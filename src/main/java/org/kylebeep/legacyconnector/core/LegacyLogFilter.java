package org.kylebeep.legacyconnector.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;

/**
 * Drops vanilla warnings that legacy blocks cause by design. A legacy block whose class hosts tile entities for some metadata
 * only (Immersive Engineering's ores share a class with its machines) is one modern entity block; world generation queues a
 * placeholder block entity for every placement and the chunk warns, once per block, when the metadata has none. That is
 * hundreds of lines per generated chunk; for any other block the warning still shows.
 *
 * <p>Also NeoForge's line for a client class a dedicated server refused, from the second time on once the log has said whose handler asks for it: such a
 * handler asks on every tick (about 40 lines a second while a player rides, #724).
 */
public final class LegacyLogFilter extends AbstractFilter {
    private static final String FAILED = "Tried to load a block entity for block Block{";

    private static final java.util.Set<String> REFUSED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The log has explained that a mod asks for this client class ({@code net.minecraft.client.X}) on a dedicated server. */
    public static void explained(String clientClass) {
        REFUSED.add("Attempted to load class " + clientClass.replace('.', '/') + " for invalid dist DEDICATED_SERVER");
    }

    /** Whether this line of NeoForge's side check only repeats what {@link #explained} was told. */
    static boolean repeats(String logger, String text) {
        return !REFUSED.isEmpty() && logger != null && logger.endsWith(".RuntimeDistCleaner") && REFUSED.contains(text);
    }

    private LegacyLogFilter() {
        super(Filter.Result.NEUTRAL, Filter.Result.NEUTRAL);
    }

    public static void install() {
        try {
            if (!(LogManager.getContext(false) instanceof LoggerContext ctx)) return;
            ctx.getConfiguration().getRootLogger().addFilter(new LegacyLogFilter());
            ctx.updateLoggers();
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").debug("Log filter not installed", e);
        }
    }

    @Override
    public Filter.Result filter(LogEvent event) {
        if (!REFUSED.isEmpty() && repeats(event.getLoggerName(), event.getMessage().getFormattedMessage())) return Filter.Result.DENY;
        if (!"net.minecraft.world.level.chunk.LevelChunk".equals(event.getLoggerName())) return Filter.Result.NEUTRAL;
        String text = event.getMessage().getFormattedMessage();
        if (!text.startsWith(FAILED)) return Filter.Result.NEUTRAL;
        int end = text.indexOf('}', FAILED.length());
        if (end < 0) return Filter.Result.NEUTRAL;
        Identifier id = Identifier.tryParse(text.substring(FAILED.length(), end));
        if (id == null) return Filter.Result.NEUTRAL;
        var block = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, id);
        return block instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost
                || block instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityHost ? Filter.Result.DENY : Filter.Result.NEUTRAL;
    }
}
