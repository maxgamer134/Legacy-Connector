package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Constants a mod adds with Fabric-ASM to an enum 1.21.1 no longer has. The translation renamed the enum to the layer's stand-in (a plain class), so Fabric-ASM
 * has nothing to extend: the additions are kept here and the stand-in takes them when it is first asked. Called while mixins are prepared: no game class may be
 * named outside {@link Stand}.
 */
public final class GoneEnums {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final String CATEGORY = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantmentCategory";
    /** Stand-in (internal name) to the {name, struct class or null} of each constant not made yet. */
    private static final Map<String, List<String[]>> PENDING = new HashMap<>();

    private GoneEnums() {}

    /**
     * Asked by Fabric-ASM's {@code EnumAdder.build()}: whether the additions are for an enum that is gone, and so must not be registered with Fabric-ASM.
     */
    public static boolean take(String type, Collection<?> additions) {
        // the builder's type is a name the mod had resolved: the intermediary one, or Mojang's where the resolver still knows it
        if (type.equals("net/minecraft/class_1886") || type.equals("net/minecraft/world/item/enchantment/EnchantmentCategory")) type = CATEGORY;
        boolean standIn = type.startsWith("org/kylebeep/legacyconnector/");
        if (!standIn && !type.startsWith("net/minecraft/class_")) return false;
        List<String[]> named = new ArrayList<>();
        for (Object addition : additions) {
            try {
                named.add(new String[] {(String) Declared.publicField(addition.getClass(), "name").get(addition),
                        (String) Declared.publicField(addition.getClass(), "structClass").get(addition)});
            } catch (ReflectiveOperationException e) {
                LOGGER.warn("A constant a mod adds to {} could not be read: {}", type.replace('/', '.'), e.toString());
            }
        }
        if (type.equals(CATEGORY)) {
            synchronized (PENDING) {
                PENDING.computeIfAbsent(type, k -> new ArrayList<>()).addAll(named);
            }
        } else {
            LOGGER.warn("A mod adds the constants {} to {}, an enum 1.21.1 no longer has: they are left out, and what uses them does not work",
                    named.stream().map(a -> a[0]).toList(), type.replace('/', '.'));
        }
        return true;
    }

    /** The constants waiting for this stand-in, once. */
    static List<String[]> drain(String type) {
        synchronized (PENDING) {
            List<String[]> waiting = PENDING.remove(type);
            return waiting == null ? List.of() : waiting;
        }
    }

    /** {@code ClassTinkerers.getEnum}: an enum of the game as Fabric-ASM looks it up, or one that is a stand-in now. */
    public static Object lookup(Class<?> type, String name) {
        if (!type.isEnum()) return get(type, name);
        for (Object constant : type.getEnumConstants()) if (((Enum<?>) constant).name().equals(name)) return constant;
        throw new IllegalArgumentException("Unable to find " + name + " in " + type.getName());
    }

    /** A constant of a stand-in. */
    public static Object get(Class<?> type, String name) {
        try {
            for (Object constant : (Object[]) Declared.publicMethod(type, "values").invoke(null)) {
                if (name.equals(Declared.publicMethod(constant.getClass(), "name").invoke(constant))) return constant;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("The constant " + name + " cannot be looked up in " + type.getName() + ", a stand-in for an enum 1.21.1 no longer has", e);
        }
        throw new IllegalArgumentException("Unable to find " + name + " in " + type.getName() + ", a stand-in for an enum 1.21.1 no longer has: the mod's additions to it "
                + "are left out");
    }

    /** What names game classes: loaded only once the stand-in is in use. */
    public static final class Stand {
        private Stand() {}

        /** Makes the constants mods added to the enchantment categories. */
        public static void categories() {
            for (String[] constant : drain(CATEGORY)) {
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.create(constant[0], fits(constant[0], constant[1]));
            }
        }

        /** What the constant's own class answers for an item; the class is made at the first question. */
        private static Predicate<net.minecraft.world.item.Item> fits(String name, String structClass) {
            return new Predicate<>() {
                private Predicate<net.minecraft.world.item.Item> own;

                @Override
                public synchronized boolean test(net.minecraft.world.item.Item item) {
                    if (own == null) own = own(name, structClass);
                    return own.test(item);
                }
            };
        }

        private static Predicate<net.minecraft.world.item.Item> own(String name, String structClass) {
            try {
                if (structClass != null) {
                    Class<?> type = Class.forName(structClass.replace('/', '.'), true, GoneEnums.class.getClassLoader());
                    var constructor = type.getDeclaredConstructor();
                    constructor.setAccessible(true);
                    Object made = constructor.newInstance();
                    for (var method : type.getDeclaredMethods()) {
                        if (method.getReturnType() != boolean.class || method.getParameterCount() != 1
                                || method.getParameterTypes()[0] != net.minecraft.world.item.Item.class) continue;
                        method.setAccessible(true);
                        return item -> {
                            try {
                                return (boolean) method.invoke(made, item);
                            } catch (ReflectiveOperationException e) {
                                return false;
                            }
                        };
                    }
                }
                LOGGER.warn("The enchantment category {} a mod added does not say which items it takes: it takes none", name);
            } catch (ReflectiveOperationException | Error e) { // Mixin refuses a class with an Error of its own
                LOGGER.warn("The enchantment category {} a mod added cannot be made: it takes no item ({})", name, e.toString());
            }
            return item -> false;
        }
    }
}
