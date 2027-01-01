package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** {@code EntityList.getEntityString} and the id an entity writes: the names of 1.7.10, null for what it did not register. */
class EntityNames1710Test {
    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    /** A mod's class that no mod registered. */
    private static class EntityTrainingDummy extends EntityLiving {
        EntityTrainingDummy() {
            super((World) null);
        }
    }

    private static Entity view(EntityType<?> type) {
        return EntityBridge.wrap(type.create(level));
    }

    @Test
    void theGamesEntitiesHaveTheirOldNames() {
        var names = Map.ofEntries(Map.entry(EntityType.ZOMBIFIED_PIGLIN, "PigZombie"), Map.entry(EntityType.OCELOT, "Ozelot"),
                Map.entry(EntityType.SQUID, "Squid"), Map.entry(EntityType.HORSE, "EntityHorse"), Map.entry(EntityType.BOAT, "Boat"),
                Map.entry(EntityType.TNT, "PrimedTnt"), Map.entry(EntityType.POTION, "ThrownPotion"), Map.entry(EntityType.FIREBALL, "Fireball"),
                Map.entry(EntityType.WITHER_SKULL, "WitherSkull"), Map.entry(EntityType.SPAWNER_MINECART, "MinecartSpawner"), Map.entry(EntityType.COMMAND_BLOCK_MINECART, "MinecartCommandBlock"),
                Map.entry(EntityType.IRON_GOLEM, "VillagerGolem"), Map.entry(EntityType.MINECART, "MinecartRideable"));
        names.forEach((type, name) -> {
            var view = view(type);
            assertEquals(name, EntityList.getEntityString(view), type.toString());
            assertEquals(name, view.getEntityString(), type.toString());
        });
    }

    @Test
    void whatNobodyRegisteredHasNoName() {
        assertNull(EntityList.getEntityString(view(EntityType.LIGHTNING_BOLT)));
        assertNull(EntityList.getEntityString(view(EntityType.EGG)));
        var own = new EntityTrainingDummy();
        assertNull(EntityList.getEntityString(own));
        assertNull(own.getEntityString());
        assertFalse(own.writeToNBTOptional(new NBTTagCompound()));
    }

    /** What a mod catches a mob with: the tag has the old name, and the mob's type is found by it. */
    @Test
    void aCaughtMobIsSavedByItsOldName() {
        var pigman = view(EntityType.ZOMBIFIED_PIGLIN);
        var tag = new NBTTagCompound();
        assertTrue(pigman.writeToNBTOptional(tag));
        assertEquals("PigZombie", tag.getString("id"));
        tag = new NBTTagCompound();
        assertTrue(pigman.writeMountToNBT(tag));
        assertEquals("PigZombie", tag.getString("id"));
        assertSame(EntityType.ZOMBIFIED_PIGLIN, MobSpawnerBaseLogic.typeFor(tag.getString("id")));
        assertSame(EntityType.ZOMBIFIED_PIGLIN, EntityList.createEntityFromNBT(tag, World.mcc$wrap(level)).mcc$entity.getType());
        tag.setString("id", "minecraft:zombified_piglin"); // as worlds of today have it
        assertSame(EntityType.ZOMBIFIED_PIGLIN, EntityList.createEntityFromNBT(tag, World.mcc$wrap(level)).mcc$entity.getType());
    }
}
