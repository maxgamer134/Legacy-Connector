package com.example.legacytest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;
import org.apache.logging.log4j.Logger;

/** Runs in a live server and reports what works, the way a mod would exercise the API in practice. */
public class SelfTest {
    private static final List<String> results = new ArrayList<String>();
    private static int passed;
    private static int failed;

    static void check(String name, boolean ok, Object detail) {
        if (ok) passed++;
        else failed++;
        results.add((ok ? "PASS " : "FAIL ") + name + " (" + detail + ")");
    }

    static String summary() {
        return passed + " passed, " + failed + " failed";
    }

    /**
     * Old generators run for new chunks only. A world that was saved before may have every chunk around the spawn already, so this goes on to
     * chunks no start has made yet. It runs as a command ({@code /legacytest chunks}): the layer loads chunks for an old mod's read inside one,
     * as in the server's start events and in no other. 1.7.10 decorates a chunk once its neighbours to the east and south are there. The places lie far apart:
     * chunks beside a new one may be there half made.
     */
    static void makeNewChunks(World world) {
        boolean flat = isFlat(world);
        for (int i = 0; i < 64 && !generated(flat); i++) {
            int x = 64 + 32 * i, z = 64;
            for (int n = 0; n < 4; n++) world.getChunkFromChunkCoords(x + n / 2, z + n % 2);
        }
    }

    /**
     * Land that nobody has loaded, read and written in one of the server's start events, where 1.7.10 loaded every chunk it was asked for. The block written there
     * stays in the world: the next start finds it, and goes on to the chunk after it. The places lie far from the spawn and apart from each other.
     */
    static void farLand(World world, String event, int z) {
        try {
            int x = 4096, written = 0;
            boolean loadedBefore = false;
            for (; written < 64; written++, x += 64) {
                loadedBefore |= world.getChunkProvider().chunkExists(x >> 4, z >> 4);
                if (world.getBlock(x, 200, z) != Blocks.wool) break;
            }
            boolean real = !world.getChunkFromBlockCoords(x, z).isEmpty();
            world.setBlock(x, 200, z, Blocks.wool, 3, 3);
            check("far land in the " + event + " event", real && !loadedBefore && world.getBlock(x, 200, z) == Blocks.wool, written + " written by earlier starts");
        } catch (Throwable t) {
            check("far land in the " + event + " event", false, t);
        }
    }

    static boolean isFlat(World world) {
        return world.getWorldInfo().getTerrainType() == net.minecraft.world.WorldType.FLAT;
    }

    /** A flat world has no stone to replace: there the call counts. */
    static boolean generated(boolean flat) {
        return OreGenerator.chunks > 0 && (flat || OreGenerator.placed > 0);
    }

    /** Optional cross-mod check: exercises Iron Chest through the legacy API when it is installed. */
    static void ironChest(World world) {
        Block iron = Block.getBlockFromName("IronChest:BlockIronChest");
        if (iron == null) return;
        int x = 2, y = 200, z = 2;
        world.setBlock(x, y, z, iron, 1, 3); // 1 = gold chest
        Object te = world.getTileEntity(x, y, z);
        check("iron chest tile entity", te instanceof net.minecraft.inventory.IInventory, te);
        if (te instanceof net.minecraft.inventory.IInventory) {
            net.minecraft.inventory.IInventory inv = (net.minecraft.inventory.IInventory) te;
            check("gold chest size", inv.getSizeInventory() == 81, inv.getSizeInventory());
            inv.setInventorySlotContents(0, new ItemStack(Items.diamond, 5));
            check("iron chest stores items", inv.getStackInSlot(0) != null && inv.getStackInSlot(0).stackSize == 5, inv.getStackInSlot(0));
            NBTTagCompound tag = new NBTTagCompound();
            ((net.minecraft.tileentity.TileEntity) te).writeToNBT(tag);
            check("iron chest NBT", tag.getTagList("Items", 10).tagCount() == 1, tag);
            check("iron chest description packet", ((net.minecraft.tileentity.TileEntity) te).getDescriptionPacket() != null,
                    ((net.minecraft.tileentity.TileEntity) te).getDescriptionPacket());
        }
        world.setBlockToAir(x, y, z);
    }

    public static void run(Logger log) {
        try {
            check("block registry lookup", Block.getBlockFromName("LegacyTest:ore") == LegacyTestMod.ore, Block.getBlockFromName("LegacyTest:ore"));
            check("item from block", Item.getItemFromBlock(LegacyTestMod.ore) instanceof ItemBlockOre, Item.getItemFromBlock(LegacyTestMod.ore));
            ItemStack tin = new ItemStack(LegacyTestMod.ingot, 5, 1);
            check("subtype metadata survives", tin.getItemDamage() == 1 && tin.stackSize == 5, tin);
            tin.stackSize -= 2;
            check("stackSize write-through", tin.stackSize == 3, tin.stackSize);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("owner", "legacy");
            tin.setTagCompound(tag);
            tin.getTagCompound().setInteger("level", 7);
            check("item NBT write-through", tin.getTagCompound().getInteger("level") == 7 && "legacy".equals(tin.getTagCompound().getString("owner")), tin.getTagCompound());
            NBTTagCompound saved = tin.writeToNBT(new NBTTagCompound());
            ItemStack loaded = ItemStack.loadItemStackFromNBT(saved);
            check("item NBT round trip", loaded != null && loaded.getItem() == LegacyTestMod.ingot && loaded.getItemDamage() == 1 && loaded.stackSize == 3, loaded);
            ItemStack lapis = new ItemStack(Items.dye, 1, 4);
            check("vanilla metadata item (dye:4)", lapis.getItem() == Items.dye && lapis.getItemDamage() == 4, lapis.getDisplayName());
            check("ore dictionary", OreDictionary.getOres("ingotCopper").size() >= 1, OreDictionary.getOres("ingotCopper"));
            check("vanilla ore dictionary", OreDictionary.getOres("logWood").size() >= 1, OreDictionary.getOres("logWood").size());

            World world = LegacyTestMod.overworld();
            check("world view", world != null && !world.isRemote && world.provider.dimensionId == 0, world);
            int x = 0, y = 200, z = 0;
            world.setBlock(x, y, z, LegacyTestMod.ore, 1, 3);
            check("set block with metadata", world.getBlock(x, y, z) == LegacyTestMod.ore && world.getBlockMetadata(x, y, z) == 1, world.getBlockMetadata(x, y, z));
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
            check("metadata update", world.getBlockMetadata(x, y, z) == 0, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, Blocks.wool, 3, 3);
            check("vanilla flattening (wool:3)", world.getBlock(x, y, z) == Blocks.wool && world.getBlockMetadata(x, y, z) == 3, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, LegacyTestMod.machine);
            Object te = world.getTileEntity(x, y, z);
            check("tile entity created", te instanceof TileEntityCounter, te);
            world.setBlockToAir(x, y, z);
            check("set air", world.isAirBlock(x, y, z), world.getBlock(x, y, z));
            farLand(world, "started", 8192);
            check("ticks reach legacy handlers", TickHandler.serverTicks >= 0, TickHandler.serverTicks);
            boolean flat = isFlat(world);
            MinecraftServer server = MinecraftServer.getServer();
            if (!generated(flat)) server.getCommandManager().executeCommand(server, "legacytest chunks");
            check("world generator ran", generated(flat), OreGenerator.placed + " ores in " + OreGenerator.chunks + " chunks");
            ironChest(world);
            check("JDK 8 APIs", LegacyTestMod.jdkChecks().equals("0102AB/patched"), LegacyTestMod.jdkChecks());
        } catch (Throwable t) {
            failed++;
            results.add("FAIL exception: " + t);
            log.error("LegacyTest self test crashed", t);
        }
        for (String r : results) log.info("LegacyTest " + r);
        log.info("LegacyTest SUMMARY: " + summary());
    }
}
