package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

/** The block entities of the chunk packet being read reach a 1.16 mod's own replaceWithPacketData of the same chunk (LevelChunks1165). */
class PacketBlockEntities1165Test {
    /** The packet's consumer: hands every block entity of the packet to the output, as ClientboundLevelChunkPacketData's does. */
    private static Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> packet(String name) {
        return output -> output.accept(new BlockPos(1, 64, 2), null, tag(name));
    }

    private static CompoundTag tag(String name) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        return t;
    }

    private static List<String> read(ChunkPos pos) {
        List<String> seen = new ArrayList<>();
        LevelChunks1165.packetBlockEntities(pos).accept((p, type, t) -> seen.add(t.getStringOr("name", "") + "@" + p.getX()));
        return seen;
    }

    @Test
    void theSameChunkGetsThePacketsBlockEntitiesAnotherChunkOrNoPacketNone() {
        assertEquals(List.of(), read(new ChunkPos(3, 4)), "no packet being read: the caller adds them, as 1.16");
        Object outer = LevelChunks1165.enterPacket(3, 4, packet("chest"));
        try {
            assertEquals(List.of("chest@1"), read(new ChunkPos(3, 4)));
            assertEquals(List.of(), read(new ChunkPos(5, 4)), "another chunk's data is not this packet's");
            Object inner = LevelChunks1165.enterPacket(5, 4, packet("sign"));
            try {
                assertEquals(List.of("sign@1"), read(new ChunkPos(5, 4)));
            } finally {
                LevelChunks1165.leavePacket(inner);
            }
            assertEquals(List.of("chest@1"), read(new ChunkPos(3, 4)), "the outer packet again after the inner one");
        } finally {
            LevelChunks1165.leavePacket(outer);
        }
        assertEquals(List.of(), read(new ChunkPos(3, 4)));
    }
}
