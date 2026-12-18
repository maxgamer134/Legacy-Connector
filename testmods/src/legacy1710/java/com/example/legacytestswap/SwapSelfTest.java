package com.example.legacytestswap;

import com.example.legacytest.LegacyTestMod;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import org.apache.logging.log4j.Logger;

/** Checks, in a live server, that the swapped-in block runs in the original's place. */
final class SwapSelfTest {
    private static int passed;
    private static int failed;

    private static void check(Logger log, String name, boolean ok, Object detail) {
        if (ok) passed++;
        else failed++;
        log.info("LegacyTestSwap " + (ok ? "PASS " : "FAIL ") + name + " (" + detail + ")");
    }

    static void run(Logger log) {
        try {
            Block ext = LegacyTestSwap.extended;
            check(log, "name answers the replacement", Block.getBlockFromName("LegacyTest:machine") == ext, Block.getBlockFromName("LegacyTest:machine"));
            check(log, "id answers the replacement", Block.getBlockById(LegacyTestSwap.id) == ext, Block.getBlockById(LegacyTestSwap.id));
            check(log, "replacement keeps the id", Block.getIdFromBlock(ext) == LegacyTestSwap.id, Block.getIdFromBlock(ext));
            Item item = Item.getItemFromBlock(ext);
            check(log, "item of the replacement", item instanceof ItemBlock && item == Item.getItemFromBlock(LegacyTestSwap.original), item);
            check(log, "item block places the replacement", item instanceof ItemBlock && Block.getBlockFromItem(item) == ext, Block.getBlockFromItem(item));
            World world = MinecraftServer.getServer().worldServerForDimension(0);
            int x = 4, y = 200, z = 4;
            world.setBlock(x, y, z, LegacyTestMod.machine);
            check(log, "world holds the replacement", world.getBlock(x, y, z) == ext, world.getBlock(x, y, z));
            Object te = world.getTileEntity(x, y, z);
            check(log, "replacement's tile entity", te instanceof TileEntityCounterExtended, te);
            world.setBlockToAir(x, y, z);
            // a block placed through the original object (code that kept it from before the swap) is the replacement too
            world.setBlock(x, y, z, LegacyTestSwap.original);
            check(log, "original object places the replacement", world.getBlock(x, y, z) == ext, world.getBlock(x, y, z));
            check(log, "replacement's hardness", world.getBlock(x, y, z).getBlockHardness(world, x, y, z) == 7.0F, world.getBlock(x, y, z).getBlockHardness(world, x, y, z));
            world.setBlockToAir(x, y, z);
        } catch (Throwable t) {
            failed++;
            log.error("LegacyTestSwap self test crashed", t);
        }
        log.info("LegacyTestSwap SUMMARY: " + passed + " passed, " + failed + " failed");
    }
}
