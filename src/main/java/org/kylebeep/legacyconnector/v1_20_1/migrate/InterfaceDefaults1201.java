package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.IShearable;

/**
 * What the default methods of old interfaces answered, for an override that calls the default itself ({@code IForgeShearable.super.isShearable(...)};
 * the {@code @default} rows of {@code forward/<version>/mc-calls.tsv}). Asking the object instead led back to the override, without end.
 */
public final class InterfaceDefaults1201 {
    private InterfaceDefaults1201() {}

    /** Forge 36 to 47: {@code true}. */
    public static boolean isShearable(IShearable self, ItemStack shears, Level level, BlockPos pos) {
        return true;
    }

    /** Forge 36 to 47: {@code Collections.emptyList()}. */
    public static List<ItemStack> onSheared(IShearable self, Player player, ItemStack shears, Level level, BlockPos pos, int fortune) {
        return java.util.Collections.emptyList();
    }

    /** Forge 25 to 31: {@code true}. */
    public static boolean isShearableOld(IShearable self, ItemStack shears, LevelReader level, BlockPos pos) {
        return true;
    }

    /** Forge 28 to 31: {@code NonNullList.create()}, a list the caller may fill. */
    public static List<ItemStack> onShearedOld(IShearable self, ItemStack shears, LevelAccessor level, BlockPos pos, int fortune) {
        return NonNullList.create();
    }

    /** {@code Hopper.SUCK}. */
    public static VoxelShape suckShape(Hopper self) {
        return HopperShapes1201.suck();
    }

    public static SoundEvent equipSound(Equipable self) {
        return SoundEvents.ARMOR_EQUIP_GENERIC.value();
    }

    /** {@code getBiomeManager().getBiome(pos)}. */
    public static Holder<Biome> biome(LevelReader self, BlockPos pos) {
        return RegionBiomes1201.biomeManager(self).getBiome(pos);
    }

    /** The same until 1.18.1, whose levels answered the biome itself. */
    public static Biome biomeOf(LevelReader self, BlockPos pos) {
        return biome(self, pos).value();
    }
}
