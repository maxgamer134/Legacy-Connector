package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCaveSpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A mod makes a mob of the game and calls {@code onSpawnWithEgg(null)} (1.5.2: {@code initCreature()}) before it spawns it, as the game did: that is where the
 * mob gets its gear, its age, its colour and on 31 October its pumpkin. The modern mob's own setup does that now, once.
 */
class GameMobSetUp1710Test {
    /** Stands for any mob of the game and writes down how it was set up. */
    public static class Modern extends Zombie {
        List<MobSpawnType> setUp;

        public Modern() {
            super(null, null);
        }

        @Override
        public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data) {
            setUp.add(reason);
            return data;
        }
    }

    public static class Here extends World {
        LevelAccessor level;

        public Here() {
            super((LevelAccessor) null);
        }

        @Override
        public LevelAccessor mcc$level() {
            return level;
        }
    }

    private static World here;

    public static class AZombie extends EntityZombie {
        public AZombie() {
            super((World) null);
        }

        @Override
        public World mcc$world() {
            return here;
        }
    }

    public static class ASpider extends EntitySpider {
        public ASpider() {
            super((World) null);
        }

        @Override
        public World mcc$world() {
            return here;
        }
    }

    public static class ACaveSpider extends EntityCaveSpider {
        public ACaveSpider() {
            super((World) null);
        }

        @Override
        public World mcc$world() {
            return here;
        }
    }

    public static class ASheep extends EntitySheep {
        public ASheep() {
            super((World) null);
        }

        @Override
        public World mcc$world() {
            return here;
        }
    }

    @BeforeAll
    static void start() {
        GameForTests.boot();
    }

    private static List<MobSpawnType> of(Class<? extends EntityLiving> type, boolean older) throws ReflectiveOperationException {
        var at = new DifficultyInstance(Difficulty.NORMAL, 0L, 0L, 0.0F);
        Here world = Allocated.of(Here.class);
        world.level = (LevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(), new Class<?>[] {ServerLevelAccessor.class},
                (proxy, method, args) -> method.getReturnType() == DifficultyInstance.class ? at : null);
        here = world;
        Modern modern = Allocated.of(Modern.class);
        modern.setUp = new ArrayList<>();
        EntityLiving mob = Allocated.of(type);
        mob.mcc$entity = modern;
        if (older) mob.initCreature();
        else mob.onSpawnWithEgg(null);
        return modern.setUp;
    }

    @Test
    void itsOwnSetupRunsOnce() throws Exception {
        var once = List.of(MobSpawnType.MOB_SUMMONED);
        assertEquals(once, of(AZombie.class, false));
        assertEquals(once, of(ASpider.class, false));
        assertEquals(once, of(ASheep.class, false));
    }

    @Test
    void theOlderCallDoesTheSame() throws Exception {
        var once = List.of(MobSpawnType.MOB_SUMMONED);
        assertEquals(once, of(AZombie.class, true));
        assertEquals(once, of(ASpider.class, true));
        assertEquals(once, of(ASheep.class, true));
    }

    /** 1.7.10's cave spider brought no skeleton and had no effect: its setup does nothing. */
    @Test
    void aCaveSpiderIsLeftAsItIs() throws Exception {
        assertEquals(List.of(), of(ACaveSpider.class, false));
    }
}
