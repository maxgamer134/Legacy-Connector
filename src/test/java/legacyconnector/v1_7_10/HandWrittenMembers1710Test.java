package legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.command.server.CommandTestForBlock;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.CryptManager;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Members the copy survey found stubbed for 1.7.10 and older mods and that were written by hand (the ones that run without a world). */
class HandWrittenMembers1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aTagMayHoldMoreThanWasAskedFor() {
        NBTTagCompound wanted = new NBTTagCompound(), actual = new NBTTagCompound(), inner = new NBTTagCompound(), innerActual = new NBTTagCompound();
        inner.setInteger("x", 1);
        innerActual.setInteger("x", 1);
        innerActual.setInteger("y", 2);
        wanted.setTag("in", inner);
        actual.setTag("in", innerActual);
        actual.setString("name", "chest");
        assertTrue(new CommandTestForBlock().func_147181_a(wanted, actual));
        assertFalse(new CommandTestForBlock().func_147181_a(actual, wanted), "but not less");
        assertTrue(new CommandTestForBlock().func_147181_a(null, actual));
        assertFalse(new CommandTestForBlock().func_147181_a(wanted, null));
        actual.setString("in", "text");
        assertFalse(new CommandTestForBlock().func_147181_a(wanted, actual), "another kind of tag");
    }

    /** Silk Touch on a lit block gives the unlit one; the lit forms have no item. */
    @Test
    void litBlocksStackAsTheUnlitOnes() {
        assertTrue(Item.getItemFromBlock(Blocks.lit_redstone_ore) == null && Item.getItemFromBlock(Blocks.lit_redstone_lamp) == null);
        org.junit.jupiter.api.Assertions.assertSame(Item.getItemFromBlock(Blocks.redstone_ore), Blocks.lit_redstone_ore.mcc$createStackedBlock(0).getItem());
        org.junit.jupiter.api.Assertions.assertSame(Item.getItemFromBlock(Blocks.redstone_lamp), Blocks.lit_redstone_lamp.mcc$createStackedBlock(0).getItem());
    }

    @Test
    void pumpkinsAndSkullsGoOnTheHead() {
        assertTrue(Items.skull.isValidArmor(null, 0, null));
        assertTrue(Item.getItemFromBlock(Blocks.pumpkin).isValidArmor(null, 0, null));
        assertFalse(Items.skull.isValidArmor(null, 1, null));
        assertFalse(Items.paper.isValidArmor(null, 0, null));
        assertTrue(Items.iron_helmet.isValidArmor(null, 0, null));
        assertFalse(Items.iron_helmet.isValidArmor(null, 3, null));
    }

    @Test
    void theHandshakeKeysGoThereAndBack() {
        var pair = CryptManager.createNewKeyPair();
        var secret = CryptManager.createNewSharedKey();
        assertEquals(secret, CryptManager.decryptSharedKey(pair.getPrivate(), CryptManager.encryptData(pair.getPublic(), secret.getEncoded())));
    }

    @Test
    void aRegionKnowsWhichChunksItsTableNames(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("r.0.0.mca");
        try (RandomAccessFile raw = new RandomAccessFile(file.toFile(), "rw")) {
            raw.setLength(3 * 4096);
            raw.seek(4 * (5 + 2 * 32));
            raw.writeInt(2 << 8 | 1);
        }
        RegionFile region = new RegionFile(file.toFile());
        try {
            assertTrue(region.isChunkSaved(5, 2));
            assertFalse(region.isChunkSaved(6, 2));
            assertFalse(region.isChunkSaved(40, 2), "outside the region");
        } finally {
            region.close();
        }
    }
}
