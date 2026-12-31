package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import org.kylebeep.legacyconnector.core.flatten.ToldByTile;
import org.kylebeep.legacyconnector.core.worldgen.RegionChunks;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/**
 * Setters of the game's block entities that ask their level. While a chunk is generated a block entity has none, and the old games' tile entities took a
 * disc or an item there like any other value; here it is written without the level, with what the setter would have written beside it.
 */
public final class BlockEntitiesInGeneration {
    private BlockEntitiesInGeneration() {}

    /** Puts a disc into a jukebox, or takes it out (an empty stack); {@code access} is the world it was asked through, may be null. */
    public static void disc(JukeboxBlockEntity jukebox, ItemStack disc, LevelAccessor access) {
        if (jukebox.getLevel() != null) {
            jukebox.setTheItem(disc); // plays it
        } else {
            jukebox.item = disc;
            var pos = jukebox.getBlockPos();
            if (access instanceof WorldGenRegion region && RegionChunks.writable(region, pos.getX() >> 4, pos.getZ() >> 4) && region.getBlockEntity(pos) == jukebox) {
                var state = region.getBlockState(pos);
                if (state.hasProperty(JukeboxBlock.HAS_RECORD)) ToldByTile.put(region, pos, state.setValue(JukeboxBlock.HAS_RECORD, !disc.isEmpty()));
            }
        }
        jukebox.setChanged();
    }

    /** Sets a slot of any of the game's containers. */
    public static void slot(net.minecraft.world.Container container, int slot, ItemStack stack) {
        if (container instanceof AbstractFurnaceBlockEntity furnace) slot(furnace, slot, stack);
        else container.setItem(slot, stack);
    }

    /** Sets a slot of a furnace; a new thing to smelt starts from the beginning, with the time the server's recipes give. */
    public static void slot(AbstractFurnaceBlockEntity furnace, int slot, ItemStack stack) {
        if (furnace.getLevel() != null) {
            furnace.setItem(slot, stack);
            return;
        }
        if (slot < 0 || slot >= furnace.getContainerSize()) return;
        boolean same = !stack.isEmpty() && ItemStack.isSameItemSameComponents(furnace.items.get(slot), stack);
        furnace.items.set(slot, stack);
        stack.limitSize(furnace.getMaxStackSize(stack));
        if (slot == 0 && !same) {
            VanillaOps.setInt(furnace, AbstractFurnaceBlockEntity.class, "cookingTotalTime", cookTime(furnace, stack));
            VanillaOps.setInt(furnace, AbstractFurnaceBlockEntity.class, "cookingProgress", 0);
        }
        furnace.setChanged();
    }

    private static int cookTime(AbstractFurnaceBlockEntity furnace, ItemStack stack) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || stack.isEmpty()) return 200;
        RecipeType<? extends AbstractCookingRecipe> type = furnace instanceof BlastFurnaceBlockEntity ? RecipeType.BLASTING
                : furnace instanceof SmokerBlockEntity ? RecipeType.SMOKING : RecipeType.SMELTING;
        return server.getRecipeManager().getRecipeFor(type, new SingleRecipeInput(stack), server.overworld()).map(r -> r.value().getCookingTime()).orElse(200);
    }
}
