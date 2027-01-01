package org.kylebeep.legacyconnector.core.crossversion;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Game objects of one legacy version handed to a mod of another version. Each shim family (1.7.10, which 1.2.5 to 1.6.4 forward to; 1.12.2;
 * Beta 1.7.3) registers its kinds of game object: the legacy class, how to reach the modern object behind it, and how to view a modern object
 * as one. Every conversion goes through the modern object, so a 1.12.2 stack reaches a 1.7.10 mod as the 1.7.10 view of the same modern stack,
 * a Beta world as the 1.12.2 view of the same level, and a modern type (a 1.20.1 mod's parameter) gets the modern object itself.
 * <p>
 * Used by {@link CrossCalls} (calls from one version's mod into another version's classes, linked by the loader's {@code CrossVersionCalls}),
 * by loader-generated bridge methods ({@link #convert}) and by the shared ore dictionary and inter-mod messages ({@link CrossOreDict},
 * {@link CrossImc}).
 */
public final class CrossVersion {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    /** The families' registration classes; each has {@code public static void install()} and is skipped when its shim is not on the class path. */
    private static final String[] INSTALLERS = {
            "org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710",
            "org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122",
            "org.kylebeep.legacyconnector.vb1_7_3.CrossVersionB173",
    };

    /**
     * One kind of game object of one family.
     *
     * @param family     the family id ("1.7.10", "1.12.2", "b1.7.3")
     * @param name       what it is ("itemstack", "item", "block", ...), for messages
     * @param type       the legacy class (subclasses count: a 1.7.10 EntityPlayer is an "entity")
     * @param modernType the modern class the conversions go through
     */
    public record Kind(String family, String name, Class<?> type, Class<?> modernType, Function<Object, Object> toModern, Function<Object, Object> fromModern) {}

    /** What stands for "nothing" of a type in a version whose code never passes null (1.11 made it the empty stack), by the legacy class. */
    private static final Map<Class<?>, java.util.function.Supplier<Object>> EMPTY = new ConcurrentHashMap<>();
    /** Family to its block metadata. */
    private static final Map<String, States> STATES = new ConcurrentHashMap<>();

    /** A family's block metadata. */
    public interface States {
        /** The 0-15 metadata this family's code sees on a modern block state. */
        int meta(Object modernState);

        /** The modern state of one of this family's blocks with metadata. */
        Object modern(Object block, int meta);

        /** Whether a modern block hosts a block of a mod of this family. */
        default boolean owns(net.minecraft.world.level.block.Block modern) {
            return false;
        }

        /** Whether a modern item hosts an item of a mod of this family that keeps its subtypes in one legacy item. */
        default boolean owns(net.minecraft.world.item.Item modern) {
            return false;
        }

        /** Whether an owned item's metadata is a subtype (1.12's and 1.7.10's {@code getHasSubtypes}), not wear. */
        default boolean hasSubtypes(net.minecraft.world.item.Item modern) {
            return false;
        }

        /** The metadata of a stack of an owned item. */
        default int damage(net.minecraft.world.item.ItemStack modern) {
            return 0;
        }

        /** The same stack with another metadata (its item may change: each subtype can be a modern item of its own). */
        default net.minecraft.world.item.ItemStack withDamage(net.minecraft.world.item.ItemStack modern, int damage) {
            return modern;
        }
    }

    /** The value handed over for null where a family's code expects one (an empty stack, the main hand). */
    public static void registerEmpty(Class<?> type, java.util.function.Supplier<Object> value) {
        EMPTY.put(type, value);
    }

    public static void registerStates(String family, States states) {
        STATES.put(family, states);
    }

    /** The family other than {@code family} whose mod a modern block belongs to, or null. */
    private static States ownerOf(String family, net.minecraft.world.level.block.Block modern) {
        installAll();
        for (var e : STATES.entrySet()) if (!e.getKey().equals(family) && e.getValue().owns(modern)) return e.getValue();
        return null;
    }

    private static States ownerOf(String family, net.minecraft.world.item.Item modern) {
        installAll();
        for (var e : STATES.entrySet()) if (!e.getKey().equals(family) && e.getValue().owns(modern)) return e.getValue();
        return null;
    }

    /** The metadata another family's mod block has in this state, for {@code family}'s stand-in of the block; -1 when no other family owns it. */
    public static int foreignMeta(String family, net.minecraft.world.level.block.state.BlockState state) {
        States s = ownerOf(family, state.getBlock());
        return s == null ? -1 : s.meta(state) & 15;
    }

    /** The modern state of another family's mod block with metadata, or null when no other family owns it. */
    public static net.minecraft.world.level.block.state.BlockState foreignState(String family, net.minecraft.world.level.block.Block block, int meta) {
        States s = ownerOf(family, block);
        if (s == null) return null;
        for (Kind k : KINDS) {
            if (!k.name.equals("block") || STATES.get(k.family) != s) continue;
            Object legacy = k.fromModern.apply(block);
            return legacy == null ? null : (net.minecraft.world.level.block.state.BlockState) s.modern(legacy, meta);
        }
        return null;
    }

    private static final Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> BASE_ITEMS = new ConcurrentHashMap<>();

    /** The one modern item that stands for all subtypes of another family's item (its metadata 0), so {@code family}'s code sees one item. */
    public static net.minecraft.world.item.Item foreignBase(String family, net.minecraft.world.item.Item item) {
        States s = ownerOf(family, item);
        if (s == null) return item;
        var known = BASE_ITEMS.get(item);
        if (known != null) return known;
        var base = s.withDamage(new net.minecraft.world.item.ItemStack(item), 0).getItem();
        if (base == net.minecraft.world.item.Items.AIR || !s.owns(base)) return item;
        BASE_ITEMS.put(item, base);
        return base;
    }

    /** The metadata of a stack of another family's item, or -1. */
    public static int foreignDamage(String family, net.minecraft.world.item.ItemStack stack) {
        States s = ownerOf(family, stack.getItem());
        return s == null ? -1 : s.damage(stack);
    }

    /** Whether another family's item keeps subtypes in its metadata: {@code family}'s stand-in of it must say so too, or its code takes all of them for one. */
    public static boolean foreignSubtypes(String family, net.minecraft.world.item.Item item) {
        States s = ownerOf(family, item);
        return s != null && s.hasSubtypes(item);
    }

    /** A stack of another family's item with the metadata {@code family}'s code gave it. */
    public static net.minecraft.world.item.ItemStack withForeignDamage(String family, net.minecraft.world.item.ItemStack stack, int damage) {
        States s = stack.isEmpty() ? null : ownerOf(family, stack.getItem());
        return s == null || s.damage(stack) == damage ? stack : s.withDamage(stack, damage);
    }

    private static final List<Kind> KINDS = new CopyOnWriteArrayList<>();
    private static final Map<Class<?>, java.util.Optional<Kind>> BY_CLASS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, java.util.Optional<Kind>> BY_TARGET = new ConcurrentHashMap<>();
    private static volatile boolean installed;

    private CrossVersion() {}

    /** The switch {@code legacyconnector.crossVersion} (on unless set to false). */
    public static boolean enabled() {
        return !"false".equalsIgnoreCase(org.kylebeep.legacyconnector.core.flags.Flags.CROSS_VERSION.get());
    }

    /** Registers a kind (called by the family installers). */
    public static void register(String family, String name, Class<?> type, Class<?> modernType, Function<Object, Object> toModern, Function<Object, Object> fromModern) {
        KINDS.add(new Kind(family, name, type, modernType, toModern, fromModern));
        BY_CLASS.clear();
        BY_TARGET.clear();
    }

    // ---- names across versions ----

    /** A family's items by the name another version's release of their mod gives them. */
    public interface Names {
        /** The modern stack of the item a mod of this family registered as {@code namespace:path} (compared loosely), or null. */
        net.minecraft.world.item.ItemStack stack(String namespace, String path, int damage);
    }

    private static final Map<String, Names> NAMES = new ConcurrentHashMap<>();

    public static void registerNames(String family, Names names) {
        NAMES.put(family, names);
    }

    /**
     * An item that {@code family}'s data names as another version's release of its mod names it: a 1.12.2 add-on's JSON recipe asking for
     * {@code botania:managlasspane}, which 1.7.10 Botania registered as {@code manaGlassPane}. Answers the modern stack of another family's
     * item of that name (letter case, underscores and dots aside), or an empty stack.
     */
    public static net.minecraft.world.item.ItemStack foreignStack(String family, String namespace, String path, int damage) {
        installAll();
        for (Map.Entry<String, Names> e : NAMES.entrySet()) {
            if (e.getKey().equals(family)) continue;
            net.minecraft.world.item.ItemStack s = e.getValue().stack(namespace, path, damage);
            if (s != null && !s.isEmpty()) return s;
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    // ---- events posted on another version's bus ----

    /**
     * A family's events: their base class, how one is posted on the family's main bus (true: cancelled), and how another family's event is
     * carried as one of this family's events. A carrier posted on this family's bus posts the event it carries on its own family's bus,
     * where that event's listeners are (a 1.12.2 add-on posting 1.7.10 Botania's {@code TinyPotatoRenderEvent}).
     */
    public interface Events {
        Class<?> base();

        boolean post(Object event);

        Object carrier(Object foreign, java.util.function.Predicate<Object> home);
    }

    private static final Map<String, Events> EVENTS = new ConcurrentHashMap<>();

    public static void registerEvents(String family, Events events) {
        EVENTS.put(family, events);
    }

    /** Another family's event as {@code target} (a family's event base class): a carrier; null when it is no such pair. */
    private static Object carried(Object value, Class<?> target) {
        installAll();
        Events dst = null, src = null;
        for (Events e : EVENTS.values()) {
            if (e.base() == target) dst = e;
            else if (e.base().isInstance(value)) src = e;
        }
        if (dst == null || src == null) return null;
        return dst.carrier(value, src::post);
    }

    // ---- hybrid objects (Hybrid) ----

    private static final Map<String, Function<Object, Object>> VIEW_MAKERS = new ConcurrentHashMap<>();
    private static final Map<String, Hybrid.Host> HOSTS = new ConcurrentHashMap<>();
    /** Per hybrid object, its view per family. Registry objects (blocks and items) only: a few per add-on, kept for the game's life; tiles get a carrier each time. */
    private static final Map<Object, Map<String, Object>> VIEWS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /** How a family makes the view of another family's hybrid object of kind {@code kind} ("block", "item"). */
    public static void registerView(String family, String kind, Function<Object, Object> make) {
        VIEW_MAKERS.put(family + "/" + kind, make);
    }

    /** The registrar of a family's hybrid objects (registered by the family whose classes they extend). */
    public static void registerHybridHost(String family, Hybrid.Host host) {
        HOSTS.put(family, host);
    }

    /** {@link Hybrid.Host#registerUnclaimed} of every family; after the block registry event of a family whose add-ons may hold hybrids. */
    public static int registerUnclaimedHybrids() {
        int n = 0;
        for (Hybrid.Host host : HOSTS.values()) n += host.registerUnclaimed();
        return n;
    }

    /** The registrar of {@code hybrid}'s own family (its parent's), or null. */
    public static Hybrid.Host hybridHost(Object hybrid) {
        Kind k = hybrid == null ? null : kindOf(hybrid.getClass());
        return k == null ? null : HOSTS.get(k.family);
    }

    /** The registrar of the family whose classes {@code c} extends (a hybrid tile entity class), or null. */
    public static Hybrid.Host hybridHostOfClass(Class<?> c) {
        Kind k = c == null ? null : kindOf(c);
        return k == null ? null : HOSTS.get(k.family);
    }

    /** {@code tile} (a hybrid tile entity) hosted in {@code outer}, another version's block entity, by the tile's own version; or null. */
    public static Hybrid.Hosted hostTile(Object outer, Object tile) {
        Hybrid.Host host = tile instanceof Hybrid ? hybridHost(tile) : null;
        return host == null ? null : host.hostTile(outer, tile);
    }

    /** The object behind a view, or the value itself. */
    public static Object unview(Object value) {
        return value instanceof Hybrid.View v ? v.mcc$hybrid() : value;
    }

    /**
     * The view of a hybrid object that a parameter of {@code target} (another family's type) takes, made once per object and family, or null
     * when the object is no hybrid registry object or the family has no view of its kind that is a {@code target}.
     */
    static Object viewOf(Object hybrid, Class<?> target) {
        if (!(hybrid instanceof Hybrid)) return null;
        Kind src = kindOf(hybrid.getClass());
        if (src == null) return null;
        boolean tile = src.name.equals("tileentity");
        if (!tile && !src.name.equals("block") && !src.name.equals("item")) return null;
        Kind dst = kindForTarget(target);
        if (dst == null || dst.family.equals(src.family) || !dst.name.equals(src.name)) return null;
        Function<Object, Object> make = VIEW_MAKERS.get(dst.family + "/" + dst.name);
        if (make == null) return null;
        if (tile) {
            // a tile in a world converts through its block entity; one in none yet (made by the add-on's createTileEntity) travels as a carrier,
            // a new one each time (tiles are many and short-lived)
            Object host;
            try {
                host = src.toModern.apply(hybrid);
            } catch (RuntimeException e) {
                host = null;
            }
            if (host != null) {
                // the block entity a tile of the target family answers to, if that family hosts one for it; a block entity hosted by the
                // hybrid's own family has none (Incorporeal's shrine tile, on 1.7.10 Botania's TileMod, passing itself to Botania's
                // packet dispatcher typed with 1.12.2's TileEntity): the carrier then
                Object own;
                try {
                    own = dst.fromModern.apply(host);
                } catch (RuntimeException e) {
                    own = null;
                }
                if (own != null) return null;
            }
            Object carrier = make.apply(hybrid);
            return target.isInstance(carrier) ? carrier : null;
        }
        Object view;
        boolean made = false;
        synchronized (VIEWS) {
            Map<String, Object> per = VIEWS.computeIfAbsent(hybrid, h -> new java.util.HashMap<>(2));
            view = per.get(dst.family);
            if (view == null) {
                view = make.apply(hybrid);
                per.put(dst.family, view);
                made = true;
            }
        }
        if (made && view instanceof Hybrid.View v) v.mcc$ready();
        return target.isInstance(view) ? view : null;
    }

    /** Runs the families' installers once (each registers its kinds, ore dictionary and message queue). */
    public static void installAll() {
        if (installed) return;
        synchronized (CrossVersion.class) {
            if (installed) return;
            installed = true;
            for (String installer : INSTALLERS) {
                try {
                    Class.forName(installer, true, CrossVersion.class.getClassLoader()).getMethod("install").invoke(null);
                } catch (ClassNotFoundException | NoClassDefFoundError e) {
                    LOG.debug("Legacy Connector: cross-version kinds of {} not available", installer);
                } catch (Throwable t) {
                    LOG.warn("Legacy Connector: cross-version kinds of {} could not be registered", installer, t);
                }
            }
        }
    }

    // ---- one enum of two versions (the same legacy class in each: EnumCreatureType, EnumAction, ...) ----

    /** The class name past its version's shim package ({@code net.minecraft.entity.EnumCreatureType}), or null for a class of no family. */
    private static String legacyName(Class<?> c) {
        String n = c.getName();
        if (familyOf(c) == null) return null;
        int at = n.indexOf('.', n.indexOf('.') + 1); // past "legacyconnector.vX_Y_Z."
        return at < 0 ? null : n.substring(at + 1);
    }

    /**
     * True when {@code from} and {@code to} are the same enum-shaped legacy class in two versions (a Java enum, or the layer's classes with
     * {@code values()} and {@code name()} that EnumHelper extends): their constants convert by name. Kinds with stats of their own (tool and
     * armor materials, rarities) are registered kinds instead.
     */
    static boolean sameEnum(Class<?> from, Class<?> to) {
        if (from == to) return false;
        String a = legacyName(from), b = legacyName(to);
        if (a == null || !a.equals(b) || familyOf(from).equals(familyOf(to))) return false;
        return enumShaped(from) && enumShaped(to);
    }

    private static boolean enumShaped(Class<?> c) {
        if (c.isEnum()) return true;
        try {
            var values = Declared.publicMethod(c, "values");
            return java.lang.reflect.Modifier.isStatic(values.getModifiers()) && values.getReturnType().getComponentType() == c && Declared.publicMethod(c, "name") != null;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static String enumName(Object value) {
        if (value instanceof Enum<?> e) return e.name();
        try {
            return String.valueOf(Declared.publicMethod(value.getClass(), "name").invoke(value));
        } catch (ReflectiveOperationException e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(value.getClass(), "the constant could not tell its name, its text is used", e);
            return String.valueOf(value);
        }
    }

    /** {@code target}'s constant of the same name as {@code value} (case and the versions' vanilla renames folded), or null. */
    private static Object enumConstant(Object value, Class<?> target) {
        try {
            Object[] values = (Object[]) Declared.publicMethod(target, "values").invoke(null);
            return CrossMaterials.byName(values, CrossVersion::enumName, enumName(value));
        } catch (ReflectiveOperationException e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(target, "the enum could not list its constants, no constant is taken over", e);
            return null;
        }
    }

    /** The family of a shim class by its package ({@code legacyconnector.v1_6_4.} forwards to 1.7.10), or null for anything else. */
    public static String familyOf(Class<?> c) {
        while (c.isArray()) c = c.getComponentType();
        String n = c.getName();
        if (n.startsWith("legacyconnector.v1_7_10.") || n.startsWith("legacyconnector.v1_6_4.") || n.startsWith("legacyconnector_synth.v1_7_10.")
                || n.startsWith("legacyconnector_synth.v1_6_4.") || n.startsWith("legacyconnector_synth.v1_5_2.") || n.startsWith("legacyconnector_synth.v1_4_7.")) return "1.7.10";
        if (n.startsWith("legacyconnector.v1_12_2.") || n.startsWith("legacyconnector_synth.v1_12_2.")) return "1.12.2";
        if (n.startsWith("legacyconnector.vb1_7_3.") || n.startsWith("legacyconnector_synth.vb1_7_3.")) return "b1.7.3";
        return null;
    }

    /** The kind a value of class {@code c} is (the most specific registered type it extends), or null. */
    public static Kind kindOf(Class<?> c) {
        installAll();
        return BY_CLASS.computeIfAbsent(c, k -> {
            Kind best = null;
            for (Kind kind : KINDS) {
                if (!kind.type.isAssignableFrom(k)) continue;
                if (best == null || best.type.isAssignableFrom(kind.type)) best = kind;
            }
            return java.util.Optional.ofNullable(best);
        }).orElse(null);
    }

    /** The legacy class of {@code family}'s kind {@code name} ("tileentity": that version's TileEntity), or null. */
    public static Class<?> kindType(String family, String name) {
        installAll();
        for (Kind k : KINDS) if (k.family.equals(family) && k.name.equals(name)) return k.type;
        return null;
    }

    /** The kind whose view a parameter of type {@code target} takes: target is the kind's type, a superclass of it, or (EntityPlayer) a subclass. */
    private static Kind kindForTarget(Class<?> target) {
        installAll();
        return BY_TARGET.computeIfAbsent(target, t -> {
            String family = familyOf(t);
            Kind best = null;
            for (Kind kind : KINDS) {
                if (family != null && !family.equals(kind.family)) continue;
                if (kind.type.isAssignableFrom(t)) {
                    // the nearest registered ancestor (EntityPlayer -> Entity)
                    if (best == null || best.type.isAssignableFrom(kind.type)) best = kind;
                } else if (t.isAssignableFrom(kind.type) && t != Object.class && family != null && best == null) {
                    best = kind; // a shim interface or superclass the kind implements
                }
            }
            return java.util.Optional.ofNullable(best);
        }).orElse(null);
    }

    /** True when a value of static type {@code from} can be handed to a parameter of type {@code to}, as it is or converted. */
    public static boolean convertible(Class<?> from, Class<?> to) {
        if (to.isAssignableFrom(from)) return true;
        if (from.isPrimitive() || to.isPrimitive()) return false;
        if (from.isArray() && to.isArray()) return convertible(from.getComponentType(), to.getComponentType());
        if (from.isArray() || to.isArray()) return false;
        Kind src = kindOf(from);
        Kind dst = kindForTarget(to);
        if (src == null && dst == null) return sameEnum(from, to);
        if (src != null && dst == null) return to.isAssignableFrom(src.modernType) || src.modernType.isAssignableFrom(to);
        if (src == null) return dst.modernType.isAssignableFrom(from) || from.isAssignableFrom(dst.modernType) || from == Object.class;
        return src.modernType.isAssignableFrom(dst.modernType) || dst.modernType.isAssignableFrom(src.modernType)
                || src.name.equals(dst.name) || compatibleNames(src.name, dst.name);
    }

    /** Kinds that go through related modern objects (a 1.12.2 block state to a 1.7.10 block). */
    private static boolean compatibleNames(String a, String b) {
        return (a.equals("blockstate") && b.equals("block")) || (a.equals("block") && b.equals("blockstate"));
    }

    /**
     * {@code value} as a {@code target}: unchanged when it already is one, else through the modern object. Arrays are converted element by element.
     *
     * @throws ClassCastException when there is no conversion
     */
    /** {@link #convert}, but a value it cannot convert throws instead of arriving as null (a constructor reached across a reshaped parameter). */
    public static Object convertExact(Object value, Class<?> target) {
        Object out = convert(value, target);
        if (out == null && value != null) {
            throw new ClassCastException("Legacy Connector: " + value.getClass().getName() + " has no " + target.getName() + " in the other version");
        }
        return out;
    }

    public static Object convert(Object value, Class<?> target) {
        if (value == null) return empty(target);
        if (target.isInstance(value)) return value;
        // a fill standing for another family's object (1.12.2 Botania's InvWithLocation over a 1.7.10 inventory) converts back to that object
        var unwrap = UNWRAP.get(value.getClass());
        if (unwrap != null) {
            Object inner = unwrap.apply(value);
            if (inner != null && inner != value) return convert(inner, target);
        }
        // a hybrid object's view converts back to the object itself, and the object travels as its view (Hybrid)
        if (value instanceof Hybrid.View v && target.isInstance(v.mcc$hybrid())) return v.mcc$hybrid();
        if (value instanceof Hybrid) {
            Object view = viewOf(value, target);
            if (view != null) return view;
        }
        Object carrier = carried(value, target);
        if (carrier != null) return carrier;
        if (target.isArray() && value.getClass().isArray()) {
            int n = java.lang.reflect.Array.getLength(value);
            Object out = java.lang.reflect.Array.newInstance(target.getComponentType(), n);
            for (int i = 0; i < n; i++) java.lang.reflect.Array.set(out, i, convert(java.lang.reflect.Array.get(value, i), target.getComponentType()));
            return out;
        }
        Kind src = kindOf(value.getClass());
        if (src == null && kindForTarget(target) == null && sameEnum(value.getClass(), target)) {
            Object constant = enumConstant(value, target);
            if (constant != null) return constant;
            throw new ClassCastException("Legacy Connector: " + target.getName() + " has no constant named " + enumName(value));
        }
        Object modern = src == null ? value : src.toModern.apply(value);
        if (modern == null) return null;
        if (target.isInstance(modern)) return modern;
        Kind dst = kindForTarget(target);
        if (dst == null) throw new ClassCastException("Legacy Connector: no cross-version conversion of " + value.getClass().getName() + " to " + target.getName());
        Object out = dst.fromModern.apply(modern);
        if (out == null && src != null && src.name.equals("tileentity") && dst.name.equals("tileentity") && !src.family.equals(dst.family)) {
            // a tile entity its own family hosts (1.7.10 Botania's TileSpecialFlower, read as the 1.12.2 TileEntity its add-on subtile's
            // code types the field with): the target family has no tile of that block entity, so the tile travels as its carrier, which
            // knows its world and position and converts back to the tile itself
            Function<Object, Object> make = VIEW_MAKERS.get(dst.family + "/tileentity");
            Object view = make == null ? null : make.apply(value);
            if (target.isInstance(view)) return view;
        }
        if (out == null || target.isInstance(out)) return out;
        throw new ClassCastException("Legacy Connector: " + value.getClass().getName() + " converted to " + out.getClass().getName() + ", not the "
                + target.getName() + " the other version's code takes");
    }

    /** The {@code target}'s value for nothing: null, or what its family uses instead. */
    public static Object empty(Class<?> target) {
        installAll();
        var e = EMPTY.get(target);
        return e == null ? null : e.get();
    }

    /** The modern object behind a legacy one (the value itself when it is none). */
    public static Object modern(Object value) {
        Kind k = value == null ? null : kindOf(value.getClass());
        return k == null ? value : k.toModern.apply(value);
    }

    /** The 0-15 metadata that goes with a block state (of any family) where {@code block}'s family takes a block and its metadata. */
    static int metaOf(Object state, Class<?> block) {
        Object modern = modern(state);
        Kind k = kindForTarget(block);
        States s = modern == null || k == null ? null : STATES.get(k.family);
        return s == null ? 0 : s.meta(modern);
    }

    /** The metadata {@code hybrid}'s own family (its parent's) keeps for {@code modernState}, a state of its modern block. */
    public static int hostMeta(Object hybrid, Object modernState) {
        Kind k = hybrid == null ? null : kindOf(hybrid.getClass());
        States s = k == null ? null : STATES.get(k.family);
        return s == null ? 0 : s.meta(modernState);
    }

    /** {@code block} (of some family) with that family's metadata, as a {@code target} block state. */
    static Object stateOf(Object block, int meta, Class<?> target) {
        if (block == null) return null;
        Kind k = kindOf(block.getClass());
        States s = k == null ? null : STATES.get(k.family);
        return convert(s == null ? block : s.modern(block, meta), target);
    }

    private static final Map<Class<?>, Function<Object, Object>> UNWRAP = new ConcurrentHashMap<>();

    /**
     * Objects of {@code type} (a fill class of one family's API that wraps another family's object) convert to the object {@code inner} answers
     * wherever another type is expected ({@link #convert}); null leaves them as they are.
     */
    public static void registerUnwrap(Class<?> type, Function<Object, Object> inner) {
        UNWRAP.put(type, inner);
    }

    // ---- values behind Object, arrays and collections ----

    /**
     * A value whose static type says nothing ({@code Object}, a recipe's input list), as {@code family}'s code expects it: a game object of another
     * family becomes that family's, arrays and collections holding such objects are copied with theirs. Everything else is returned as it is.
     */
    public static Object adapt(Object value, String family) {
        if (value == null || family == null) return value;
        if (value instanceof Object[] a) {
            // an array typed with another family's game type (Incorporeal's ItemStack[] of rune altar inputs, passed as Object...): an array of
            // that type's counterpart in this family, each element converted
            Kind element = a.getClass().getComponentType() == Object.class ? null : kindOf(a.getClass().getComponentType());
            if (element != null && element.type == a.getClass().getComponentType() && !element.family.equals(family)) {
                for (Kind k : KINDS) {
                    if (!k.family.equals(family) || !k.name.equals(element.name)) continue;
                    Object[] out = (Object[]) java.lang.reflect.Array.newInstance(k.type, a.length);
                    for (int i = 0; i < a.length; i++) out[i] = convert(a[i], k.type);
                    return out;
                }
            }
            Object[] out = null;
            for (int i = 0; i < a.length; i++) {
                Object v = adapt(a[i], family);
                if (v == a[i]) continue;
                // only an array that can hold the other family's objects (Object[]) is copied; a typed one is converted where its type is known
                if (a.getClass().getComponentType() != Object.class) return value;
                if (out == null) out = a.clone();
                out[i] = v;
            }
            return out == null ? value : out;
        }
        if (value instanceof java.util.Collection<?> c) {
            if (c.isEmpty() || !(value instanceof List<?> || value instanceof java.util.Set<?>)) return value;
            boolean foreign = false;
            for (Object o : c) {
                if (o == null) continue;
                foreign = adapt(o, family) != o;
                break;
            }
            if (!foreign) return value;
            java.util.Collection<Object> out = value instanceof List<?> ? new java.util.ArrayList<>(c.size()) : new java.util.LinkedHashSet<>();
            for (Object o : c) out.add(adapt(o, family));
            return out;
        }
        if (value instanceof String || value instanceof Number) return value;
        Kind src = kindOf(value.getClass());
        if (src == null || src.family.equals(family)) return value;
        Kind dst = null;
        for (Kind k : KINDS) {
            if (!k.family.equals(family) || !(k.name.equals(src.name) || compatibleNames(src.name, k.name))) continue;
            if (dst == null || k.name.equals(src.name)) dst = k;
        }
        if (dst == null) return value;
        Object modern = src.toModern.apply(value);
        Object out = modern == null ? null : dst.fromModern.apply(modern);
        return out == null ? value : out;
    }

    // ---- what an object is for another version's code ----

    /**
     * Whether a class is one a view of another version's object can have: the shim's own item, block, tile entity and entity classes, and the
     * layer's wrappers of them ({@code Vanilla1122.VanillaItem}: 1.7.10 Botania's lexicon read by a 1.12.2 add-on, then cast to Botania's
     * {@code ILexicon}). A mod's own item, block or tile entity subclass is the object itself. A mod's entity is one too, but an entity is its
     * modern entity, which every version sees through a view of its own: 1.7.10 Botania's mana burst is, for a 1.12.2 add-on's lens, the 1.12.2
     * {@code EntityThrowable} 1.12.2 Botania's burst was. Decided once per class: the check runs in front of every failed {@code instanceof}.
     */
    private static final ClassValue<Boolean> VIEW = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            if (!c.getName().startsWith("legacyconnector.") && !c.getName().startsWith("org.kylebeep.legacyconnector.")) {
                if (Hybrid.class.isAssignableFrom(c)) return false;
                Kind k = kindOf(c);
                return k != null && (k.name.equals("entity") || k.name.equals("throwable"));
            }
            Kind k = kindOf(c);
            return k != null && switch (k.name) {
                case "item", "block", "tileentity", "entity", "throwable" -> true;
                default -> false;
            };
        }
    };

    private static final Object NONE = new Object();
    /** Views of items and blocks (which live as long as the game) to what they are for a class, {@link #NONE} for nothing. */
    private static final Map<Object, Map<Class<?>, Object>> OWN = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * {@code value instanceof type}, where {@code value} may be its own version's view of another version's item, block, tile entity or entity:
     * a 1.7.10 mod asking whether the item in a stack implements its interface is asking about the 1.12.2 add-on's item, not about the 1.7.10
     * view of it. The loader puts this in place of the checks whose answer can differ ({@code CrossVersionCalls}).
     */
    public static boolean is(Object value, Class<?> type) {
        if (value instanceof Hybrid.View v && type.isInstance(v.mcc$hybrid())) return true;
        if (value instanceof Hybrid && !type.isInstance(value) && viewOf(value, type) != null) return true;
        return type.isInstance(value) || value != null && own(value, type) != null;
    }

    /** {@code (type) value} under the same rule; the caller casts the result, so a value that is none fails there as it always did. */
    public static Object cast(Object value, Class<?> type) {
        if (value == null || type.isInstance(value)) return value;
        if (value instanceof Hybrid.View v && type.isInstance(v.mcc$hybrid())) return v.mcc$hybrid();
        if (value instanceof Hybrid) {
            Object view = viewOf(value, type);
            if (view != null) return view;
        }
        Object own = own(value, type);
        return own == null ? value : own;
    }

    private static Object own(Object value, Class<?> type) {
        if (!VIEW.get(value.getClass())) return null;
        Kind src = kindOf(value.getClass());
        if (!src.name.equals("item") && !src.name.equals("block")) return own(src, value, type, null);
        Map<Class<?>, Object> known = OWN.computeIfAbsent(value, v -> new ConcurrentHashMap<>());
        Object own = known.get(type);
        if (own == null) {
            own = own(src, value, type, known);
            if (own != null) known.put(type, own);
        }
        return own == NONE ? null : own;
    }

    private static Object own(Kind src, Object value, Class<?> type, Map<Class<?>, Object> known) {
        Object modern;
        try {
            modern = src.toModern.apply(value);
        } catch (RuntimeException e) {
            return null;
        }
        if (modern == null) return null;
        for (Kind k : KINDS) {
            if (k.family.equals(src.family) || !k.name.equals(src.name)) continue;
            Object other = k.fromModern.apply(modern);
            if (type.isInstance(other)) return other;
        }
        // an item or block asked about before its registration reads as air: that answer is not kept
        boolean unset = modern == net.minecraft.world.item.Items.AIR || modern == net.minecraft.world.level.block.Blocks.AIR;
        return known == null || unset ? null : NONE;
    }

    private static final MethodHandle CONVERT;
    static {
        try {
            CONVERT = MethodHandles.lookup().findStatic(CrossVersion.class, "convert", MethodType.methodType(Object.class, Object.class, Class.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** A filter {@code (Object) -> Object} converting to {@code to}. */
    static MethodHandle alwaysConverter(Class<?> to) {
        return MethodHandles.insertArguments(CONVERT, 1, to);
    }

    /** A filter {@code (from) -> to} converting one value, or null when {@code from} is already a {@code to}. */
    public static MethodHandle converter(Class<?> from, Class<?> to) {
        if (to.isAssignableFrom(from)) return null;
        if (from.isPrimitive() || to.isPrimitive()) return null; // asType boxes and unboxes
        return MethodHandles.insertArguments(CONVERT, 1, to).asType(MethodType.methodType(to, from));
    }
}
