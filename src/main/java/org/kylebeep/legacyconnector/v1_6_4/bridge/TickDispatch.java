package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler;
import legacyconnector.v1_6_4.cpw.mods.fml.common.ITickHandler;
import legacyconnector.v1_6_4.cpw.mods.fml.common.SingleIntervalHandler;
import legacyconnector.v1_6_4.cpw.mods.fml.common.TickType;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;
import org.kylebeep.legacyconnector.core.event.DeadClass;

/**
 * The registered 1.6.4 tick handlers and the rules of calling them (no game types, so it is unit tested): a handler gets the ticks it lists in
 * {@code ticks()} on the side it was registered for, {@code tickStart} before and {@code tickEnd} after; a scheduled handler only on the game ticks its
 * {@code nextTickSpacing()} allows (counted per side in {@link #beginGameTick}).
 */
public final class TickDispatch {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Ticks164");
    private static final int MAX_ERRORS_LOGGED = 5;

    private static final class Entry {
        final ITickHandler handler;
        final Side side;
        final IScheduledTickHandler scheduled;
        final IScheduledTickHandler listed;
        int countdown;
        boolean active = true;
        int errors;
        /** Its class can never be initialized: every call would throw the same. */
        volatile boolean dead;
        long fired;
        String firstError;
        final boolean client125;

        Entry(ITickHandler handler, Side side, boolean client125) {
            this.client125 = client125;
            this.handler = handler;
            this.side = side;
            this.scheduled = handler instanceof IScheduledTickHandler s ? s : null;
            this.listed = scheduled != null ? scheduled : new SingleIntervalHandler(handler);
        }
    }

    /** Replaced as a whole on every change: a tick in progress goes on over the list it started with. */
    private volatile List<Entry> entries = List.of();

    {
        // gameplay gaps: a running server's handlers should tick; a client handler may rightly wait for a world or a screen
        org.kylebeep.legacyconnector.core.degraded.Gaps.addSampler(() -> {
            for (Entry e : entries) {
                if (e.side == Side.SERVER) org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.TICK_HANDLER, owner(e.handler), org.kylebeep.legacyconnector.core.degraded.Gaps.label(owner(e.handler)));
            }
        });
    }

    public void add(ITickHandler handler, Side side) {
        add(handler, side, false);
    }

    /** @param client125 whether it is a 1.2.5 client build's: its world ticks carry (render time, game, world) */
    public synchronized void add(ITickHandler handler, Side side, boolean client125) {
        List<Entry> next = new ArrayList<>(entries);
        next.add(new Entry(handler, side, client125));
        entries = List.copyOf(next);
    }

    /** FML's list of the side's handlers in calling order: scheduled ones as they are, the others in a {@link SingleIntervalHandler}. A copy. */
    public List<IScheduledTickHandler> list(Side side) {
        List<IScheduledTickHandler> out = new ArrayList<>();
        for (Entry e : entries) if (e.side == side) out.add(e.listed);
        return out;
    }

    /** Puts a list in place of {@link #list}: its order is the new calling order, handlers it leaves out are no longer called and new ones are. */
    public synchronized void replace(Side side, List<?> handlers) {
        if (handlers == null || handlers.equals(list(side))) return;
        List<Entry> next = new ArrayList<>();
        for (Entry e : entries) if (e.side != side) next.add(e);
        for (Object h : handlers) {
            Entry known = null;
            for (Entry e : entries) if (e.side == side && e.listed == h) known = e;
            if (known != null) next.add(known);
            else if (h instanceof ITickHandler handler) next.add(new Entry(handler, side, false));
        }
        entries = List.copyOf(next);
    }

    /** Whether some handler of {@code side} wants {@code type} ({@code null} type: any scheduled handler, which needs the game tick to count). */
    public boolean wants(Side side, TickType type) {
        for (Entry e : entries) {
            if (e.side != side) continue;
            if (type == null ? e.scheduled != null : listed(e.handler, type)) return true;
        }
        return false;
    }

    /** A game tick of {@code side} starts: scheduled handlers of that side are due or not for everything that ticks during it. */
    public void beginGameTick(Side side) {
        for (Entry e : entries) {
            if (e.side != side || e.scheduled == null) continue;
            if (--e.countdown <= 0) {
                e.active = true;
                int spacing;
                try {
                    spacing = e.scheduled.nextTickSpacing();
                } catch (RuntimeException | LinkageError ex) {
                    spacing = 1;
                }
                e.countdown = Math.max(1, spacing);
            } else {
                e.active = false;
            }
        }
    }

    /** Calls the handlers of {@code side} that list {@code type}. */
    public void fire(Side side, TickType type, boolean end, Object... data) {
        for (Entry e : entries) {
            if (e.side != side || e.dead || !e.active || !listed(e.handler, type)) continue;
            // server and world ticks stay out of the chunks the same mod is generating on a worker
            if (side == Side.SERVER && type != TickType.PLAYER) LegacyTickTurns.run(owner(e.handler), () -> call(e, type, end, data));
            else call(e, type, end, data);
        }
    }

    /** The class whose mod a handler belongs to (FML's wrapper stands for the handler in it). */
    private static Class<?> owner(ITickHandler handler) {
        while (handler.getClass() == SingleIntervalHandler.class && ((SingleIntervalHandler) handler).mcc$wrapped() != null) handler = ((SingleIntervalHandler) handler).mcc$wrapped();
        return handler.getClass();
    }

    /** The legacy {@code Minecraft}, or null where there is none (a dedicated server). */
    private static Object game() {
        return net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT ? Game.get() : null;
    }

    /** Apart, so that a dedicated server never loads the client's class. */
    private static final class Game {
        static Object get() {
            return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        }
    }

    private static void call(Entry e, TickType type, boolean end, Object[] data) {
        EnumSet<TickType> set = EnumSet.of(type);
        if (e.client125 && type == TickType.WORLD && data.length == 1) data = new Object[] {1.0F, game(), data[0]};
        e.fired++;
        try {
            if (end) e.handler.tickEnd(set, data);
            else e.handler.tickStart(set, data);
        } catch (RuntimeException | LinkageError ex) {
            if (e.firstError == null) e.firstError = ex.toString() + (ex.getStackTrace().length > 0 ? " at " + ex.getStackTrace()[0] : "");
            String broken = DeadClass.layer(owner(e.handler).getName()) ? null : DeadClass.of(ex);
            if (broken != null) {
                e.errors++;
                e.dead = true;
                LOG.error("The 1.6.4 tick handler " + owner(e.handler).getName() + " is not called any more: the class " + broken
                        + " cannot be initialized (first cause: " + DeadClass.reason(ex) + ")", ex);
            } else if (e.errors++ < MAX_ERRORS_LOGGED) {
                LOG.error("The 1.6.4 tick handler " + label(e.handler) + " failed on " + type + " (" + (end ? "end" : "start") + ")", ex);
            }
        }
    }

    private static boolean listed(ITickHandler handler, TickType type) {
        try {
            EnumSet<TickType> ticks = handler.ticks();
            return ticks != null && ticks.contains(type);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    private static String label(ITickHandler handler) {
        try {
            return handler.getLabel() + " (" + handler.getClass().getName() + ")";
        } catch (RuntimeException | LinkageError ex) {
            return handler.getClass().getName();
        }
    }

    /** One line per handler: label, side and how often it was called (the self test report). */
    public List<String> summary() {
        List<String> out = new java.util.ArrayList<>();
        for (Entry e : entries) out.add(label(e.handler) + " [" + e.side + "] fired " + e.fired + "x, " + e.errors + " error(s)" + (e.firstError == null ? "" : ", first: " + e.firstError));
        return out;
    }

    public int size() {
        return entries.size();
    }
}
