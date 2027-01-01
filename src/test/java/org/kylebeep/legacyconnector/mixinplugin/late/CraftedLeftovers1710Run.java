package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** Takes the result of a grid with one ingredient and prints what is in the grid, how many bowls the player has and how many items fell to the ground. */
public final class CraftedLeftovers1710Run {
    private CraftedLeftovers1710Run() {}

    static class Pot extends Item {
        final boolean leaves;

        Pot(boolean leaves) {
            this.leaves = leaves;
        }

        @Override
        public boolean hasContainerItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            return true;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.item.ItemStack getContainerItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bowl);
        }

        @Override
        public boolean doesContainerItemLeaveCraftingGrid(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            return leaves;
        }
    }

    /** What the game's manager answers with a recipe that leaves the remainders alone, and without any. */
    private static final class Recipes extends RecipeManager {
        final boolean found;

        Recipes(BlocksLevel level, boolean found) {
            super(level.registryAccess());
            this.found = found;
        }

        @Override
        public <I extends RecipeInput, T extends Recipe<I>> NonNullList<ItemStack> getRemainingItemsFor(RecipeType<T> type, I input, Level level) {
            var left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
            for (int i = 0; i < left.size(); i++) {
                ItemStack used = input.getItem(i);
                left.set(i, !found ? used : used.hasCraftingRemainingItem() ? used.getCraftingRemainingItem() : ItemStack.EMPTY);
            }
            return left;
        }
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        GameForTests.living();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        NeoForge.EVENT_BUS.start();
        var registry = OpenItemRegistry.open();
        try (var game = new RunningGame()) {
            var leaving = new LegacyItemAdapter(new Pot(true), 0, new net.minecraft.world.item.Item.Properties());
            var staying = new LegacyItemAdapter(new Pot(false), 0, new net.minecraft.world.item.Item.Properties());
            take("leaves", leaving, 1, false, true);
            take("leaves, a pile", leaving, 3, false, true);
            take("stays", staying, 1, false, true);
            take("leaves, no room", leaving, 1, true, true);
            take("leaves, a pile, no room", leaving, 3, true, true);
            take("milk", Items.MILK_BUCKET, 1, false, true);
            take("no recipe", leaving, 2, false, false);
        } finally {
            registry.restore();
        }
        System.exit(0);
    }

    private static void take(String name, net.minecraft.world.item.Item ingredient, int count, boolean full, boolean found) throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        level.recipes = new Recipes(level, found);
        Player player = AServerPlayer.source(level);
        if (full) for (int i = 0; i < player.getInventory().getContainerSize(); i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        var menu = new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player who, int slot) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player who) { return true; }
        };
        var grid = new TransientCraftingContainer(menu, 3, 3);
        grid.setItem(4, new ItemStack(Holder.direct(ingredient), count));
        new ResultSlot(player, grid, new ResultContainer(), 0, 0, 0).onTake(player, new ItemStack(Items.CAKE));
        ItemStack rest = grid.getItem(4);
        String left = rest.isEmpty() ? "-" : rest.getCount() + " " + (rest.is(Items.BOWL) ? "bowl" : rest.is(Items.BUCKET) ? "bucket" : rest.getItem() == ingredient ? "pot" : rest.toString());
        int bowls = player.getInventory().countItem(Items.BOWL);
        System.out.println(name + " grid=" + left + " bowls=" + bowls + " dropped=" + level.added.size());
    }
}
