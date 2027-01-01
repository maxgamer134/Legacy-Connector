package org.kylebeep.legacyconnector.loader.transform.compat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

/**
 * AppleCore 3.3 and later (GTNH's line) for 1.7.10 changes Minecraft with mixins that replace whole methods; the older builds had a coremod whose hook class
 * the run time's places call (hunger, eating, the cake, the plants' random tick). Other mods listen to the same API in both. For a jar that implements the
 * API and has no such hook class, the places are given the layer's copy of those hooks ({@code compat/applecore/AppleCoreEvents}), in the list of the jar's
 * mixin handlers. No umbrella way: running replaced hunger, cake and plant methods in general would undo the modern game's own rules.
 */
public final class AppleCoreHooks1710 {
    private static final String OWNER = "org/kylebeep/legacyconnector/compat/applecore/AppleCoreEvents";
    private static final String PLAYER = "Lnet/minecraft/entity/player/EntityPlayer;", RESULT = ")Lcpw/mods/fml/common/eventhandler/Event$Result;";
    private static final String EVENT = ")Lcpw/mods/fml/common/eventhandler/Event;", STACK = "Lnet/minecraft/item/ItemStack;", WORLD = "Lnet/minecraft/world/World;";
    private static final String TICK = "net/minecraft/util/FoodStats.func_75118_a(" + PLAYER + ")V#";
    private static final String EAT = "net/minecraft/util/FoodStats.func_151686_a(Lnet/minecraft/item/ItemFood;" + STACK + ")V#";
    private static final String BUSH = "after:invokespecial net/minecraft/block/BlockBush.func_149674_a(" + WORLD + "IIILjava/util/Random;)V";

    /** Place, hook, what the hook takes and answers. */
    private static final String[][] FOOD = {
        {TICK + "after:putfield net/minecraft/util/FoodStats.field_75124_e I", "fireAllowExhaustionEvent", "(" + PLAYER + RESULT},
        {TICK + "const:4.0", "fireExhaustionTickEvent", "(" + PLAYER + "F)F"},
        {TICK + "after:fcmpl", "fireExhaustionMaxEvent", "(" + PLAYER + "FF" + EVENT},
        {TICK + "after:putfield net/minecraft/util/FoodStats.field_75127_a I", "fireAllowRegenEvent", "(" + PLAYER + RESULT},
        {TICK + "const:80", "fireRegenTickEvent", "(" + PLAYER + ")I"},
        {TICK + "replace:func_70691_i(F)V", "fireRegenEvent", "(" + PLAYER + EVENT},
        {TICK + "after:goto", "fireAllowStarvation", "(" + PLAYER + RESULT},
        {TICK + "const:80@2", "fireStarvationTickEvent", "(" + PLAYER + ")I"},
        {TICK + "replace:func_110143_aJ()F", "fireStarveEvent", "(" + PLAYER + EVENT},
        {EAT + "replace:func_150905_g(" + STACK + ")I", "onFoodStatsAdded", "(Lnet/minecraft/util/FoodStats;Lnet/minecraft/item/ItemFood;" + STACK + PLAYER + ")Ljava/lang/Object;"},
        {EAT + "replace:func_150906_h(" + STACK + ")F", "onPostFoodStatsAdded",
            "(Lnet/minecraft/util/FoodStats;Lnet/minecraft/item/ItemFood;" + STACK + "Ljava/lang/Object;IF" + PLAYER + ")V"},
        {"net/minecraft/block/BlockCake.func_150036_b(" + WORLD + "III" + PLAYER + ")V#replace:func_71024_bL()Lnet/minecraft/util/FoodStats;", "onBlockFoodEaten",
            "(Lnet/minecraft/block/Block;" + WORLD + PLAYER + ")V"},
        {"net/minecraft/entity/player/EntityPlayer.func_70636_d()V#const:1", "firePeacefulRegenEvent", "(" + PLAYER + EVENT},
        {"net/minecraft/entity/player/EntityPlayer.func_71057_bx()I#replace:func_77988_m()I", "getItemInUseMaxDuration", "(" + PLAYER + "I)I"},
    };
    /** Plant, where it asks, where it tells. */
    private static final String[][] PLANTS = {
        {"BlockCrops", BUSH, "tail"}, {"BlockStem", BUSH, "tail"}, {"BlockSapling", BUSH, "tail"}, {"BlockCocoa", "after:iload 4", "tail"},
        {"BlockNetherWart", "after:iload 4", "after:aload 0"}, {"BlockReed", "after:if_icmpge", "tail"}, {"BlockCactus", "after:if_icmpge", "tail"},
        {"BlockMushroom", "after:aload 5", "tail"},
    };

    private AppleCoreHooks1710() {}

    /** Whether the jar with these entries or classes (names with or without {@code .class}) is a build these hooks are for. */
    static boolean applies(Set<String> names) {
        return has(names, "squeek/applecore/api/AppleCoreAPI") && has(names, "squeek/applecore/api_impl/AppleCoreDispatcherImpl") && !has(names, "squeek/applecore/asm/Hooks");
    }

    private static boolean has(Set<String> names, String type) {
        return names.contains(type) || names.contains(type + ".class");
    }

    /** Adds the hooks to the list of mixin handlers in the translated jar's resources. */
    public static boolean addTo(Set<String> names, Map<String, byte[]> resources, String list) {
        if (!applies(names)) return false;
        byte[] before = resources.get(list);
        resources.put(list, ((before == null ? "" : new String(before, StandardCharsets.UTF_8)) + lines()).getBytes(StandardCharsets.UTF_8));
        return true;
    }

    static String lines() {
        StringBuilder out = new StringBuilder();
        for (String[] f : FOOD) line(out, f[0], f[1], f[2]);
        for (String[] p : PLANTS) {
            String tick = "net/minecraft/block/" + p[0] + ".func_149674_a(" + WORLD + "IIILjava/util/Random;)V#", values = "(Lnet/minecraft/block/Block;" + WORLD + "III";
            boolean spreads = p[0].equals("BlockMushroom");
            line(out, tick + p[1], "fireAllowPlantGrowthEvent", values + "Ljava/util/Random;" + RESULT);
            line(out, tick + p[2], spreads ? "fireOnGrowthWithoutMetadataChangeEvent" : "fireOnGrowthEvent", values + (spreads ? ")V" : "I)V"));
        }
        return out.toString();
    }

    private static void line(StringBuilder out, String place, String hook, String desc) {
        out.append(place).append('\t').append(OWNER).append('\t').append(hook).append('\t').append(desc).append('\n');
    }
}
