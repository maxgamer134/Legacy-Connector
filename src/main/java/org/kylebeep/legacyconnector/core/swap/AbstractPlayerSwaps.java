package org.kylebeep.legacyconnector.core.swap;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the class swap needs of every legacy version in common: finding the mod class, building it as the view of the modern player with its own
 * constructor, telling which methods it overrides, and the start-up report. A version supplies its shim's names and its typed calls.
 */
public abstract class AbstractPlayerSwaps implements SwapAdapter {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final Class<?> MISSING = Void.class;
    private final ConcurrentHashMap<String, Class<?>> classes = new ConcurrentHashMap<>();
    /**
     * Methods ({@code name/arity}) a coremod changed or added in place on the shim classes a class extends (the loader's list, {@link ClassSwaps#inPlace}):
     * the coremod mixin on the shim class runs the transformer's code there, so the slot dispatches to the view as it would to a mod subclass.
     */
    private final ClassValue<Set<String>> inPlace = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> type) {
            Set<String> names = new LinkedHashSet<>();
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (c.getName().startsWith(shim())) names.addAll(ClassSwaps.inPlace(mc(), c.getName().substring(shim().length()).replace('.', '/')));
            }
            return names;
        }
    };
    private final ClassValue<Set<String>> declared = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> type) {
            Set<String> names = new LinkedHashSet<>();
            for (Class<?> c = type; c != null && !c.getName().startsWith(shim()) && !c.getName().startsWith("java."); c = c.getSuperclass()) {
                for (Method m : Declared.methods(c)) {
                    if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) && !m.isSynthetic()) names.add(m.getName() + "/" + m.getParameterCount());
                }
            }
            return names;
        }
    };

    /** {@link #inPlace} and {@link #declared} by slot, answered once per class: asked for every entity at each of the hooked methods, every tick. */
    private final ClassValue<boolean[]> inPlaceSlots = bySlot(inPlace);
    private final ClassValue<boolean[]> declaredSlots = bySlot(declared);
    /** Whether a view's class is the layer's own (null), one of the shim (FALSE) or a mod's (TRUE). */
    private final ClassValue<Boolean> ofMod = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type.getName().startsWith(shim())) return Boolean.FALSE;
            return type.getName().startsWith("org.kylebeep.") ? null : Boolean.TRUE;
        }
    };

    private ClassValue<boolean[]> bySlot(ClassValue<Set<String>> names) {
        return new ClassValue<>() {
            @Override
            protected boolean[] computeValue(Class<?> type) {
                Set<String> of = names.get(type);
                SwapSlot[] slots = SwapSlot.values();
                boolean[] out = new boolean[slots.length];
                for (int i = 0; i < out.length; i++) out[i] = methodName(slots[i]) != null && of.contains(methodName(slots[i]) + "/" + arity(slots[i]));
                return out;
            }
        };
    }

    /** The legacy Minecraft version of the swap lists ({@code 1.12.2}). */
    protected abstract String mc();

    /** The shim's package prefix with a trailing dot ({@code legacyconnector.v1_12_2.}). */
    protected abstract String shim();

    /**
     * The Minecraft class (internal name, SRG) the game constructs for this kind of modern entity, or null (a fake player, a kind without a swap). For
     * an entity other than a player: the legacy class the shim would view it as.
     */
    protected abstract String vanillaClass(Entity entity);

    /** The legacy view of the modern entity as it is now: a player's bridge wrap; for any other entity the view already made, or null (no view is created here). */
    protected abstract Object currentView(Entity entity);

    /** Runs the constructor with the shim adopting {@code entity} as the object it views. */
    protected abstract Object construct(Entity entity, Callable<?> constructor) throws ReflectiveOperationException;

    /** The argument for a constructor parameter of the Minecraft class's constructor (null for what the view does not need). */
    protected abstract Object argument(Class<?> type, Entity entity);

    /** The legacy method name of the slot in this version, or null when the version has no such method. */
    protected abstract String methodName(SwapSlot slot);

    /** The legacy method's parameter count. */
    protected abstract int arity(SwapSlot slot);

    private Class<?> modClass(String internal) {
        Class<?> found = classes.computeIfAbsent(internal, name -> {
            String dotted = name.replace('/', '.');
            for (LegacyModRecord rec : LegacyMods.all()) {
                if (rec.mainClass == null) continue;
                try {
                    return Class.forName(dotted, true, rec.mainClass.getClassLoader());
                } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                    // another mod's loader, or a client class on a dedicated server (the dist cleaner throws)
                }
            }
            return MISSING;
        });
        return found == MISSING ? null : found;
    }

    /** Whether a swap is listed for the class the game constructs for this entity. */
    public final boolean hasSwap(Entity entity) {
        String vanilla = vanillaClass(entity);
        return vanilla != null && ClassSwaps.find(mc(), vanilla) != null;
    }

    /**
     * The legacy view of the modern entity as the swapped mod class, built with the mod's own constructor; null when no swap applies to this kind of
     * entity or the class cannot be built (the plain shim view is used and the reason logged).
     */
    public final Object swappedView(Entity modern) {
        if (!(modern instanceof Player) && !ClassSwaps.NON_PLAYER) return null;
        if (!ClassSwaps.ACTIVE) return null;
        String vanilla = vanillaClass(modern);
        ClassSwaps.Swap swap = vanilla == null ? null : ClassSwaps.find(mc(), vanilla);
        if (swap == null) return null;
        Class<?> cls = modClass(swap.mod());
        if (cls == null) return null;
        try {
            Constructor<?> ctor = constructor(cls, swap.ctorDesc());
            Class<?>[] types = ctor.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) args[i] = types[i].isPrimitive() ? primitive(types[i]) : argument(types[i], modern);
            ctor.setAccessible(true);
            return construct(modern, () -> ctor.newInstance(args));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The coremod's class {} could not be made for {}; the plain legacy view is used: {}", cls.getName(), modern.getName().getString(), e.toString());
            return null;
        }
    }

    private static Object primitive(Class<?> t) {
        return t == boolean.class ? (Object) false : t == long.class ? (Object) 0L : t == double.class ? (Object) 0.0 : t == float.class ? (Object) 0.0f : (Object) 0;
    }

    private Constructor<?> constructor(Class<?> cls, String desc) throws NoSuchMethodException {
        List<String> wanted = new ArrayList<>();
        for (int i = 1; desc.charAt(i) != ')';) {
            int start = i;
            while (desc.charAt(i) == '[') i++;
            if (desc.charAt(i) == 'L') i = desc.indexOf(';', i);
            i++;
            String one = desc.substring(start, i);
            wanted.add(one.startsWith("L") ? one.substring(1, one.length() - 1).replace('/', '.') : one);
        }
        for (Constructor<?> c : Declared.constructors(cls)) {
            Class<?>[] types = c.getParameterTypes();
            if (types.length != wanted.size()) continue;
            boolean same = true;
            for (int i = 0; i < types.length && same; i++) same = wanted.get(i).length() <= 2 ? types[i].isPrimitive()
                    : types[i].getName().equals(wanted.get(i)) || types[i].getName().equals(shim() + wanted.get(i)) || types[i].getName().endsWith("." + wanted.get(i)) && types[i].getName().startsWith("legacyconnector");
            if (same) return c;
        }
        throw new NoSuchMethodException(cls.getName() + desc);
    }

    @Override
    public final Class<?> swappedClass(Entity entity) {
        if (!(entity instanceof Player) && !ClassSwaps.NON_PLAYER) return null;
        // asked many times a frame: a version without a swap does not look for (or make) its view of the player because another version has one
        if (!ClassSwaps.listed(mc())) return null;
        Object view = currentView(entity);
        if (view == null) return null;
        Class<?> cls = view.getClass();
        Boolean mod = ofMod.get(cls);
        if (mod == null) return null;
        // the plain shim view: swapped only where a coremod replaced the shim class's methods in place
        if (!mod) return ClassSwaps.anyInPlace() && !inPlace.get(cls).isEmpty() ? cls : null;
        return cls;
    }

    @Override
    public final boolean overrides(Class<?> swapped, SwapSlot slot) {
        int s = slot.ordinal();
        if (Boolean.FALSE.equals(ofMod.get(swapped))) return inPlaceSlots.get(swapped)[s];
        return declaredSlots.get(swapped)[s] || ClassSwaps.anyInPlace() && inPlaceSlots.get(swapped)[s];
    }

    /** One start-up line per swap: which overrides are forwarded and which have no place yet. */
    public final void report() {
        reportInPlace();
        Set<String> seen = new LinkedHashSet<>();
        for (ClassSwaps.Swap swap : ClassSwaps.all()) {
            if (!ClassSwaps.host(swap.mc()).equals(mc()) || !swap.kind().equals("new") || !seen.add(swap.vanilla() + ">" + swap.mod())) continue;
            if (swap.vanilla().contains("/client/") && !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) continue; // a client class is not loaded on a server
            Class<?> cls = modClass(swap.mod());
            if (cls == null) {
                LOG.info("Legacy coremod class swap: {} is not loaded in this pack ({} stays the game's own class)", swap.mod(), swap.vanilla());
                continue;
            }
            Set<String> slotNames = new LinkedHashSet<>();
            for (SwapSlot slot : SwapSlot.values()) if (methodName(slot) != null) slotNames.add(methodName(slot) + "/" + arity(slot));
            List<String> forwarded = new ArrayList<>();
            List<String> noPlace = new ArrayList<>();
            for (String d : declared.get(cls)) {
                String name = d.substring(0, d.indexOf('/'));
                if (slotNames.contains(d)) forwarded.add(name);
                else if (overridesShim(cls, name, Integer.parseInt(d.substring(d.indexOf('/') + 1)))) noPlace.add(name);
            }
            LOG.info("Legacy coremod class swap: the game's {} is a {} for the legacy mods; {} override(s) are forwarded from the modern player {}, {} have no place yet {}",
                    swap.vanilla().substring(swap.vanilla().lastIndexOf('/') + 1), cls.getSimpleName(), forwarded.size(), forwarded, noPlace.size(), noPlace);
        }
    }

    /** One start-up line per class a coremod changed in place: which of its changed methods the modern player's slots reach, which have no slot yet. */
    private void reportInPlace() {
        Set<String> slotNames = new LinkedHashSet<>();
        for (SwapSlot slot : SwapSlot.values()) if (methodName(slot) != null) slotNames.add(methodName(slot) + "/" + arity(slot));
        for (String vanilla : ClassSwaps.inPlaceClasses(mc())) {
            if (vanilla.contains("/client/") && !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) continue;
            List<String> reached = new ArrayList<>();
            List<String> noSlot = new ArrayList<>();
            for (String m : ClassSwaps.inPlace(mc(), vanilla)) (slotNames.contains(m) ? reached : noSlot).add(m.substring(0, m.indexOf('/')));
            LOG.info("Legacy coremod in-place swap: {} keeps its shim class, changed by the coremod's mixin; {} method(s) are reached from the modern player {}, {} run only when legacy code calls them {}",
                    vanilla.substring(vanilla.lastIndexOf('/') + 1), reached.size(), reached, noSlot.size(), noSlot);
        }
    }

    /** Whether a shim superclass declares the method (an override of the game's, not a method of the mod). */
    private boolean overridesShim(Class<?> cls, String name, int arity) {
        for (Class<?> c = cls.getSuperclass(); c != null; c = c.getSuperclass()) {
            if (!c.getName().startsWith(shim())) continue;
            for (Method m : Declared.methods(c)) if (m.getName().equals(name) && m.getParameterCount() == arity) return true;
        }
        return false;
    }
}
