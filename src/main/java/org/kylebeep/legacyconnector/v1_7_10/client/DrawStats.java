package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Counts the batches uploaded per frame and what made the legacy GL emulation draw them (a diagnostic, on with {@code legacyconnector.memoryLog}
 * and in the screenshot test: one log line every 10 s with the averages per frame; off, the hooks are one test of a constant). Render thread only.
 *
 * <p>Per reason: the calls, the batches drawn by them, the calls that found nothing to draw, the drawing calls that asked for the value GL already
 * had ({@code same value}), and those that drew the same render type the flush before had drawn with nothing drawn in between ({@code same type}):
 * the batches that could have been one, if the state between them had allowed it.
 */
public final class DrawStats {
    public static final boolean ON = Flags.MEMORY_LOG.on() || Flags.SHOT_SCENARIO.get() != null;
    private static final long INTERVAL_NS = 10_000_000_000L;
    private static final DrawStats LIVE = new DrawStats();

    static final class Row {
        long calls, batches, empty, sameValue, sameType;
    }

    private final Map<String, Row> rows = new LinkedHashMap<>();
    private final Map<String, long[]> queries = new LinkedHashMap<>();
    private long frames, uploads, legacyOther, started;
    private boolean running, viewing;
    private long uniformsSent, uniformsSkipped;
    private final Map<String, String> views = new LinkedHashMap<>();
    private Row current;
    private long drawnByCurrent;
    private boolean sameValue;
    private Object currentType, lastType;

    // ------------------------------------------------------------------ hooks (call only when ON)

    /** Every rendered frame. */
    public static void install() {
        if (!ON) return;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> {
            String line = LIVE.frame(System.nanoTime(), INTERVAL_NS);
            if (line != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info(line);
        });
    }

    /** A batch goes to the GPU. */
    public static void uploaded() {
        LIVE.upload(RenderContext.active());
    }

    /** The next state change sets the value GL has already. */
    static void asks(boolean valueInForce) {
        LIVE.sameValue(valueInForce);
    }

    /** glDepthMask is about to be announced. */
    public static void depthMask(boolean flag) {
        asks(GlStateManager.DEPTH.mask == flag);
    }

    /** glColorMask is about to be announced. */
    public static void colorMask(boolean r, boolean g, boolean b, boolean a) {
        var m = GlStateManager.COLOR_MASK;
        asks(m.red == r && m.green == g && m.blue == b && m.alpha == a);
    }

    /** glEnable / glDisable is about to be announced (the capabilities whose change draws the batch and whose value the game caches). */
    public static void capability(int cap, boolean on) {
        switch (cap) {
            case 32823 -> asks(GlStateManager.POLY_OFFSET.fill.enabled == on); // GL_POLYGON_OFFSET_FILL
            case 3058 -> asks(GlStateManager.COLOR_LOGIC.enable.enabled == on); // GL_COLOR_LOGIC_OP
            case 3089 -> asks(GlStateManager.SCISSOR.mode.enabled == on); // GL_SCISSOR_TEST
            default -> asks(false);
        }
    }

    /** A flush begins; hand the result to {@link #end}. */
    static Object begin(String reason, Object sharedType) {
        return LIVE.beginFlush(reason, sharedType);
    }

    static void end(Object outer) {
        LIVE.endFlush((Open) outer);
    }

    /** Queries of the real GL context (each may wait for the driver's thread). */
    public static void queried(String what, int n) {
        LIVE.query(what, n);
    }

    /** A uniform of the program a batch draws with was sent to GL, or left out because GL holds the value. */
    public static void uniform(boolean sent) {
        LIVE.countUniform(sent);
    }

    /** Counts from now until {@link #endView} (client scenarios: one still view); the lines every 10 s pause meanwhile. */
    public static String startView() {
        if (!ON) return "VIEW not counted: legacyconnector.memoryLog is off";
        LIVE.beginView();
        return "VIEW started";
    }

    /** The averages per frame since {@link #startView}, also logged; asked again, the same answer. */
    public static String endView(String name) {
        boolean first = LIVE.viewing;
        String line = LIVE.finishView(name);
        if (first) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info(line);
        return line;
    }

    // ------------------------------------------------------------------ the counting

    void beginView() {
        clear();
        viewing = true;
    }

    String finishView(String name) {
        if (viewing) {
            viewing = false;
            views.put(name, "VIEW " + name + ": " + report());
            clear();
            running = false;
        }
        return views.getOrDefault(name, "VIEW " + name + ": none");
    }

    void countUniform(boolean sent) {
        if (sent) uniformsSent++;
        else uniformsSkipped++;
    }

    private void clear() {
        rows.clear();
        queries.clear();
        frames = uploads = legacyOther = uniformsSent = uniformsSkipped = 0;
    }

    /** The flush around the one that began: restored when that ends (a flush can run inside another one's draw). */
    record Open(Row row, long drawn, Object type) {}

    Open beginFlush(String reason, Object sharedType) {
        Open outer = new Open(current, drawnByCurrent, currentType);
        current = rows.computeIfAbsent(reason, k -> new Row());
        drawnByCurrent = 0;
        current.calls++;
        currentType = sharedType;
        return outer;
    }

    void endFlush(Open outer) {
        if (drawnByCurrent == 0) {
            current.empty++;
        } else {
            if (sameValue) current.sameValue++;
            if (currentType != null && currentType == lastType) current.sameType++;
            lastType = currentType;
        }
        sameValue = false;
        current = outer.row();
        drawnByCurrent = outer.drawn();
        currentType = outer.type();
    }

    void sameValue(boolean same) {
        sameValue = same;
    }

    void upload(boolean inLegacyFrame) {
        uploads++;
        if (current != null) {
            current.batches++;
            drawnByCurrent++;
        } else {
            lastType = null; // something else was drawn: the flushes around it could not have been one
            if (inLegacyFrame) legacyOther++;
        }
    }

    void query(String what, int n) {
        queries.computeIfAbsent(what, k -> new long[1])[0] += n;
    }

    Row row(String reason) {
        return rows.get(reason);
    }

    /** A frame ended at {@code now}: the report once {@code interval} has passed since the last one, else null. */
    String frame(long now, long interval) {
        frames++;
        lastType = null;
        if (viewing) return null;
        if (!running) {
            running = true;
            started = now;
        }
        if (now - started < interval) return null;
        String line = report();
        clear();
        started = now;
        return line;
    }

    /** The averages per frame, the reasons that drew the most first. */
    String report() {
        double n = Math.max(1, frames);
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "Batches per frame over %d frames: %.1f uploaded, %.1f in legacy renderers for another type or their end",
                frames, uploads / n, legacyOther / n));
        out.append(String.format(Locale.ROOT, "; uniforms: %.1f sent, %.1f left out", uniformsSent / n, uniformsSkipped / n));
        List<Map.Entry<String, Row>> sorted = new ArrayList<>(rows.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue().batches, a.getValue().batches));
        for (var e : sorted) {
            Row r = e.getValue();
            out.append(String.format(Locale.ROOT, "; %s: %.1f batches in %.1f calls (%.1f empty, %.1f same value, %.1f same type)", e.getKey(), r.batches / n, r.calls / n,
                    r.empty / n, r.sameValue / n, r.sameType / n));
        }
        for (var e : queries.entrySet()) out.append(String.format(Locale.ROOT, "; GL queries, %s: %.1f", e.getKey(), e.getValue()[0] / n));
        return out.toString();
    }
}
