package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/** Ordinary entities a mod makes with a null world, places and then spawns: 1.7.10 put them where the mod had placed them. */
class SpawnedFromNoWorld1710Test {
    private final Map<Object, Object> before = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> types() throws ReflectiveOperationException {
        var field = LegacyHosts.class.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    /** The layer's own types are registered when the game starts; here types of the game with the same makings stand in. */
    @BeforeEach
    void hosts() throws ReflectiveOperationException {
        before.putAll(types());
        types().putAll(Map.of(LegacyHosts.Kind.ENTITY, EntityType.MARKER, LegacyHosts.Kind.ITEM, EntityType.ITEM, LegacyHosts.Kind.PROJECTILE, EntityType.SNOWBALL,
                LegacyHosts.Kind.MOB, EntityType.COW, LegacyHosts.Kind.MONSTER, EntityType.ZOMBIE));
    }

    @AfterEach
    void asBefore() throws ReflectiveOperationException {
        types().clear();
        types().putAll(before);
    }

    public static class Coin extends EntityItem {
        public Coin(World world) {
            super(world);
        }
    }

    public static class Stone extends EntityThrowable {
        public Stone(World world) {
            super(world);
        }

        @Override
        public void onImpact(MovingObjectPosition hit) {}
    }

    public static class Goat extends EntityAnimal {
        public Goat(World world) {
            super(world);
        }

        @Override
        public EntityAgeable createChild(EntityAgeable other) {
            return null;
        }
    }

    public static class Ghoul extends EntityMob {
        public Ghoul(World world) {
            super(world);
        }
    }

    private static void spawned(Entity entity) throws Exception {
        entity.setSize(0.75F, 1.25F);
        entity.setLocationAndAngles(40.5, 70, -8.5, 90, 10);
        double y = Entity.mcc$get$posY(entity);
        assertEquals(70 + entity.yOffset, y, 1.0E-9, "the box stands at 70");
        assertEquals(y, Entity.mcc$get$prevPosY(entity));
        assertEquals(y, Entity.mcc$get$lastTickPosY(entity));
        Entity.mcc$set$motionX(entity, 0.5);
        Entity.mcc$set$fire(entity, 60);
        var id = entity.getUniqueID();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var world = World.mcc$wrap(level);
        entity.setWorld(world);
        assertNull(entity.mcc$entity);
        assertTrue(world.spawnEntityInWorld(entity));
        var modern = entity.mcc$entity;
        assertEquals(List.of(modern), level.added);
        assertEquals(40.5, modern.getX());
        assertEquals(-8.5, modern.getZ());
        assertEquals(y, Entity.mcc$get$posY(entity), 1.0E-9);
        assertEquals(70, modern.getY(), 1.0E-6);
        assertEquals(90, modern.getYRot());
        assertEquals(10, modern.getXRot());
        assertEquals(0.5, modern.getDeltaMovement().x);
        assertEquals(60, modern.getRemainingFireTicks());
        assertEquals(id, modern.getUUID());
        assertEquals(0.75F, modern.getBbWidth());
        assertEquals(1.25F, modern.getBbHeight());
    }

    @Test
    void aPlainEntity() throws Exception {
        spawned(new OwnWorld1710.Crate(null));
    }

    @Test
    void anItem() throws Exception {
        spawned(new Coin(null));
    }

    @Test
    void aThrownThing() throws Exception {
        spawned(new Stone(null));
    }

    @Test
    void anAnimal() throws Exception {
        spawned(new Goat(null));
    }

    @Test
    void aMonster() throws Exception {
        spawned(new Ghoul(null));
    }
}
