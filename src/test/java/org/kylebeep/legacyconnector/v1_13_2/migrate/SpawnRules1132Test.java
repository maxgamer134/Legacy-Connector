package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The light and ground rules a 1.13 mob brought with its class. */
class SpawnRules1132Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(new BlockPos(0, 63, 0), Blocks.GRASS_BLOCK.defaultBlockState())).withWorldData().withServer();
    }

    /** The level's answers about light, which a level of blocks alone has none for. */
    private static LevelAccessor lit(BlocksLevel level, int light) {
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "getBrightness", "getRawBrightness", "getMaxLocalRawBrightness": return light;
                case "getPathfindingCostFromLightLevels": return light / 15.0F - 0.5F;
                case "getDifficulty": return net.minecraft.world.Difficulty.NORMAL;
                default:
                    try {
                        return m.invoke(level, a);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
            }
        });
    }

    private static int spawned(Mob mob, LevelAccessor level) {
        mob.setPos(0.5, 64, 0.5);
        int n = 0;
        for (int i = 0; i < 200; i++) if (SpawnRules1132.canSpawn(mob, level, false)) n++;
        return n;
    }

    public static class Own extends Zombie {
        public Own(Level level) {
            super(EntityType.ZOMBIE, level);
        }

        public boolean func_70814_o() {
            return true;
        }
    }

    public static class Never extends Zombie {
        public Never(Level level) {
            super(EntityType.ZOMBIE, level);
        }

        public boolean func_205020_a(LevelAccessor level, boolean spawner) {
            return spawner;
        }
    }

    @Test
    void aMonsterWantsTheDark() throws Exception {
        BlocksLevel level = level();
        Monster zombie = new Zombie(EntityType.ZOMBIE, level);
        assertEquals(0, spawned(zombie, lit(level, 15)));
        assertEquals(200, spawned(zombie, lit(level, 0)));
        int some = spawned(zombie, lit(level, 4));   // at most a random number below 8: half of them, some fewer for the sky
        assertTrue(some > 50 && some < 130, "spawned " + some);
    }

    @Test
    void anAnimalWantsLightAndGrass() throws Exception {
        BlocksLevel level = level();
        Cow cow = new Cow(EntityType.COW, level);
        assertEquals(200, spawned(cow, lit(level, 15)));
        assertEquals(0, spawned(cow, lit(level, 8)));
        level.put(new BlockPos(0, 63, 0), Blocks.STONE.defaultBlockState());
        assertEquals(0, spawned(cow, lit(level, 15)));
    }

    @Test
    void theModsOwnRuleComesFirst() throws Exception {
        BlocksLevel level = level();
        assertEquals(0, spawned(new Never(level), lit(level, 0)));
        assertTrue(SpawnRules1132.canSpawn(new Never(level), lit(level, 15), true));
        Own own = new Own(level);
        assertTrue(SpawnRules1132.dark(own));
        assertFalse(SpawnRules1132.dark(own) && spawned(new Zombie(EntityType.ZOMBIE, level), lit(level, 15)) > 0);
    }

    @Test
    void lureLevelsAreTicks() {
        assertEquals(0, org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.lureTicks(0));
        assertEquals(300, org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.lureTicks(3));
    }

    @Test
    void aFarMobGoes() {
        assertTrue(Entity1132.farAway(null) > 128.0 * 128.0);
        assertEquals(LightLayer.SKY, LightLayer.values()[0]);
    }
}
