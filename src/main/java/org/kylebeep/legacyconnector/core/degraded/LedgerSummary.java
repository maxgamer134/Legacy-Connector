package org.kylebeep.legacyconnector.core.degraded;

import java.util.function.Predicate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One log line with the diagnostics ledgers' totals at the end of a self-test run, for the regression suites (tools/dev/verify): per
 * heading the distinct keys and the occurrences, {@code name=keys/occurrences}. The world generation, tile and entity audits count only
 * their bad outcomes (blocks dropped, tile entities lost, entity spawns refused); applied writes depend on the terrain and say nothing.
 * <pre>LEDGER SUMMARY: swallowed=2/40 stub_hit=12/3381 ... gen_dropped=1/17 ... shader=0/0; self-test probes 3</pre>
 */
public final class LedgerSummary {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Ledgers");

    /** (summary name, category, key filter or null). */
    private record Item(String name, Category category, Predicate<String> keys) {}

    private static final Item[] ITEMS = {
        new Item("swallowed", Category.SWALLOWED, null),
        new Item("stub_hit", Category.STUB_HIT, null),
        new Item("miss_reflection", Category.MISS_REFLECTION, null),
        new Item("miss_class", Category.MISS_CLASS, null),
        new Item("miss_name", Category.MISS_NAME, null),
        new Item("event_never_posted", Category.EVENT_NEVER_POSTED, null),
        new Item("packet_dropped", Category.PACKET_DROPPED, null),
        new Item("packet_failed", Category.PACKET_FAILED, null),
        new Item("gen_dropped", Category.GEN_WRITE, k -> k.contains(" dropped: ")),
        new Item("gen_tile_lost", Category.GEN_TILE, k -> k.endsWith(" lost (outside the world or region)")),
        new Item("gen_entity_rejected", Category.GEN_ENTITY, k -> k.endsWith(" refused during generation")),
        new Item("render_empty", Category.RENDER_EMPTY, null),
        new Item("render_texture", Category.RENDER_TEXTURE, null),
        new Item("model_empty", Category.MODEL_EMPTY, null),
        new Item("gap_sure", Category.GAP_SURE, null),
        new Item("gap_suspect", Category.GAP_SUSPECT, null),
        new Item("shader", Category.SHADER, null),
    };

    private LedgerSummary() {}

    /** Logs the line when the self-test server stops (registered by the self tests only). */
    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            try {
                LOG.info(line(org.kylebeep.legacyconnector.core.report.ProbeCommand.selfTestProbes()));
                top(10).forEach(LOG::info);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("LEDGER SUMMARY: could not be built: {}", ex.toString());
            }
        });
    }

    /** Which swallowed exceptions and stubs the totals are made of: a line each, the most frequent first (tools/dev/verify/ci_suite.py reports them). */
    public static java.util.List<String> top(int n) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (Item i : ITEMS) {
            if (i.category() != Category.SWALLOWED && i.category() != Category.STUB_HIT) continue;
            for (String one : Degraded.top(i.category(), n)) lines.add("LEDGER TOP " + i.name() + " " + (one.length() > 400 ? one.substring(0, 400) : one));
        }
        return lines;
    }

    /** The summary line as it is logged. */
    public static String line(int probes) {
        Degraded.flushForReport();
        StringBuilder b = new StringBuilder("LEDGER SUMMARY:");
        for (Item i : ITEMS) {
            long[] t = Degraded.totals(i.category(), i.keys());
            b.append(' ').append(i.name()).append('=').append(t[0]).append('/').append(t[1]);
        }
        return b.append("; self-test probes ").append(probes).toString();
    }
}
