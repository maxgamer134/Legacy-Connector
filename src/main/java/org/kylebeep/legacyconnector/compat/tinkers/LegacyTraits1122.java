package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs a 1.12.2 add-on's own Tinkers' Construct trait code ({@code ITrait}) for a native 1.21.1 tool. Called by the optional
 * {@code tinkers_legacy_1122} stand-in, whose modifier module ({@code tinkers_legacy_1122:legacy_trait}) forwards the native modifier
 * hooks here with plain 1.21.1 types; {@link FoundryTinkers1122} writes one such modifier for each trait the native mod has no
 * counterpart of.
 *
 * <p>The trait sees a copy of the tool as a 1.12.2 stack whose tag lists the trait (root {@code Traits}) and its level (root
 * {@code Modifiers}), so traits that read their own level work. What the trait changes on that copy (its tag, the damage it deals the
 * tool through {@code ToolHelper}) does not reach the native tool: the native tool keeps its own durability and data. Every call is
 * guarded: a trait that throws is logged once per trait and hook, and the native hook goes on with its own value.
 */
public final class LegacyTraits1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final String REGISTRY = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.library.TinkerRegistry";
    private static final Object NONE = new Object();
    private static final Map<String, Object> TRAITS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private LegacyTraits1122() {}

    /** Whether the trait (with {@code level}: {@code name + level} first, as leveled traits are registered) is registered. */
    public static boolean known(String name, int level) {
        return trait(name, level) != null;
    }

    /** {@code ITrait.damage}: the melee damage after the trait, from the damage so far. */
    public static float damage(String name, int level, ItemStack tool, LivingEntity attacker, LivingEntity target, float baseDamage, float damage,
            boolean critical) {
        Object t = trait(name, level);
        if (t == null || attacker == null || target == null) return damage;
        Object out = call(t, name, "damage", 6, view(tool, name, level), living(attacker), living(target), baseDamage, damage, critical);
        return out instanceof Float f && Float.isFinite(f) ? f : damage;
    }

    /** {@code ITrait.onHit}: before the hit lands. */
    public static void onHit(String name, int level, ItemStack tool, LivingEntity attacker, LivingEntity target, float damage, boolean critical) {
        Object t = trait(name, level);
        if (t == null || attacker == null || target == null) return;
        call(t, name, "onHit", 5, view(tool, name, level), living(attacker), living(target), damage, critical);
    }

    /** {@code ITrait.afterHit}: after the hit, with the damage dealt. */
    public static void afterHit(String name, int level, ItemStack tool, LivingEntity attacker, LivingEntity target, float dealt, boolean critical,
            boolean hit) {
        Object t = trait(name, level);
        if (t == null || attacker == null || target == null) return;
        call(t, name, "afterHit", 6, view(tool, name, level), living(attacker), living(target), dealt, critical, hit);
    }

    /** {@code ITrait.miningSpeed}: the break speed after the trait (a 1.12.2 {@code BreakSpeed} event carries it). */
    public static float breakSpeed(String name, int level, ItemStack tool, Player player, BlockState state, BlockPos pos, float original,
            float current) {
        Object t = trait(name, level);
        if (t == null || player == null || !(EntityBridge1122.wrap(player) instanceof EntityPlayer legacyPlayer)) return current;
        PlayerEvent.BreakSpeed event = new PlayerEvent.BreakSpeed(legacyPlayer, StatesBridge1122.toLegacy(state), original,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos == null ? player.blockPosition() : pos));
        event.setNewSpeed(current);
        call(t, name, "miningSpeed", 2, view(tool, name, level), event);
        float out = event.getNewSpeed();
        return Float.isFinite(out) ? out : current;
    }

    /** {@code ITrait.afterBlockBreak}. */
    public static void afterBlockBreak(String name, int level, ItemStack tool, Level world, BlockState state, BlockPos pos, LivingEntity breaker,
            boolean effective) {
        Object t = trait(name, level);
        if (t == null || breaker == null) return;
        call(t, name, "afterBlockBreak", 6, view(tool, name, level), WorldBridge1122.wrap(world), StatesBridge1122.toLegacy(state),
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), living(breaker), effective);
    }

    /** {@code ITrait.onToolDamage}: the damage the tool takes after the trait. */
    public static int toolDamage(String name, int level, ItemStack tool, int amount, LivingEntity holder) {
        Object t = trait(name, level);
        if (t == null) return amount;
        Object out = call(t, name, "onToolDamage", 4, view(tool, name, level), amount, amount, holder == null ? null : living(holder));
        return out instanceof Integer i ? Math.max(0, i) : amount;
    }

    /** {@code ITrait.onUpdate}: every tick while the tool is in an inventory. */
    public static void inventoryTick(String name, int level, ItemStack tool, Level world, Entity holder, int slot, boolean selected) {
        Object t = trait(name, level);
        if (t == null || holder == null) return;
        call(t, name, "onUpdate", 5, view(tool, name, level), WorldBridge1122.wrap(world), EntityBridge1122.wrap(holder), slot, selected);
    }

    private static EntityLivingBase living(LivingEntity e) {
        return EntityBridge1122.wrap(e) instanceof EntityLivingBase l ? l : null;
    }

    /** A 1.12.2 copy of the tool whose tag names the trait and its level the way Tinkers' Construct 1.12.2 stores them. */
    static legacyconnector.v1_12_2.net.minecraft.item.ItemStack view(ItemStack tool, String name, int level) {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack view = Stacks1122.fromModern(tool == null ? ItemStack.EMPTY : tool);
        if (view.isEmpty()) return view;
        NBTTagCompound tag = view.getTagCompound() == null ? new NBTTagCompound() : view.getTagCompound();
        NBTTagList traits = new NBTTagList();
        traits.appendTag(new NBTTagString(identifier(name, level)));
        tag.setTag("Traits", traits);
        NBTTagCompound modifier = new NBTTagCompound();
        modifier.setString("identifier", name);
        modifier.setInteger("level", Math.max(1, level));
        modifier.setInteger("color", 0xFFFFFF);
        NBTTagList modifiers = new NBTTagList();
        modifiers.appendTag(modifier);
        tag.setTag("Modifiers", modifiers);
        view.setTagCompound(tag);
        return view;
    }

    private static String identifier(String name, int level) {
        Object t = trait(name, level);
        if (t != null) {
            try {
                Object id = Declared.publicMethod(t.getClass(), "getIdentifier").invoke(t);
                if (id instanceof String s) return s;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // falls back to the name
            }
        }
        return name;
    }

    /** The registered trait: {@code name + level} (leveled traits), then {@code name}, then a modifier of that name that is a trait. */
    static Object trait(String name, int level) {
        if (name == null || name.isEmpty()) return null;
        Object t = TRAITS.computeIfAbsent(name + "#" + level, k -> {
            Object found = lookup("getTrait", name + level);
            if (found == null) found = lookup("getTrait", name);
            if (found == null) {
                Object modifier = lookup("getModifier", name);
                if (modifier != null && hasMethod(modifier, "onHit")) found = modifier;
            }
            return found == null ? NONE : found;
        });
        return t == NONE ? null : t;
    }

    private static Object lookup(String getter, String id) {
        try {
            Class<?> registry = Class.forName(REGISTRY, true, Thread.currentThread().getContextClassLoader());
            return registry.getMethod(getter, String.class).invoke(null, id);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (FAILED.add("lookup")) LOG.warn("Legacy Connector: the 1.12.2 Tinkers' Construct trait registry could not be read: {}", e.toString());
            return null;
        }
    }

    private static boolean hasMethod(Object o, String name) {
        try {
            for (Method m : Declared.publicMethods(o.getClass())) if (m.getName().equals(name)) return true;
        } catch (LinkageError e) { // see find
            for (Class<?> c : interfaces(o.getClass(), new java.util.LinkedHashSet<>()))
                for (Method m : c.getMethods()) if (m.getName().equals(name)) return true;
        }
        return false;
    }

    static Object call(Object trait, String name, String method, int arity, Object... args) {
        Method m = METHODS.computeIfAbsent(trait.getClass().getName() + "#" + method, k -> find(trait.getClass(), method, arity));
        if (m == null) return null;
        try {
            return m.invoke(trait, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof VirtualMachineError fatal) throw fatal;
            if (FAILED.add(name + "#" + method)) {
                LOG.warn("Legacy Connector: the 1.12.2 Tinkers' Construct trait '{}' failed in {} on a native tool (logged once; the native hook goes on without it): {}",
                        name, method, cause.toString());
            }
            return null;
        } catch (IllegalAccessException | IllegalArgumentException e) {
            if (FAILED.add(name + "#" + method)) LOG.warn("Legacy Connector: cannot call {} of the 1.12.2 trait '{}': {}", method, name, e.toString());
            return null;
        }
    }

    /**
     * The hook as its interface declares it, which is how Tinkers' Construct calls it. The trait's own class is asked last: its methods cannot be listed
     * when one of them names a class of a mod that is not installed (armour hooks of an optional add-on), and the hooks still have to run.
     */
    static Method find(Class<?> type, String name, int arity) {
        for (Class<?> c : interfaces(type, new java.util.LinkedHashSet<>())) {
            if (c.getSimpleName().equals("IProjectileTrait")) continue; // its afterHit has as many parameters as a tool trait's
            Method m = in(c, name, arity);
            if (m != null) return m;
        }
        return in(type, name, arity);
    }

    private static Set<Class<?>> interfaces(Class<?> type, Set<Class<?>> out) {
        for (Class<?> c = type; c != null; c = c.getSuperclass())
            for (Class<?> i : c.getInterfaces()) if (out.add(i)) interfaces(i, out);
        return out;
    }

    private static Method in(Class<?> type, String name, int arity) {
        try {
            for (Method m : type.getMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != arity || m.isBridge()) continue;
                try {
                    m.setAccessible(true);
                } catch (RuntimeException ignored) {
                    // public method of a public type: callable as is
                }
                return m;
            }
        } catch (LinkageError e) {
            if (FAILED.add(type.getName())) LOG.warn("Legacy Connector: the hooks of the 1.12.2 trait class {} cannot be listed: {}", type.getName(), e.toString());
        }
        return null;
    }
}
