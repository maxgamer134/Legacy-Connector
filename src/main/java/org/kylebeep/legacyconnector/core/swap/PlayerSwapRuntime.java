package org.kylebeep.legacyconnector.core.swap;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forwards the modern player's methods to the overrides of a swapped legacy player class. A coremod that made the game construct a subclass of the
 * player class (Galacticraft's {@code GCEntityPlayerMP}) put its behaviour into those overrides; the legacy view of the modern player is an instance of that
 * subclass ({@code PlayerSwaps1122}), and the mixins on the modern player ask {@link #wants} at the matching method (a slot of {@link SwapSlot}) and
 * run the override with {@link #call}. The override calls {@code super}, which is the shim, which calls the game's method again under {@link SwapGuard}
 * and runs the game's own code. A player whose legacy class does not override the slot is not touched.
 */
public final class PlayerSwapRuntime {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    /** Result of {@link SwapAdapter#invoke} for a method that returns nothing. */
    public static final Object VOID = new Object();
    /** Result of {@link #call} when no override ran: the game's own code goes on. */
    public static final Object NOT_HANDLED = new Object();

    private static final List<SwapAdapter> ADAPTERS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger FAILURES = new AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicIntegerArray DISPATCHED = new java.util.concurrent.atomic.AtomicIntegerArray(SwapSlot.values().length);

    private static final ThreadLocal<Object[]> PENDING = new ThreadLocal<>();

    private PlayerSwapRuntime() {}

    /**
     * The modern arguments of the call point while an override of {@code slot} runs for {@code self}, for a shim method whose {@code super} call has no
     * arguments of its own ({@code setInPortal()} replays {@code setAsInsidePortal(portal, pos)}); null outside such a dispatch.
     */
    public static Object[] pending(Object self, SwapSlot slot) {
        Object[] p = PENDING.get();
        return p != null && p[0] == self && p[1] == slot ? p : null;
    }

    /** The direction of a legacy bed orientation in degrees (1.12/1.7.10: west 0, south 90, east 180, north 270), the nearest one for other angles. */
    public static net.minecraft.core.Direction bedDirection(float degrees) {
        return switch ((int) (Math.floorMod(Math.round(degrees / 90.0F), 4))) {
            case 1 -> net.minecraft.core.Direction.SOUTH;
            case 2 -> net.minecraft.core.Direction.EAST;
            case 3 -> net.minecraft.core.Direction.NORTH;
            default -> net.minecraft.core.Direction.WEST;
        };
    }

    public static void register(SwapAdapter adapter) {
        if (!ADAPTERS.contains(adapter)) ADAPTERS.add(adapter);
    }

    /** Registers an adapter that is asked before the others; it passes on what they handle itself ({@code PlayerHooks}: the game's code of a slot may be a coremod's). */
    public static void registerFirst(SwapAdapter adapter) {
        if (!ADAPTERS.contains(adapter)) ADAPTERS.add(0, adapter);
    }

    /** How many times an override of the slot was run from the modern player (server tests and the report read it). */
    public static int dispatched(SwapSlot slot) {
        return DISPATCHED.get(slot.ordinal());
    }

    private static SwapAdapter adapterFor(Entity player, SwapSlot slot) {
        for (SwapAdapter a : ADAPTERS) {
            Class<?> swapped = a.swappedClass(player);
            if (swapped != null && a.overrides(swapped, slot)) return a;
        }
        return null;
    }

    /** Whether the entity's legacy class overrides the slot, also while the override runs. Only called when {@link ClassSwaps#ACTIVE}. */
    public static boolean overridden(Entity entity, SwapSlot slot) {
        return !ADAPTERS.isEmpty() && (ClassSwaps.NON_PLAYER || entity instanceof net.minecraft.world.entity.player.Player) && adapterFor(entity, slot) != null;
    }

    /** Whether the player's legacy class overrides the slot and the call is not the nested one of the override itself. Only called when {@link ClassSwaps#ACTIVE}. */
    public static boolean wants(Object self, SwapSlot slot) {
        if (!(self instanceof Entity player) || ADAPTERS.isEmpty()) return false;
        if (!ClassSwaps.NON_PLAYER && !(player instanceof net.minecraft.world.entity.player.Player)) return false;
        return adapterFor(player, slot) != null && !SwapGuard.inside(player, slot);
    }

    /**
     * Whether {@code Player.tick} is where the player's legacy {@code onUpdate} runs. Not for a server player: its {@code onUpdate} is {@code ServerPlayer.tick}
     * (EntityPlayerMP.onUpdate, the light turn). {@code ServerPlayer.doTick}, 1.7.10's and 1.12.2's {@code onUpdateEntity}, calls {@code Player.tick} for the
     * whole living update; the override in its place would lead to the light turn a second time, and effects, hunger and air would stand still.
     */
    public static boolean wantsPlayerTick(Object self) {
        return !(self instanceof net.minecraft.server.level.ServerPlayer) && wants(self, SwapSlot.TICK);
    }

    /** Runs the override; the result (boxed) or {@link #VOID} when it ran, {@link #NOT_HANDLED} when it could not (the game's own code goes on). */
    public static Object call(Object self, SwapSlot slot, Object a, Object b, Object c) {
        Entity player = (Entity) self;
        SwapAdapter adapter = adapterFor(player, slot);
        if (adapter == null) return NOT_HANDLED;
        Object[] before = PENDING.get();
        try (SwapGuard.Scope scope = SwapGuard.forward(player, slot)) {
            PENDING.set(new Object[] {player, slot, a, b, c});
            Object result = adapter.invoke(player, slot, a, b, c);
            DISPATCHED.incrementAndGet(slot.ordinal());
            return result;
        } catch (RuntimeException | LinkageError e) {
            if (FAILURES.incrementAndGet() <= 3) LOG.warn("A swapped player class's {} override failed (the game's own {} runs instead): {}", slot.legacy, slot.modern, e.toString(), e);
            return NOT_HANDLED;
        } finally {
            if (before == null) PENDING.remove(); else PENDING.set(before);
        }
    }
}
