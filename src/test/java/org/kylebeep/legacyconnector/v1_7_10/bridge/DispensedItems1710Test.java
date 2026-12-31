package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemHoe;
import legacyconnector.v1_7_10.net.minecraft.item.ItemMinecart;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.level.block.DispenserBlock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import testmod1710.Eater1710;
import testmod1710.GridWorld1710;

/** A 1.7.10 mod's armour, carts and items with a behaviour of their own are dispensed by it, although they are registered only later; hoes ask first. */
class DispensedItems1710Test {
    private static OpenItemRegistry items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    /** What the game's dispensers do with the item once it has got its modern one. */
    private static net.minecraft.core.dispenser.DispenseItemBehavior registered(Item item) {
        var variant = new LegacyItemAdapter(item, 0, new net.minecraft.world.item.Item.Properties());
        item.mcc$variants.put(0, variant);
        DispenserBridge.variantRegistered(item, variant);
        return DispenserBlock.DISPENSER_REGISTRY.get(variant);
    }

    @Test
    void givenBeforeTheItemIsRegistered() {
        Item own = new Item();
        IBehaviorDispenseItem behaviour = (source, stack) -> stack;
        BlockDispenser.dispenseBehaviorRegistry.putObject(own, behaviour);
        assertSame(behaviour, DispenserBridge.fromModern(registered(own)));
    }

    @Test
    void aUsedUpStackLeavesTheSlotEmpty() {
        var apples = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 2);
        var modern = DispenserBridge.toModern((source, stack) -> {
            ItemStack.mcc$set$stackSize(stack, ItemStack.mcc$get$stackSize(stack) - 1);
            return stack;
        });
        var left = modern.dispense(null, apples);
        assertSame(net.minecraft.world.item.Items.APPLE, left.getItem());
        assertTrue(left.getCount() == 1);
        assertSame(net.minecraft.world.item.ItemStack.EMPTY, modern.dispense(null, left), "BlockDispenser stored null for a stack of none");
    }

    @Test
    void armourIsPutOnAndCartsOnRails() {
        assertSame(ArmorItem.DISPENSE_ITEM_BEHAVIOR, registered(new ItemArmor(ItemArmor.ArmorMaterial.IRON, 0, 1)));
        assertNotNull(registered(new ItemMinecart(0)));
    }

    public static class Builder extends Eater1710 {
        public Builder(World world) { super(world); }
        @Override public boolean canPlayerEdit(int x, int y, int z, int side, ItemStack stack) { return true; }
    }

    public static class Land extends GridWorld1710 {
        @Override public boolean isAirBlock(int x, int y, int z) { return getBlock(x, y, z) == Blocks.air; }
    }

    public static final class Farmers {
        final boolean cancel;
        int asked;

        Farmers(boolean cancel) {
            this.cancel = cancel;
        }

        @SubscribeEvent
        public void onHoe(UseHoeEvent event) {
            asked++;
            if (cancel) event.setCanceled(true);
            else event.setResult(Event.Result.ALLOW);
        }
    }

    @Test
    void handlersAnswerForAModsHoe() throws ReflectiveOperationException {
        var hoe = new ItemHoe(Item.ToolMaterial.IRON);
        hoe.mcc$variants.put(0, new LegacyItemAdapter(hoe, 0, new net.minecraft.world.item.Item.Properties()));
        var world = Allocated.of(Land.class).reset();
        world.setBlock(0, 64, 0, Blocks.dirt);
        var farmer = Allocated.of(Builder.class);
        Allocated.set(farmer, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, "capabilities",
                new legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities());
        for (boolean cancel : new boolean[] {true, false}) {
            var farmers = new Farmers(cancel);
            MinecraftForge.EVENT_BUS.register(farmers);
            try {
                boolean used = hoe.onItemUse(new ItemStack(hoe), farmer, world, 0, 64, 0, 1, 0.5F, 1.0F, 0.5F);
                if (cancel) assertFalse(used);
                else assertTrue(used);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(farmers);
            }
            assertTrue(farmers.asked == 1);
            assertSame(Blocks.dirt, world.getBlock(0, 64, 0), "the handler did it, or nobody");
        }
    }
}
