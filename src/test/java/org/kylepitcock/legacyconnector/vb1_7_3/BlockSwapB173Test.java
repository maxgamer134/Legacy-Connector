package org.kylepitcock.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Beta block replacements: ModLoader mods replaced a block by clearing {@code Block.blocksList[id]} and constructing their own on that id, or by
 * storing a block there. Mods load before the bridge registers anything, so the block that holds the id then is the one that becomes the modern
 * block; the replaced one is left out. A block constructed on a taken id threw, as in Beta.
 */
class BlockSwapB173Test {
    private static final int ID = 251;

    static class ModBlock extends Block {
        ModBlock(int id) {
            super(id, Material.STONE);
            mcc$owner = new Object();
        }
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        VanillaB173.init();
    }

    @AfterEach
    void freeTheId() {
        Block.BLOCKS[ID] = null;
    }

    @Test
    void aBlockConstructedOnAClearedIdRegistersInsteadOfTheBlockItReplaced() {
        ModBlock original = new ModBlock(ID);
        assertTrue(BridgeB173.holdsItsId(original));
        Block.BLOCKS[ID] = null; // the other mod clears the id
        ModBlock replacement = new ModBlock(ID);
        assertFalse(BridgeB173.holdsItsId(original));
        assertTrue(BridgeB173.holdsItsId(replacement));
    }

    @Test
    void aBlockStoredIntoTheTableRegistersInsteadOfTheBlockItReplaced() {
        ModBlock original = new ModBlock(ID);
        Block.BLOCKS[ID] = null;
        ModBlock replacement = new ModBlock(ID);
        Block.BLOCKS[ID] = original; // stored back by hand: the table decides
        assertTrue(BridgeB173.holdsItsId(original));
        assertFalse(BridgeB173.holdsItsId(replacement));
    }

    @Test
    void aBlockConstructedOnATakenIdThrowsAsInBeta() {
        new ModBlock(ID);
        assertThrows(IllegalArgumentException.class, () -> new ModBlock(ID));
    }
}
