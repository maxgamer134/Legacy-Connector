package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code CheckSpawn} about a mob a spawner made where the game refuses one: only ALLOW puts it there, and the event names the spawner. */
class SpawnerQuestion1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    public static final class Mod {
        Event.Result answer = Event.Result.DEFAULT;
        MobSpawnerBaseLogic spawner;
        int asked;

        @SubscribeEvent
        public void check(LivingSpawnEvent.CheckSpawn e) {
            asked++;
            spawner = e.getSpawner();
            e.setResult(answer);
        }
    }

    @Test
    void theAnswerDecides() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()));
        var spawner = new SpawnerBlockEntity(new net.minecraft.core.BlockPos(1, 2, 3), Blocks.SPAWNER.defaultBlockState()).getSpawner();
        assertEquals(false, ForgeEvents1122.SPAWNER.listens());
        var mod = new Mod();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            assertEquals(true, ForgeEvents1122.SPAWNER.listens());
            for (Event.Result answer : Event.Result.values()) {
                mod.answer = answer;
                assertEquals(answer == Event.Result.ALLOW, ForgeEvents1122.SPAWNER.allows(pig, null, spawner), answer.name());
            }
            assertEquals(Event.Result.values().length, mod.asked);
            assertSame(Spawners1122.logic(spawner), mod.spawner);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
