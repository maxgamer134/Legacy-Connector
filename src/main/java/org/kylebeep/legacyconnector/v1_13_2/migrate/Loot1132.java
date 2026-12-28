package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.resources.Identifier;

/** 1.13's {@code LootTableList} fields 1.14 dropped (an entity's table comes from its type since), by SRG id, under the names the tables have today. */
public final class Loot1132 {
    private Loot1132() {}

    public static Identifier table(String field) {
        return Identifier.withDefaultNamespace(switch (field) {
            case "field_186423_e" -> "chests/village/village_weaponsmith";
            case "field_186432_n" -> "entities/witch";
            case "field_186433_o" -> "entities/blaze";
            case "field_186434_p" -> "entities/creeper";
            case "field_186435_q" -> "entities/spider";
            case "field_186436_r" -> "entities/cave_spider";
            case "field_186437_s" -> "entities/giant";
            case "field_186438_t" -> "entities/silverfish";
            case "field_186439_u" -> "entities/enderman";
            case "field_186440_v" -> "entities/guardian";
            case "field_186441_w" -> "entities/elder_guardian";
            case "field_186442_x" -> "entities/shulker";
            case "field_186443_y" -> "entities/iron_golem";
            case "field_186444_z" -> "entities/snow_golem";
            case "field_186393_A" -> "entities/rabbit";
            case "field_186394_B" -> "entities/chicken";
            case "field_203250_E" -> "entities/phantom";
            case "field_186395_C" -> "entities/pig";
            case "field_189969_E" -> "entities/polar_bear";
            case "field_186396_D" -> "entities/horse";
            case "field_191190_H" -> "entities/donkey";
            case "field_191191_I" -> "entities/mule";
            case "field_186397_E" -> "entities/zombie_horse";
            case "field_186398_F" -> "entities/skeleton_horse";
            case "field_186399_G" -> "entities/cow";
            case "field_186400_H" -> "entities/mooshroom";
            case "field_186401_I" -> "entities/wolf";
            case "field_186402_J" -> "entities/ocelot";
            case "field_186403_K" -> "entities/sheep";
            case "field_186377_ab" -> "entities/bat";
            case "field_186378_ac" -> "entities/slime";
            case "field_186379_ad" -> "entities/magma_cube";
            case "field_186380_ae" -> "entities/ghast";
            case "field_186381_af" -> "entities/squid";
            case "field_186382_ag" -> "entities/endermite";
            case "field_186383_ah" -> "entities/zombie";
            case "field_186384_ai" -> "entities/zombified_piglin";
            case "field_186385_aj" -> "entities/skeleton";
            case "field_186386_ak" -> "entities/wither_skeleton";
            case "field_189968_an" -> "entities/stray";
            case "field_191182_ar" -> "entities/husk";
            case "field_191183_as" -> "entities/zombie_villager";
            case "field_191184_at" -> "entities/villager";
            case "field_191185_au" -> "entities/evoker";
            case "field_191186_av" -> "entities/vindicator";
            case "field_191187_aw" -> "entities/llama";
            case "field_192561_ax" -> "entities/parrot";
            case "field_203812_az" -> "entities/pufferfish";
            case "field_191188_ax" -> "entities/vex";
            case "field_191189_ay" -> "entities/ender_dragon";
            case "field_203249_aB" -> "entities/turtle";
            case "field_203810_aD" -> "entities/salmon";
            case "field_203811_aE" -> "entities/cod";
            case "field_204311_aI" -> "entities/tropical_fish";
            case "field_204770_aM" -> "entities/drowned";
            case "field_205214_aN" -> "entities/dolphin";
            default -> throw new IllegalArgumentException("not a 1.13 loot table: " + field);
        });
    }

    /** {@code entry.weight = weight} (the other loot made in code: {@link LootCode1132}). */
    public static void setWeight(net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer entry, int weight) {
        if (entry instanceof net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer single) single.weight = weight;
    }

    /** The random numbers a function works with: the context's. */
    public static java.util.Random random(net.minecraft.world.level.storage.loot.LootContext context) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(context.getRandom());
    }

    /** {@code function.apply(stack, random, context)}: the work alone; the caller asked for the conditions itself. */
    public static net.minecraft.world.item.ItemStack apply(net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction function,
            net.minecraft.world.item.ItemStack stack, java.util.Random random, net.minecraft.world.level.storage.loot.LootContext context) {
        try {
            return (net.minecraft.world.item.ItemStack) Work.RUN.invokeExact(function, stack, context);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code function.getConditions()}. */
    public static net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] conditions(
            net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction function) {
        try {
            return ((java.util.List<?>) Work.CONDITIONS.invoke(function)).toArray(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0]);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** The game keeps both to a function and its subclasses. */
    private static final class Work {
        static final java.lang.invoke.MethodHandle RUN, CONDITIONS;

        static {
            Class<?> type = net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.class;
            try {
                var lookup = java.lang.invoke.MethodHandles.privateLookupIn(type, java.lang.invoke.MethodHandles.lookup());
                RUN = lookup.findVirtual(type, "run", java.lang.invoke.MethodType.methodType(net.minecraft.world.item.ItemStack.class,
                        net.minecraft.world.item.ItemStack.class, net.minecraft.world.level.storage.loot.LootContext.class));
                CONDITIONS = lookup.findGetter(type, "predicates", java.util.List.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
