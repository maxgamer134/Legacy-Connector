package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.kylebeep.legacyconnector.v1_16_5.world.Levels1165;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16 members of the worldgen tail that need no level: a column box, a spawner entry's tag write, the saved dragon fight. */
class WorldgenTail1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void columnBoxSpansYOneTo512() {
        BoundingBox box = Misc1165.columnBox(16, 32, 31, 47);
        assertEquals(new BoundingBox(16, 1, 32, 31, 512, 47), box);
    }

    @Test
    void spawnTagWriteReplacesTheHeldTagsContents() {
        SpawnData data = new SpawnData();
        CompoundTag held = data.entityToSpawn();
        held.putString("id", "minecraft:pig");
        held.putInt("Old", 1);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:zombie");
        Misc1165.setSpawnTag(data, tag);
        assertSame(held, data.entityToSpawn());
        assertEquals("minecraft:zombie", data.entityToSpawn().getStringOr("id", ""));
        assertFalse(data.entityToSpawn().contains("Old"));
    }

    @Test
    void savedDragonFightBecomesFightData() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("DragonKilled", false);
        tag.putBoolean("PreviouslyKilled", true);
        CompoundTag portal = new CompoundTag();
        portal.putInt("X", 0);
        portal.putInt("Y", 64);
        portal.putInt("Z", 0);
        tag.put("ExitPortalLocation", portal);
        var data = Levels1165.dragonFightData(tag);
        assertFalse(data.dragonKilled());
        assertTrue(data.previouslyKilled());
        assertEquals(64, data.exitPortalLocation().orElseThrow().getY());
        // no DragonKilled: a world from before the fight was saved reads as killed (as 1.16 did)
        assertTrue(Levels1165.dragonFightData(new CompoundTag()).dragonKilled());
    }
}
