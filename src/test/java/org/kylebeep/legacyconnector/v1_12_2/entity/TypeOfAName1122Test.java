package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The type a mob's 1.12.2 name stands for, when that name is not the one its type has. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
class TypeOfAName1122Test {
    static class Tall extends SharedEntityNames1122Test.Thing { public Tall(World world) { super(world); } }
    static class Keeper extends SharedEntityNames1122Test.Thing { public Keeper(World world) { super(world); } }

    @BeforeAll
    static void game() {
        GameForTests.entities();
        if (BuiltInRegistries.ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static void named(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> cls, String mod, String path) {
        var entry = new EntityEntry(cls, path);
        entry.setRegistryName(mod, path);
        entry.trackingRange = 64;
        entry.updateFrequency = 3;
        ForgeRegistries.ENTITIES.register(entry);
        Hosts1122.register(entry);
        var type = Hosts1122.info(cls).type();
        assertNotNull(type);
        assertSame(type, EntityList.mcc$modernType(new ResourceLocation(mod, path)), mod + ":" + path);
    }

    /** 1.13 renamed the game's snowman; a mod's snowman kept its name. */
    @Test
    void aModsMobNamedLikeARenamedOne() {
        named(Tall.class, "typeofaname1122", "snowman");
    }

    @Test
    void aModsMobWhoseNameTheGameOfTodayWritesDifferently() {
        named(Keeper.class, "type-of-a-name1122", "hut/keeper");
    }

    @Test
    void theGamesOwnByBothNames() {
        assertSame(EntityType.SNOW_GOLEM, EntityList.mcc$modernType(new ResourceLocation("snowman")));
        assertSame(EntityType.ZOMBIE, EntityList.mcc$modernType(new ResourceLocation("zombie")));
        assertNull(EntityList.mcc$modernType(new ResourceLocation("typeofaname1122", "nobody")));
    }
}
