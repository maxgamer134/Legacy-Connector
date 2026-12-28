package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.UUID;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Positions written and read the 1.15 way, and the small data members beside them. */
class LevelMembers1152Test {
    @Test
    void positionsGoThereAndBack() {
        BlockPos pos = new BlockPos(-3, 70, 12);
        Tag tag = (Tag) LevelMembers1152.serialize(pos, NbtOps.INSTANCE);
        assertEquals(pos, LevelMembers1152.blockPos(new Dynamic<>(NbtOps.INSTANCE, tag)));
        assertEquals(BlockPos.ZERO, LevelMembers1152.blockPos(new Dynamic<>(NbtOps.INSTANCE, new CompoundTag())));
        GlobalPos global = GlobalPos.of(Level.NETHER, pos);
        Object json = LevelMembers1152.serialize(global, JsonOps.INSTANCE);
        assertEquals("{\"dimension\":\"minecraft:the_nether\",\"pos\":[-3,70,12]}", json.toString());
        assertEquals(global, LevelMembers1152.globalPos(new Dynamic<>(JsonOps.INSTANCE, (com.google.gson.JsonElement) json)));
        assertThrows(IllegalArgumentException.class, () -> LevelMembers1152.globalPos(new Dynamic<>(NbtOps.INSTANCE, new CompoundTag())));
    }

    @Test
    void idsAndPlants() {
        CompoundTag tag = new CompoundTag();
        org.kylebeep.legacyconnector.core.OldNbt.putUuid(tag, "Owner", new UUID(1, 2));
        tag.putLong("OwnerMost", 1);
        tag.putLong("OwnerLeast", 2);
        LevelMembers1152.removeUuid(tag, "Owner");
        assertTrue(tag.isEmpty());
        assertEquals("Crop", LevelMembers1152.plantName(PlantType.CROP));
        assertEquals("Plains", LevelMembers1152.plantName(PlantType.PLAINS));
    }
}
