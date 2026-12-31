package legacyconnector.v1_7_10.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An element a mod assigns in {@code mainInventory}/{@code armorInventory} is worn or held (#151: suits put on a preview figure). */
class SlotArrayStore1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A view of a modern stack without its legacy item (the item bridge needs the game's mixins). */
    private static ItemStack stack(net.minecraft.world.item.Item item) throws Exception {
        var c = ItemStack.class.getDeclaredConstructor(net.minecraft.world.item.ItemStack.class, legacyconnector.v1_7_10.net.minecraft.item.Item.class);
        c.setAccessible(true);
        ItemStack stack = c.newInstance(new net.minecraft.world.item.ItemStack(item), null);
        var wrapped = ItemStack.class.getDeclaredField("mcc$wrapped");
        wrapped.setAccessible(true);
        wrapped.setBoolean(stack, true);
        return stack;
    }

    private static net.minecraft.world.entity.player.Inventory modern(InventoryPlayer inv) throws Exception {
        var f = InventoryPlayer.class.getDeclaredField("mcc$inv");
        f.setAccessible(true);
        return (net.minecraft.world.entity.player.Inventory) f.get(inv);
    }

    @Test
    void armourAndMainSlots() throws Exception {
        InventoryPlayer inv = new InventoryPlayer(null);
        ItemStack helmet = stack(Items.IRON_HELMET), apple = stack(Items.APPLE);
        ItemStack[] main = InventoryPlayer.mcc$live$mainInventory(inv);
        InventoryPlayer.mcc$storeSlot(InventoryPlayer.mcc$live$armorInventory(inv), 3, helmet);
        InventoryPlayer.mcc$storeSlot(main, 5, apple);
        assertSame(helmet.mcc$modern(), modern(inv).armor.get(3));
        assertSame(apple.mcc$modern(), modern(inv).items.get(5));
        assertSame(apple, main[5]);
        InventoryPlayer.mcc$storeSlot(main, 5, null);
        assertTrue(modern(inv).items.get(5).isEmpty());
    }

    @Test
    void copiedAndFilledSlots() throws Exception {
        InventoryPlayer inv = new InventoryPlayer(null);
        ItemStack helmet = stack(Items.IRON_HELMET);
        ItemStack[] worn = {null, null, null, helmet};
        InventoryPlayer.mcc$arraycopy(worn, 0, InventoryPlayer.mcc$live$armorInventory(inv), 0, 4);
        assertSame(helmet.mcc$modern(), modern(inv).armor.get(3));
        InventoryPlayer.mcc$fill(InventoryPlayer.mcc$live$armorInventory(inv), null);
        assertTrue(modern(inv).armor.get(3).isEmpty());
        modern(inv).items.set(2, new net.minecraft.world.item.ItemStack(Items.APPLE));
        modern(inv).items.set(7, new net.minecraft.world.item.ItemStack(Items.APPLE));
        ItemStack[] none = new ItemStack[36];
        InventoryPlayer.mcc$arraycopy(none, 0, none.clone(), 0, 36); // another array: nothing to do with the inventory
        InventoryPlayer.mcc$fill(none, 0, 5, null);
        assertTrue(!modern(inv).items.get(2).isEmpty() && !modern(inv).items.get(7).isEmpty());
    }

    @Test
    void anyOtherArrayIsOnlyAnArray() throws Exception {
        InventoryPlayer inv = new InventoryPlayer(null);
        ItemStack[] own = new ItemStack[4];
        ItemStack apple = stack(Items.APPLE);
        InventoryPlayer.mcc$storeSlot(own, 0, apple);
        assertSame(apple, own[0]);
        assertTrue(modern(inv).armor.get(0).isEmpty());
    }
}
