package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.world.WorldCarver1165;
import org.kylebeep.legacyconnector.v1_18_2.world.carver.Carvers1182;

/** Answers of 1.16.5 and 1.17.1 that held something of the layer's, or came from the wrong place. */
class RedAnswers1171Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void thePacketShowsTheModsTagOnly() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("own", 3);
        CompoundTag sent = tag.copy();
        sent.putInt("legacyconnector:packet_type", 9);
        var packet = new ClientboundBlockEntityDataPacket(BlockPos.ZERO, BlockEntityType.CHEST, sent);
        assertEquals(tag, BlockEntities1171.getTag(packet));
        assertEquals(9, BlockEntities1171.getType(packet));
        var plain = new ClientboundBlockEntityDataPacket(BlockPos.ZERO, BlockEntityType.CHEST, tag);
        assertSame(tag, BlockEntities1171.getTag(plain));
    }

    static class Shaft extends WorldCarver1165 {
        Shaft() {
            super(ProbabilityFeatureConfiguration.CODEC);
            replaceableBlocks = Set.of(Blocks.GLASS);
        }
    }

    @Test
    void aCarverOpensTheBlocksItNames() {
        assertTrue(Carvers1182.canReplaceBlock(new Shaft(), Blocks.GLASS.defaultBlockState()));
        assertFalse(Carvers1182.canReplaceBlock(new Shaft(), Blocks.STONE.defaultBlockState()));
    }

    @Test
    void nothingIsForcedForAModThatIsNotThere() {
        assertFalse(ForgeChunkManager.forceChunk(null, "nobody_has_this", BlockPos.ZERO, 0, 0, true, false));
    }
}
