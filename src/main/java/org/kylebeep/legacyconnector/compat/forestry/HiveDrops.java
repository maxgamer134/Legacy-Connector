package org.kylebeep.legacyconnector.compat.forestry;

import forestry.api.IForestryApi;
import forestry.api.apiculture.genetics.BeeLifeStage;
import forestry.api.apiculture.genetics.IBee;
import forestry.apiculture.hives.BlockBeeHive;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.forestry.api.apiculture.IHiveDrop;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.HiveManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveRegistry;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** What legacy mods added to the drops of Forestry's own hives ({@code HiveDropsMixin} asks here when one of Forestry CE's is broken). */
public final class HiveDrops {
    private HiveDrops() {}

    /** Forestry CE's block to Forestry 4's name of the hive. */
    private static final Map<String, String> NAMES = Map.of("forest_hive", IHiveRegistry.forest, "meadows_hive", IHiveRegistry.meadows, "modest_hive", IHiveRegistry.desert,
            "tropical_hive", IHiveRegistry.jungle, "ender_hive", IHiveRegistry.end, "wintry_hive", IHiveRegistry.snow, "marshy_hive", IHiveRegistry.swamp);

    /**
     * The drops of one hive, drawn as Forestry CE does from its own and the added ones together: one princess, then drones and further items. CE
     * draws those again for each level of fortune; Forestry 4 did not, so that is among CE's own alone. Null when no mod added any, and CE goes on alone.
     */
    public static List<ItemStack> of(BlockBeeHive hive, ServerLevel level, BlockPos pos, int fortune) {
        String name = NAMES.get(BuiltInRegistries.BLOCK.getKey(hive).getPath());
        if (name == null || !(HiveManager.hiveRegistry instanceof Hives.Registry registry) || registry.drops(name).isEmpty()) return null;
        List<Object> all = new ArrayList<>(IForestryApi.INSTANCE.getHiveManager().getDrops(hive.getSpeciesId()));
        all.addAll(registry.drops(name));
        Util.shuffle(all, level.random);
        World world = World.mcc$wrap(level);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        List<ItemStack> out = new ArrayList<>();
        for (int round = 0; round <= 10 && out.isEmpty(); round++) {
            Object drop = draw(all, level, world, pos, fortune);
            if (drop instanceof IHiveDrop old) {
                add(out, old.getPrincess(world, x, y, z, fortune));
                break;
            }
            if (!(drop instanceof forestry.api.apiculture.hives.IHiveDrop own)) continue;
            IBee bee = own.createIndividual(level, pos);
            if (level.random.nextFloat() < own.getIgnobleChance(level, pos, fortune)) bee.setPristine(false);
            out.add(hive.adjustForDimension(level, pos, bee).createStack(BeeLifeStage.PRINCESS));
        }
        List<Object> own = all.stream().filter(drop -> !(drop instanceof IHiveDrop)).toList();
        for (int i = 0; i <= fortune; i++) {
            Object drop = draw(i == 0 ? all : own, level, world, pos, fortune);
            if (drop instanceof IHiveDrop old) addAll(out, old.getDrones(world, x, y, z, fortune));
            else if (drop instanceof forestry.api.apiculture.hives.IHiveDrop modern)
                out.add(hive.adjustForDimension(level, pos, modern.createIndividual(level, pos)).createStack(BeeLifeStage.DRONE));
            drop = draw(i == 0 ? all : own, level, world, pos, fortune);
            if (drop instanceof IHiveDrop old) addAll(out, old.getAdditional(world, x, y, z, fortune));
            else if (drop instanceof forestry.api.apiculture.hives.IHiveDrop modern) out.addAll(modern.getExtraItems(level, pos, fortune));
        }
        return out;
    }

    /** The first drop whose chance comes up, or null. */
    private static Object draw(List<Object> all, ServerLevel level, World world, BlockPos pos, int fortune) {
        for (Object drop : all) {
            boolean hit = drop instanceof IHiveDrop old ? level.random.nextInt(100) < old.getChance(world, pos.getX(), pos.getY(), pos.getZ())
                    : level.random.nextDouble() < ((forestry.api.apiculture.hives.IHiveDrop) drop).getChance(level, pos, fortune);
            if (hit) return drop;
        }
        return null;
    }

    private static void add(List<ItemStack> out, Object stack) {
        if (stack instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack s && s.getItem() != null) out.add(s.mcc$modern());
    }

    private static void addAll(List<ItemStack> out, Collection<?> stacks) {
        if (stacks != null) for (Object stack : stacks) add(out, stack);
    }
}
