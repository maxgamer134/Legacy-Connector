package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.AnimalChest;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S2DPacketOpenWindow;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S2FPacketSetSlot;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.Path;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathPoint;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Items, inventories, two packets and the pathfinder's heap, as 1.7.10 had them. */
class ItemsAndPackets1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    @Test void aModsLighterStartsAsFlintAndSteel() {
        var lighter = new ItemFlintAndSteel() {};
        assertEquals(1, lighter.getItemStackLimit());
        assertEquals(64, lighter.getMaxDamage());
        assertSame(CreativeTabs.tabTools, lighter.getCreativeTab());
    }

    @Test void oneEnchantedBookForEveryLevel() {
        var books = (ItemEnchantedBook) Items.enchanted_book;
        List<ItemStack> list = new ArrayList<>();
        books.func_92113_a(Enchantment.sharpness, list);
        assertEquals(5, list.size());
        for (int i = 0; i < 5; i++) {
            var stored = books.func_92110_g(list.get(i));
            assertEquals(1, stored.tagCount());
            assertEquals(i + 1, stored.getCompoundTagAt(0).getShort("lvl"));
            assertEquals(Enchantment.sharpness.effectId, stored.getCompoundTagAt(0).getShort("id"));
        }
    }

    @Test void aLootEntryOfOneBook() {
        var entry = ((ItemEnchantedBook) Items.enchanted_book).func_92114_b(new Random(1));
        assertNotNull(entry.theItemId);
        assertEquals(1, entry.theMinimumChanceToGenerateItem);
        assertEquals(1, entry.theMaximumChanceToGenerateItem);
        assertEquals(1, entry.itemWeight);
    }

    @Test void aHorsesChestHasItsNameAndSize() {
        var chest = new AnimalChest("Chest", 5);
        assertEquals(5, chest.getSizeInventory());
        assertEquals("Chest", chest.getInventoryName());
        assertFalse(chest.hasCustomInventoryName());
    }

    /** A quarter of the hit, at least one, on every armour piece. */
    @Test void armourIsWornByAQuarterOfTheHit() throws Exception {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        var player = new EntityPlayerMP(modern);
        var helmet = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET);
        modern.getInventory().armor.set(3, helmet);
        player.inventory.damageArmor(12.0F);
        assertEquals(3, helmet.getDamageValue());
        player.inventory.damageArmor(1.0F);
        assertEquals(4, helmet.getDamageValue());
    }

    @Test void aPacketSetsOneSlotToACopy() {
        var stack = new ItemStack(Items.apple, 3);
        var packet = new S2FPacketSetSlot(2, 7, stack);
        assertEquals(2, packet.func_149175_c());
        assertEquals(7, packet.func_149173_d());
        assertNotSame(stack, packet.func_149174_e());
        assertSame(Items.apple, packet.func_149174_e().getItem());
        assertEquals(3, ItemStack.mcc$get$stackSize(packet.func_149174_e()));
    }

    @Test void aPacketOpensAWindowWithWhatItWasGiven() {
        var packet = new S2DPacketOpenWindow(3, 1, "Chest", 27, true);
        assertEquals(3, packet.func_148901_c());
        assertEquals(1, packet.func_148899_d());
        assertEquals("Chest", packet.func_148902_e());
        assertEquals(27, packet.func_148898_f());
        assertTrue(packet.func_148900_g());
    }

    private static PathPoint at(Path path, int x, float distance) {
        var point = new PathPoint(x, 0, 0);
        point.distanceToTarget = distance;
        return path.addPoint(point);
    }

    /** The open set hands out the closest point first. */
    @Test void thePathHeapHandsOutTheClosestPointFirst() {
        var path = new Path();
        assertTrue(path.isPathEmpty());
        var far = at(path, 1, 9.0F);
        var near = at(path, 2, 2.0F);
        var middle = at(path, 3, 5.0F);
        assertThrows(IllegalStateException.class, () -> path.addPoint(near));
        path.changeDistance(far, 1.0F);
        assertSame(far, path.dequeue());
        assertEquals(-1, far.index);
        assertSame(near, path.dequeue());
        assertFalse(path.isPathEmpty());
        assertSame(middle, path.dequeue());
        assertTrue(path.isPathEmpty());
        at(path, 4, 1.0F);
        path.clearPath();
        assertTrue(path.isPathEmpty());
    }
}
