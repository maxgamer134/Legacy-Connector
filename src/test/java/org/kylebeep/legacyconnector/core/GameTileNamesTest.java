package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.DaylightDetectorBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/** Ids and saved contents of the game's block entities as old mods see them. */
class GameTileNamesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static BarrelBlockEntity barrel() {
        return new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
    }

    @Test
    void ids1122() {
        var barrel = TileViews1122.view(null, barrel());
        assertEquals("minecraft:barrel", barrel.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).getString("id"));
        assertNotNull(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.getKey(barrel.getClass()));
        var stand = new BrewingStandBlockEntity(BlockPos.ZERO, Blocks.BREWING_STAND.defaultBlockState());
        var view = assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBrewingStand.class, TileViews1122.view(null, stand));
        assertEquals(5, view.getSizeInventory());
        view.setField(1, 7);
        var saved = view.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        assertEquals("minecraft:brewing_stand", saved.getString("id"));
        var other = TileViews1122.view(null, new BrewingStandBlockEntity(BlockPos.ZERO, Blocks.BREWING_STAND.defaultBlockState()));
        other.readFromNBT(saved);
        assertEquals(7, ((legacyconnector.v1_12_2.net.minecraft.inventory.IInventory) other).getField(1));
    }

    @Test
    void contents1122() {
        var from = barrel();
        from.setItem(3, new ItemStack(Items.STICK, 5));
        var saved = TileViews1122.view(null, from).writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        assertEquals(1, saved.getTagList("Items", 10).tagCount());
    }

    @Test
    void ids1710() {
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        TileEntityBridge.viewOf(barrel()).writeToNBT(tag);
        assertEquals("minecraft:barrel", tag.getString("id"));
        assertTrue(tag.hasKey("Items", 9));
        TileEntityBridge.viewOf(new DaylightDetectorBlockEntity(BlockPos.ZERO, Blocks.DAYLIGHT_DETECTOR.defaultBlockState())).writeToNBT(tag);
        assertEquals("DLDetector", tag.getString("id"));
        var to = barrel();
        to.setItem(2, new ItemStack(Items.STICK));
        TileEntityBridge.viewOf(to).readFromNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
        assertEquals(1, to.getItem(2).getCount());
    }

    private static net.minecraft.world.level.block.entity.FurnaceBlockEntity furnace() {
        return new net.minecraft.world.level.block.entity.FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
    }

    @Test
    void namesReachTheBlockEntity() {
        var barrel = barrel();
        var old = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityLockableLoot) TileViews1122.view(null, barrel);
        old.setCustomName("Ores");
        assertEquals("Ores", barrel.getCustomName().getString());
        var older = (legacyconnector.v1_7_10.net.minecraft.inventory.IInventory) TileEntityBridge.viewOf(barrel);
        assertTrue(older.hasCustomInventoryName());
        assertEquals("Ores", older.getInventoryName());
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity) older).writeToNBT(tag);
        assertEquals("Ores", tag.getString("CustomName"), "what a 1.7.10 mod reads");
        assertEquals("Ores", old.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).getString("CustomName"), "what a 1.12.2 mod reads");
        var to = barrel();
        TileEntityBridge.viewOf(to).readFromNBT(tag);
        assertEquals("Ores", to.getCustomName().getString());
    }

    @Test
    void furnaceTimes1122() {
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setTag("Items", new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList());
        tag.setShort("BurnTime", (short) 90);
        tag.setShort("CookTime", (short) 40);
        tag.setShort("CookTimeTotal", (short) 200);
        tag.setString("CustomName", "Smelter");
        var furnace = furnace();
        furnace.setItem(2, new ItemStack(Items.STICK));
        var view = TileViews1122.view(null, furnace);
        view.readFromNBT(tag);
        var saved = furnace.saveWithoutMetadata(net.minecraft.core.RegistryAccess.EMPTY);
        assertEquals(90, saved.getShort("BurnTime"));
        assertEquals(40, saved.getShort("CookTime"));
        assertEquals(200, saved.getShort("CookTimeTotal"));
        assertTrue(furnace.getItem(2).isEmpty()); // 1.12.2 loaded into empty slots
        assertEquals("Smelter", furnace.getCustomName().getString());
        view.readFromNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        assertEquals(90, furnace.saveWithoutMetadata(net.minecraft.core.RegistryAccess.EMPTY).getShort("BurnTime"));
    }

    @Test
    void furnaceTimes1710() {
        new EnchantmentWorld().join();
        try {
            times1710();
        } finally {
            EnchantmentWorld.leave();
        }
    }

    private static void times1710() {
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        var level = org.kylebeep.legacyconnector.FurnaceLevel.create(); // a new input asks for its recipe and starts the cooking over
        var from = furnace();
        from.setLevel(level);
        from.setItem(0, new ItemStack(Items.IRON_ORE, 3));
        TileEntityBridge.viewOf(from).writeToNBT(tag);
        tag.setShort("BurnTime", (short) 90);
        tag.setShort("CookTime", (short) 40);
        tag.setString("CustomName", "Smelter");
        var furnace = furnace();
        furnace.setLevel(level);
        var view = TileEntityBridge.viewOf(furnace);
        view.readFromNBT(tag);
        assertTimes(furnace, 90, 40);
        assertEquals(3, furnace.getItem(0).getCount());
        assertEquals("Smelter", furnace.getCustomName().getString());
        // the game went on, the view kept its old numbers; the same data loaded again counts in full
        furnace.setItem(0, ItemStack.EMPTY);
        view.readFromNBT(tag);
        assertTimes(furnace, 90, 40);
        // a name alone
        var named = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        named.setString("CustomName", "Oven");
        view.readFromNBT(named);
        assertEquals("Oven", furnace.getCustomName().getString());
        assertTimes(furnace, 90, 40);
    }

    private static void assertTimes(net.minecraft.world.level.block.entity.FurnaceBlockEntity furnace, int burn, int cook) {
        var saved = furnace.saveWithoutMetadata(net.minecraft.core.RegistryAccess.EMPTY);
        assertEquals(burn, saved.getShort("BurnTime"));
        assertEquals(cook, saved.getShort("CookTime"));
    }

    /** Mods of 1.8 to 1.10.2 carry the ids 1.11 renamed. */
    @Test
    void idsBefore111() {
        for (String[] id : new String[][] {{"Chest", "chest"}, {"Trap", "dispenser"}, {"Cauldron", "brewing_stand"}, {"RecordPlayer", "jukebox"}}) {
            var type = org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.classOf(id[0]);
            assertNotNull(type, id[0]);
            assertEquals(org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.classOf("minecraft:" + id[1]), type);
        }
    }

    /** A stack an anvil named, with a colour: an old mod finds the bare text under {@code display}. */
    @Test
    void theNameOfAStackIsBareText() {
        var stack = new ItemStack(Items.STICK);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Wand").withStyle(net.minecraft.ChatFormatting.ITALIC));
        var older = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        assertEquals("Wand", older.getTagCompound().getCompoundTag("display").getString("Name"));
        var old = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack);
        assertEquals("Wand", old.getTagCompound().getCompoundTag("display").getString("Name"));
    }
}
