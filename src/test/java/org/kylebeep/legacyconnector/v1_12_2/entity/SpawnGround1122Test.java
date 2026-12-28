package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import testmod1122.HostHooks1122;

/** {@code Block.canEntitySpawn}: a 1.12.2 mod's ground may refuse the mob that is about to spawn on it. */
class SpawnGround1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockState hosted(Block legacy, String name) {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("spawnground", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    @Test
    void onlyABlockThatSaysSoRefuses() {
        assertTrue(ForgeEvents1122.refusesSpawn(hosted(new HostHooks1122.SleepingBag(), "bag"), null));
        assertFalse(ForgeEvents1122.refusesSpawn(hosted(new Block(Material.ROCK), "rock"), null));
        assertFalse(ForgeEvents1122.refusesSpawn(Blocks.STONE.defaultBlockState(), null));
    }

    @Test
    void someKindsNeverAskedTheGround() {
        assertTrue(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.monster.zombie.Zombie.class));
        assertTrue(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.monster.Slime.class));
        assertTrue(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.monster.Guardian.class));
        assertFalse(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.monster.zombie.ZombifiedPiglin.class));
        assertFalse(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.monster.MagmaCube.class));
        assertFalse(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.animal.squid.Squid.class));
        assertFalse(ForgeEvents1122.asksTheGround(net.minecraft.world.entity.animal.feline.Ocelot.class));
    }

    /** Lying down asks what keeps the sleeper asleep: a hammock allows the day, and may refuse the night. */
    @Test
    void theModsSayWhenItIsTimeToSleep() {
        var hammocks = new Hammocks();
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(hammocks);
        try {
            for (var answer : legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.values()) {
                hammocks.answer = answer;
                assertEquals(switch (answer) {
                    case ALLOW -> true;
                    case DENY -> false;
                    default -> null;
                }, ForgeEvents1122.sleepingTime(null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 2, 3)));
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(hammocks);
        }
    }

    public static class Hammocks {
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result answer;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void time(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent e) {
            e.setResult(answer);
        }
    }
}
