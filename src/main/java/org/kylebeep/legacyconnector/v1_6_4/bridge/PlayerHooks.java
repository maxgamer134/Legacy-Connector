package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_6_4.net.minecraft.src.PlayerAPI;
import legacyconnector.v1_6_4.net.minecraft.src.PlayerBase;
import legacyconnector.v1_6_4.net.minecraft.src.ServerPlayerAPI;
import legacyconnector.v1_6_4.net.minecraft.src.ServerPlayerBase;
import legacyconnector.v1_7_10.api.player.client.ClientPlayerAPI;
import legacyconnector.v1_7_10.api.player.client.ClientPlayerBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime;
import org.kylebeep.legacyconnector.core.swap.SwapAdapter;
import org.kylebeep.legacyconnector.core.swap.SwapGuard;
import org.kylebeep.legacyconnector.core.swap.SwapSlot;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerSwaps1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the callbacks of the 1.0 to 1.4.7 player hook API ({@code PlayerAPI}/{@code PlayerBase}, {@code ServerPlayerAPI}/{@code ServerPlayerBase}). There the API was
 * a replaced player class (1.6.4 and later: a coremod, {@code CoremodInPlaceSwaps}); here its classes are the layer's and the modern player's swap handlers
 * ({@link PlayerSwapRuntime}) dispatch to the registered bases, in the API's order: the {@code before} callbacks from the last registered to the first, the override
 * registered last, the {@code after} callbacks from the first to the last. An override's {@code super} call reaches the override registered before it, then the game.
 *
 * <p>Player API of 1.7.10 ({@code api.player}) is the same API under other names: its bases run here too. Their differences: the damage is a float, and they are told
 * of a death and of a kill.
 *
 * <p>A callback that throws loses only itself: it is logged once, the others and the game's code still run.
 */
public final class PlayerHooks implements SwapAdapter {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final PlayerHooks INSTANCE = new PlayerHooks();

    /** Which player class the API's bases sit on. */
    public enum Side { CLIENT, SERVER }

    /** A hooked method: its slot, its argument count and its names (1.0 and 1.1 spell the brightness differently). */
    private record Spec(SwapSlot slot, int arity, String... names) {}

    private static final List<Spec> SPECS = List.of(new Spec(SwapSlot.TICK, 0, "onUpdate"), new Spec(SwapSlot.LIVING_UPDATE, 0, "onLivingUpdate"),
            new Spec(SwapSlot.RIDE, 0, "updateRidden"), new Spec(SwapSlot.MOVE, 3, "moveEntity"), new Spec(SwapSlot.HURT, 2, "attackEntityFrom"),
            new Spec(SwapSlot.SNEAKING, 0, "isSneaking"), new Spec(SwapSlot.SPRINTING, 0, "isSprinting"), new Spec(SwapSlot.IN_WALL, 0, "isEntityInsideOpaqueBlock"),
            new Spec(SwapSlot.EYE_HEIGHT, 0, "getEyeHeight"), new Spec(SwapSlot.BRIGHTNESS, 1, "getBrightnessForRender", "getEntityBrightnessForRender"),
            new Spec(SwapSlot.TRAVEL, 2, "moveEntityWithHeading"), new Spec(SwapSlot.JUMP, 0, "jump"), new Spec(SwapSlot.LADDER, 0, "isOnLadder"),
            new Spec(SwapSlot.ACTION_STATE, 0, "updateEntityActionState"), new Spec(SwapSlot.EXHAUSTION, 1, "addExhaustion"),
            new Spec(SwapSlot.MOVEMENT_STAT, 3, "addMovementStat"), new Spec(SwapSlot.WALKING, 0, "canTriggerWalking"), new Spec(SwapSlot.PUSH_OUT, 3, "pushOutOfBlocks"));

    /** Overridable methods of the API that nothing in the modern game reaches (named in the start-up line when an add-on overrides one). */
    private static final Set<String> NO_PLACE = Set.of("heal", "isInWater", "getDistanceSq", "setEntityDead", "getBrightness",
            "getEntityBrightness", "isInsideOfMaterial", "sleepInBedAt", "isPlayerSleeping", "getSleepTimer", "damageEntity",
            "fall", "canHarvestBlock", "handleWaterMovement", "handleLavaMovement", "dropCurrentItem", "getFOVMultiplier", "getHurtSound", "canBreatheUnderwater", "onDeath",
            "respawnPlayer", "sendChatMessage", "swingItem", "moveFlying", "setPositionAndRotation", "setPosition");

    /** Methods with a place outside the player's swap slots, with one argument: the saved data ({@link #save}, {@link #load}) and the mining speed ({@link #speed}). */
    private static final String WRITE = "writeEntityToNBT", READ = "readEntityFromNBT", SPEED = "getCurrentPlayerStrVsBlock";
    /** Of 1.7.10's API only: told from the game's events ({@link PlayerHookData}). */
    static final String DEATH = "onDeath", KILL = "onKillEntity";

    /** The callbacks of one add-on class: per slot the before, override and after methods (null where it has none). */
    static final class Callbacks {
        /** Whether the class is one of Player API 1.7.10 ({@code api.player}). */
        boolean forge;
        final Map<SwapSlot, MethodHandle[]> bySlot = new EnumMap<>(SwapSlot.class);
        /** The same for {@link #WRITE}, {@link #READ} and {@link #SPEED}. */
        final Map<String, MethodHandle[]> byName = new LinkedHashMap<>();
        final Set<String> noPlace = new TreeSet<>();
    }

    private static final int BEFORE = 0, OVERRIDE = 1, AFTER = 2;
    private static final MethodType ANY = MethodType.methodType(Object.class, Object.class, Object[].class);

    private static final class Registry {
        final Map<String, Class<?>> types = new LinkedHashMap<>();
        /** Per slot ordinal: whether any registered class has a callback. */
        volatile boolean[] slots = new boolean[SwapSlot.values().length];
        volatile int size;
    }

    private static final Map<Side, Registry> REGISTRIES = new EnumMap<>(Map.of(Side.CLIENT, new Registry(), Side.SERVER, new Registry()));
    private static final Map<Class<?>, Callbacks> CALLBACKS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The bases of one player (on its legacy view). */
    public static final class Bases {
        private final Side side;
        private final EntityPlayer player;
        private Object api, forgeApi;
        private final Map<String, Object> byId = new LinkedHashMap<>();
        private final Set<String> tried = new HashSet<>();
        private boolean creating;

        private Bases(Side side, EntityPlayer player) {
            this.side = side;
            this.player = player;
        }

        /** The API object for a base of {@code type}; one per player and API. */
        private Object api(Class<?> type) {
            boolean forge = forge(type);
            Object made = forge ? forgeApi : api;
            if (made != null) return made;
            if (side == Side.CLIENT) {
                var sp = (legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP) player;
                made = forge ? new ClientPlayerAPI(sp) : new PlayerAPI(sp);
            } else {
                var mp = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) player;
                made = forge ? new legacyconnector.v1_7_10.api.player.server.ServerPlayerAPI(mp) : new ServerPlayerAPI(mp);
            }
            if (forge) forgeApi = made; else api = made;
            return made;
        }
    }

    /** One dispatch from the modern player: the game's arguments, and whether the game's own code has run in it. */
    private static final class Frame {
        final Entity entity;
        final SwapSlot slot;
        final Object a, b;
        final Frame outer;
        boolean gameRan;
        boolean leaveToGame;
        Object gameResult;
        Throwable gameFailure;

        Frame(Entity entity, SwapSlot slot, Object a, Object b, Frame outer) {
            this.entity = entity;
            this.slot = slot;
            this.a = a;
            this.b = b;
            this.outer = outer;
        }
    }

    private static final ThreadLocal<Frame> FRAME = new ThreadLocal<>();

    private PlayerHooks() {}

    private static final java.util.concurrent.atomic.AtomicBoolean LISTENING = new java.util.concurrent.atomic.AtomicBoolean();

    // registration

    /** {@code PlayerAPI.register(id, class)} and {@code ServerPlayerAPI.register(id, class)}. */
    public static void register(Side side, String id, Class<?> type) {
        if (id == null) throw new NullPointerException("Argument 'id' can not be null");
        if (type == null) throw new NullPointerException("Argument 'baseClass' can not be null");
        // a dedicated server has no client player, and an add-on's signatures may name client classes it cannot load
        if (side == Side.CLIENT && !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        Class<?> base = side == Side.CLIENT ? PlayerBase.class : ServerPlayerBase.class;
        Class<?> forge = side == Side.CLIENT ? ClientPlayerBase.class : legacyconnector.v1_7_10.api.player.server.ServerPlayerBase.class;
        if (!base.isAssignableFrom(type) && !forge.isAssignableFrom(type)) throw new IllegalArgumentException(type.getName() + " is no " + base.getSimpleName());
        Registry r = REGISTRIES.get(side);
        synchronized (r) {
            Class<?> before = r.types.get(id);
            if (before == type) return;
            if (before != null) {
                // the API refused this with an exception, which would stop the second mod; two mods that carry the same helper (ShockAhPI's) used to be one class file
                LOG.warn("Player hook API: the id {} is taken by {}; {} is not registered", id, before.getName(), type.getName());
                return;
            }
            constructor(type, apiType(side, type));
            Callbacks callbacks = callbacks(type);
            r.types.put(id, type);
            boolean[] slots = r.slots.clone();
            for (SwapSlot slot : callbacks.bySlot.keySet()) slots[slot.ordinal()] = true;
            r.slots = slots;
            r.size = r.types.size();
            LOG.info("Player hook API: {} ({}) runs on the {} player for {}{}{}", id, type.getSimpleName(), side == Side.CLIENT ? "client" : "server", callbacks.bySlot.keySet(),
                    callbacks.byName.isEmpty() ? "" : " and " + callbacks.byName.keySet(),
                    callbacks.noPlace.isEmpty() ? "" : "; no place in this Minecraft version for " + callbacks.noPlace);
        }
        PlayerSwapRuntime.registerFirst(INSTANCE);
        ClassSwaps.activate();
        if (LISTENING.compareAndSet(false, true)) PlayerHookData.listen();
    }

    public static boolean unregister(Side side, String id) {
        Registry r = REGISTRIES.get(side);
        synchronized (r) {
            if (r.types.remove(id) == null) return false;
            boolean[] slots = new boolean[r.slots.length];
            for (Class<?> type : r.types.values()) for (SwapSlot slot : callbacks(type).bySlot.keySet()) slots[slot.ordinal()] = true;
            r.slots = slots;
            r.size = r.types.size();
            return true;
        }
    }

    public static Set<String> ids(Side side) {
        Registry r = REGISTRIES.get(side);
        synchronized (r) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(r.types.keySet()));
        }
    }

    private static boolean forge(Class<?> type) {
        return ClientPlayerBase.class.isAssignableFrom(type) || legacyconnector.v1_7_10.api.player.server.ServerPlayerBase.class.isAssignableFrom(type);
    }

    /** The class of the API object a base's constructor takes. */
    private static Class<?> apiType(Side side, Class<?> type) {
        if (forge(type)) return side == Side.CLIENT ? ClientPlayerAPI.class : legacyconnector.v1_7_10.api.player.server.ServerPlayerAPI.class;
        return side == Side.CLIENT ? PlayerAPI.class : ServerPlayerAPI.class;
    }

    private static Constructor<?> constructor(Class<?> type, Class<?> api) {
        for (Class<?>[] shape : new Class<?>[][] {{api, String.class}, {api}}) {
            try {
                Constructor<?> c = Declared.constructor(type, shape);
                c.setAccessible(true);
                return c;
            } catch (NoSuchMethodException e) {
                // the other shape
            }
        }
        throw new IllegalArgumentException("Can not find necessary constructor with one argument of type '" + api.getSimpleName() + "' in " + type.getName());
    }

    static Callbacks callbacks(Class<?> type) {
        return CALLBACKS.computeIfAbsent(type, PlayerHooks::scan);
    }

    private static Callbacks scan(Class<?> type) {
        Callbacks out = new Callbacks();
        Set<String> placed = new HashSet<>();
        out.forge = forge(type);
        List<String> named = out.forge ? List.of(WRITE, READ, SPEED, DEATH, KILL) : List.of(WRITE, READ, SPEED);
        for (Class<?> c = type; c != null && c != PlayerBase.class && c != ServerPlayerBase.class && c != ClientPlayerBase.class
                && c != legacyconnector.v1_7_10.api.player.server.ServerPlayerBase.class && c != Object.class; c = c.getSuperclass()) {
            for (OwnMethods.Sig m : OwnMethods.of(c)) {
                if (m.isStatic() || Modifier.isPrivate(m.access()) || m.isSynthetic()) continue;
                for (Spec spec : SPECS) {
                    if (m.count() != spec.arity) continue;
                    for (String name : spec.names) {
                        int kind = kind(m, name);
                        if (kind < 0) continue;
                        placed.add(m.name());
                        MethodHandle[] at = out.bySlot.computeIfAbsent(spec.slot, k -> new MethodHandle[3]);
                        if (at[kind] == null) at[kind] = handle(c, m); // the most derived class first
                    }
                }
                for (String name : named) {
                    int kind = m.count() == 1 ? kind(m, name) : -1;
                    if (kind < 0) continue;
                    placed.add(m.name());
                    MethodHandle[] at = out.byName.computeIfAbsent(name, k -> new MethodHandle[3]);
                    if (at[kind] == null) at[kind] = handle(c, m);
                }
                String n = m.name();
                boolean hook = n.length() > 6 && (n.startsWith("before") && Character.isUpperCase(n.charAt(6)) || n.startsWith("after") && Character.isUpperCase(n.charAt(5)));
                if (hook || NO_PLACE.contains(n)) out.noPlace.add(n);
            }
        }
        out.noPlace.removeAll(placed);
        return out;
    }

    private static int kind(OwnMethods.Sig m, String name) {
        String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return m.name().equals("before" + cap) ? BEFORE : m.name().equals(name) ? OVERRIDE : m.name().equals("after" + cap) ? AFTER : -1;
    }

    /** The method as {@code (receiver, arguments) -> boxed result}. */
    private static MethodHandle handle(Class<?> owner, OwnMethods.Sig m) {
        MethodHandle handle = OwnMethods.handle(owner, m);
        if (handle == null) throw new IllegalStateException("Cannot reach " + owner.getName() + "." + m.name() + m.desc());
        return handle.asSpreader(Object[].class, m.count()).asType(ANY);
    }

    // the bases of a player

    /** The bases of a player's legacy view, created on first use (the API created them in the player's constructor). */
    private static Bases bases(Side side, EntityPlayer player) {
        Bases bases = player.mcc$hookBases instanceof Bases b ? b : null;
        boolean fresh = bases == null;
        if (fresh) player.mcc$hookBases = bases = new Bases(side, player);
        Map<String, Object> carried = fresh && side == Side.CLIENT ? PlayerHookData.Client.carried((legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP) player) : Map.of();
        Registry r = REGISTRIES.get(side);
        if (bases.creating || bases.tried.size() >= r.size) return bases;
        List<Map.Entry<String, Class<?>>> types;
        synchronized (r) {
            types = List.copyOf(r.types.entrySet());
        }
        bases.creating = true;
        try {
            for (var e : types) {
                if (!bases.tried.add(e.getKey())) continue;
                Object old = carried.get(e.getKey());
                if (old instanceof PlayerBase && old.getClass() == e.getValue()) {
                    ((PlayerBase) old).mcc$setPlayer((legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP) player);
                    bases.byId.put(e.getKey(), old);
                    continue;
                }
                try {
                    Constructor<?> c = constructor(e.getValue(), apiType(side, e.getValue()));
                    Object api = bases.api(e.getValue());
                    bases.byId.put(e.getKey(), c.getParameterCount() == 2 ? c.newInstance(api, e.getKey()) : c.newInstance(api));
                } catch (InvocationTargetException ex) {
                    report(e.getValue(), "constructor", ex.getCause());
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    report(e.getValue(), "constructor", ex);
                }
            }
        } finally {
            bases.creating = false;
        }
        if (fresh) PlayerHookData.created(side, player);
        return bases;
    }

    /** {@code getPlayerBase(id)} on a player: the add-on's object for this player, or null when none is registered under the id. */
    public static Object base(Side side, EntityPlayer player, String id) {
        return player == null || player.mcc$entity == null || REGISTRIES.get(side).size == 0 ? null : bases(side, player).byId.get(id);
    }

    /** The add-ons' objects made for this player so far, by id (none is made). */
    static Map<String, Object> made(EntityPlayer player) {
        return player != null && player.mcc$hookBases instanceof Bases b ? new LinkedHashMap<>(b.byId) : Map.of();
    }

    static boolean any(Side side) {
        return REGISTRIES.get(side).size > 0;
    }

    static void ensure(Side side, EntityPlayer player) {
        bases(side, player);
    }

    /** One of the methods outside the slots, in the API's order; {@code game} answers when no add-on replaces it. */
    static Object named(List<Object> all, String name, Object arg, Game game) {
        Object[] args = {arg};
        for (int i = all.size() - 1; i >= 0; i--) callback(all.get(i), callbacks(all.get(i).getClass()).byName.get(name), name, BEFORE, args, null);
        Object[] answer = null;
        for (int i = all.size() - 1; i >= 0 && answer == null; i--) answer = callback(all.get(i), callbacks(all.get(i).getClass()).byName.get(name), name, OVERRIDE, args, null);
        Object result = answer != null ? answer[0] : game.run();
        for (Object base : all) callback(base, callbacks(base.getClass()).byName.get(name), name, AFTER, args, null);
        return result;
    }

    static void write(List<Object> all, Object tag) {
        named(all, WRITE, tag, () -> null);
    }

    static void read(List<Object> all, Object tag) {
        named(all, READ, tag, () -> null);
    }

    /** The game's mining speed while add-ons are asked for theirs, and the add-ons asked. */
    private record Speed(List<Object> all, float game) {}

    private static final ThreadLocal<Speed> SPEEDS = new ThreadLocal<>();

    static boolean hasSpeed(List<Object> all) {
        for (Object base : all) if (callbacks(base.getClass()).byName.containsKey(SPEED)) return true;
        return false;
    }

    static float speed(List<Object> all, Object block, float game) {
        Speed outer = SPEEDS.get();
        SPEEDS.set(new Speed(all, game));
        try {
            return named(all, SPEED, block, () -> game) instanceof Number n ? n.floatValue() : game;
        } finally {
            if (outer == null) SPEEDS.remove(); else SPEEDS.set(outer);
        }
    }

    /** An add-on's {@code super.getCurrentPlayerStrVsBlock(block)}: the override registered before it, else the game's speed. */
    public static float nextSpeed(Object base, EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        Speed asked = SPEEDS.get();
        if (asked == null) return player.getCurrentPlayerStrVsBlock(block, false);
        for (int i = asked.all.lastIndexOf(base) - 1; i >= 0; i--) {
            Object[] answer = callback(asked.all.get(i), callbacks(asked.all.get(i).getClass()).byName.get(SPEED), SPEED, OVERRIDE, new Object[] {block}, null);
            if (answer != null) return ((Number) answer[0]).floatValue();
        }
        return asked.game;
    }

    private static void report(Class<?> type, String hook, Throwable error) {
        if (REPORTED.add(type.getName() + "#" + hook)) {
            LOG.error("Player hook API: {} of {} failed; the game goes on without it (logged once)", hook, type.getName(), error);
        }
    }

    // the modern player's side

    /** LocalPlayer by name (a server has no such class). */
    private static final ClassValue<Boolean> LOCAL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) if (c.getName().equals("net.minecraft.client.player.LocalPlayer")) return true;
            return false;
        }
    };

    private static Side side(Entity entity) {
        if (!(entity instanceof Player)) return null;
        if (entity instanceof ServerPlayer) return entity instanceof net.neoforged.neoforge.common.util.FakePlayer ? null : Side.SERVER;
        return LOCAL.get(entity.getClass()) ? Side.CLIENT : null;
    }

    @Override
    public Class<?> swappedClass(Entity entity) {
        Side side = side(entity);
        if (side == null || REGISTRIES.get(side).size == 0) return null;
        return side == Side.CLIENT ? PlayerBase.class : ServerPlayerBase.class;
    }

    @Override
    public boolean overrides(Class<?> swapped, SwapSlot slot) {
        return REGISTRIES.get(swapped == PlayerBase.class ? Side.CLIENT : Side.SERVER).slots[slot.ordinal()];
    }

    @Override
    public Object invoke(Entity entity, SwapSlot slot, Object a, Object b, Object c) {
        Side side = side(entity);
        if (side == null || !(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity) instanceof EntityPlayer view)) return PlayerSwapRuntime.NOT_HANDLED;
        List<Object> all = new ArrayList<>(bases(side, view).byId.values());
        Object[] args = legacyArguments(entity, slot, a, b, c);
        Frame frame = new Frame(entity, slot, a, b, FRAME.get());
        FRAME.set(frame);
        try {
            return run(all, slot, args, frame, () -> game(entity, slot, args));
        } finally {
            if (frame.outer == null) FRAME.remove(); else FRAME.set(frame.outer);
        }
    }

    interface Game {
        Object run();
    }

    /** The API's order around the game's code; package-private for the tests. */
    private static Object run(List<Object> all, SwapSlot slot, Object[] args, Frame frame, Game game) {
        for (int i = all.size() - 1; i >= 0; i--) callback(all.get(i), slot, BEFORE, args, frame);
        Object result = null;
        Object owner = null;
        for (int i = all.size() - 1; i >= 0 && owner == null; i--) if (has(all.get(i), slot, OVERRIDE)) owner = all.get(i);
        boolean done = false;
        if (owner != null) {
            Object[] answer = callback(owner, slot, OVERRIDE, args, frame);
            if (answer != null) {
                result = answer[0];
                done = true;
            } else if (frame.gameRan) { // it failed after its super call: the game's code is not run twice
                result = frame.gameResult;
                done = true;
            }
        }
        if (!done) result = game.run();
        for (Object base : all) callback(base, slot, AFTER, args, frame);
        if (frame.leaveToGame) return PlayerSwapRuntime.NOT_HANDLED;
        return result == null ? PlayerSwapRuntime.VOID : result;
    }

    private static boolean has(Object base, SwapSlot slot, int kind) {
        MethodHandle[] at = callbacks(base.getClass()).bySlot.get(slot);
        return at != null && at[kind] != null;
    }

    /** Callbacks that are not called any more. */
    private static final Set<String> DEAD = ConcurrentHashMap.newKeySet();

    private static String key(Class<?> type, int kind, String name) {
        return kind + type.getName() + "#" + name;
    }

    /** Runs one callback; its result in an array, or null when the base has none or it failed. */
    private static Object[] callback(Object base, SwapSlot slot, int kind, Object[] args, Frame frame) {
        Callbacks callbacks = callbacks(base.getClass());
        if (slot == SwapSlot.HURT) args = damage(callbacks.forge, args, frame);
        return callback(base, callbacks.bySlot.get(slot), slot.legacy, kind, args, frame);
    }

    /** The damage as the base's API takes it: a float in 1.7.10 (the game's exact amount while it is unchanged), whole half hearts before. */
    static Object[] damage(boolean forge, Object[] args, Frame frame) {
        if (forge && args[1] instanceof Integer whole) {
            float amount = frame != null && frame.b instanceof Float exact && wholeDamage(exact) == whole.intValue() ? exact : whole.floatValue();
            return new Object[] {args[0], amount};
        }
        return !forge && args[1] instanceof Float exact ? new Object[] {args[0], wholeDamage(exact)} : args;
    }

    private static Object[] callback(Object base, MethodHandle[] at, String name, int kind, Object[] args, Frame frame) {
        if (at == null || at[kind] == null) return null;
        if (!DEAD.isEmpty() && DEAD.contains(key(base.getClass(), kind, name))) return null;
        try {
            return new Object[] {(Object) at[kind].invokeExact(base, args)};
        } catch (Throwable t) {
            // a failure of the game's own code inside the callback's super call is the game's, not the add-on's
            if (frame != null && t == frame.gameFailure || t instanceof VirtualMachineError) throw PlayerHooks.<RuntimeException>sneaky(t);
            // a class of it can never be initialized: the callback of every later tick would throw the same
            if (org.kylebeep.legacyconnector.core.event.DeadClass.of(t) != null) DEAD.add(key(base.getClass(), kind, name));
            report(base.getClass(), (kind == BEFORE ? "before " : kind == AFTER ? "after " : "") + name, t);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /** What the API's own methods do ({@code super.moveEntity(...)} in an add-on): the override registered before this one, else the game's code. */
    public static Object next(Object base, EntityPlayer player, SwapSlot slot, Object... args) {
        if (player.mcc$hookBases instanceof Bases bases) {
            boolean below = false;
            List<Object> all = new ArrayList<>(bases.byId.values());
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i) == base) {
                    below = true;
                } else if (below && has(all.get(i), slot, OVERRIDE)) {
                    Object[] answer = callback(all.get(i), slot, OVERRIDE, args, FRAME.get());
                    if (answer != null) return answer[0];
                    break;
                }
            }
        }
        return game(player.mcc$entity, slot, args);
    }

    /** The game's own code of the slot with the arguments a legacy caller gave. */
    private static Object game(Entity entity, SwapSlot slot, Object[] args) {
        Frame frame = FRAME.get();
        if (frame != null && (frame.entity != entity || frame.slot != slot)) frame = null;
        try (SwapGuard.Scope scope = SwapGuard.forward(entity, slot)) {
            Object result = gameCode(entity, slot, args, frame);
            if (frame != null) {
                frame.gameRan = true;
                frame.gameResult = result;
            }
            return result;
        } catch (RuntimeException | Error e) {
            if (frame != null) frame.gameFailure = e;
            throw e;
        }
    }

    private static Object gameCode(Entity entity, SwapSlot slot, Object[] args, Frame frame) {
        boolean coremod = PlayerSwaps1710.handles(entity, slot);
        if (slot == SwapSlot.PUSH_OUT) {
            if (coremod) PlayerSwaps1710.callView(entity, slot, args[0], args[2], null);
            else if (frame != null) frame.leaveToGame = true; // private there: it runs after the callbacks
            return false;
        }
        if (slot == SwapSlot.WALKING) return !coremod || Boolean.TRUE.equals(PlayerSwaps1710.callView(entity, slot, null, null, null));
        LivingEntity living = (LivingEntity) entity;
        switch (slot) {
            case MOVE -> {
                Vec3 to = new Vec3((Double) args[0], (Double) args[1], (Double) args[2]);
                var type = frame != null && frame.a instanceof net.minecraft.world.entity.MoverType t ? t : net.minecraft.world.entity.MoverType.SELF;
                if (coremod) PlayerSwaps1710.callView(entity, slot, type, to, null); else entity.move(type, to);
                return null;
            }
            case TRAVEL -> {
                double up = frame != null && frame.a instanceof Vec3 v ? v.y : 0.0;
                Vec3 input = new Vec3((Float) args[0], up, (Float) args[1]);
                if (coremod) PlayerSwaps1710.callView(entity, slot, input, null, null); else living.travel(input);
                return null;
            }
            case HURT -> {
                var source = ((legacyconnector.v1_7_10.net.minecraft.util.DamageSource) args[0]).mcc$modern(entity.level());
                float amount = ((Number) args[1]).floatValue();
                if (args[1] instanceof Integer && frame != null && frame.b instanceof Float exact && wholeDamage(exact) == ((Number) args[1]).intValue()) amount = exact; // an unchanged whole number keeps the half hearts
                return coremod ? PlayerSwaps1710.callView(entity, slot, source, amount, null) : (Object) entity.hurt(source, amount);
            }
            default -> {
                // below
            }
        }
        if (coremod || slot == SwapSlot.BRIGHTNESS || slot == SwapSlot.ACTION_STATE) {
            Object result = PlayerSwaps1710.callView(entity, slot, args.length > 0 ? args[0] : null, args.length > 1 ? args[1] : null, args.length > 2 ? args[2] : null);
            return result == PlayerSwapRuntime.VOID ? null : result;
        }
        switch (slot) {
            case TICK -> entity.tick();
            case LIVING_UPDATE -> living.aiStep();
            case RIDE -> entity.rideTick();
            case JUMP -> living.jumpFromGround();
            case EXHAUSTION -> ((Player) entity).causeFoodExhaustion((Float) args[0]);
            case MOVEMENT_STAT -> {
                if (entity instanceof ServerPlayer sp) sp.checkMovementStatistics((Double) args[0], (Double) args[1], (Double) args[2]);
            }
            case SNEAKING -> {
                return entity.isShiftKeyDown();
            }
            case SPRINTING -> {
                return entity.isSprinting();
            }
            case IN_WALL -> {
                return entity.isInWall();
            }
            case EYE_HEIGHT -> {
                return entity.getEyeHeight();
            }
            case LADDER -> {
                return living.onClimbable();
            }
            default -> throw new IllegalStateException("No game code for " + slot);
        }
        return null;
    }

    /** Damage in the whole half hearts of 1.0 to 1.5.2: a fraction counts as one. */
    private static int wholeDamage(float amount) {
        return net.minecraft.util.Mth.ceil(amount);
    }

    private static Object[] legacyArguments(Entity entity, SwapSlot slot, Object a, Object b, Object c) {
        return switch (slot) {
            case MOVE -> new Object[] {((Vec3) b).x, ((Vec3) b).y, ((Vec3) b).z};
            case TRAVEL -> new Object[] {(float) ((Vec3) a).x, (float) ((Vec3) a).z};
            case HURT -> new Object[] {legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap((net.minecraft.world.damagesource.DamageSource) a), wholeDamage((Float) b)};
            case BRIGHTNESS, EXHAUSTION -> new Object[] {a};
            case MOVEMENT_STAT -> new Object[] {a, b, c};
            case PUSH_OUT -> new Object[] {a, entity.getBoundingBox().minY + 0.5, b};
            default -> new Object[0];
        };
    }

    /** For tests: the API's order over plain objects, with {@code game} as the game's code of the slot. */
    static Object runForTest(List<Object> bases, SwapSlot slot, Object[] args, Game game) {
        return run(bases, slot, args, new Frame(null, slot, null, null, null), game);
    }
}
