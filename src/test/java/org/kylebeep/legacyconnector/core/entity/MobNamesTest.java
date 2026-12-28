package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Mobs the old games never had, asked for their id and name by old mods: one of today's game and one of another mod. */
class MobNamesTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("mobnamestest", "storm_elemental");
    private static EntityType<Zoglin> foreign;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        var types = (MappedRegistry<EntityType<?>>) BuiltInRegistries.ENTITY_TYPE;
        wasFrozen = types.unregisteredIntrusiveHolders == null;
        types.unfreeze(); // frozen again below only if it was
        foreign = Registry.register(BuiltInRegistries.ENTITY_TYPE, ID, EntityType.Builder.<Zoglin>of(Zoglin::new, MobCategory.MONSTER).build("storm_elemental"));
    }

    private static boolean wasFrozen;

    @AfterAll
    static void freezeAgain() {
        var types = (MappedRegistry<EntityType<?>>) BuiltInRegistries.ENTITY_TYPE;
        if (!wasFrozen) return;
        if (types.unregisteredIntrusiveHolders != null) types.unregisteredIntrusiveHolders.clear();
        types.freeze();
    }

    private static final class Mob extends Zoglin {
        private final EntityType<?> kind;

        /** Made as a zoglin: only the game's own types have attributes in a unit test. */
        Mob(EntityType<? extends Zoglin> type, Level level) {
            super(EntityType.ZOGLIN, level);
            kind = type;
        }

        @Override
        public EntityType<?> getType() {
            return kind == null ? EntityType.ZOGLIN : kind; // null while the game's constructor runs
        }
    }

    private static Zoglin mob(EntityType<? extends Zoglin> type) throws ReflectiveOperationException {
        return new Mob(type, BlocksLevel.of(Map.of()).withWorldData());
    }

    private static final class View1122 extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        View1122(Zoglin modern) {
            super(modern);
        }
    }

    private static final class View1710 extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving {
        View1710(Zoglin modern) {
            super(modern);
        }
    }

    @Test
    void namesAndBack() {
        assertEquals("zoglin", MobNames.of(EntityType.ZOGLIN));
        assertEquals("mobnamestest.storm_elemental", MobNames.of(foreign));
        for (String name : new String[] {"mobnamestest.storm_elemental", "mobnamestest:storm_elemental", "storm_elemental"}) assertSame(foreign, MobNames.type(name), name);
        assertSame(EntityType.ZOGLIN, MobNames.type("zoglin"));
        for (String name : new String[] {null, "", "null", "Zombie", "a.b.c", "x:y"}) assertNull(MobNames.type(name), String.valueOf(name));
    }

    @Test
    void textKeys() {
        assertEquals("entity.minecraft.zoglin", MobNames.modernKey("entity.zoglin.name"));
        assertEquals("entity.mobnamestest.storm_elemental", MobNames.modernKey("entity.mobnamestest.storm_elemental.name"));
        for (String key : new String[] {null, "entity.null.name", "entity.name", "entity..name", "item.zoglin.name"}) assertNull(MobNames.modernKey(key), String.valueOf(key));
        assertEquals("Zoglin", legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("entity.zoglin.name"));
        assertEquals("Zoglin", legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("entity.zoglin.name"));
    }

    /** What a 1.12.2 mod keeps of a mob it caught: {@code getKey(entity)}, and the name by that key. */
    @Test
    void aCaughtMob1122() throws ReflectiveOperationException {
        var zoglin = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getKey(new View1122(mob(EntityType.ZOGLIN)));
        assertEquals("minecraft:zoglin", zoglin.toString());
        assertEquals("zoglin", legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getTranslationName(zoglin));
        var other = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getKey(new View1122(mob(foreign)));
        assertEquals(ID.toString(), other.toString());
        assertEquals("mobnamestest.storm_elemental", legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getTranslationName(other));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.isRegistered(other));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class
                .isAssignableFrom(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getClass(other)));
        var nothing = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("mobnamestest:nothing");
        assertNull(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getTranslationName(nothing));
        assertNull(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getClass(nothing));
    }

    @Test
    void aCaughtMob1710() throws ReflectiveOperationException {
        assertEquals("zoglin", legacyconnector.v1_7_10.net.minecraft.entity.EntityList.getEntityString(new View1710(mob(EntityType.ZOGLIN))));
        String other = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.getEntityString(new View1710(mob(foreign)));
        assertEquals("mobnamestest.storm_elemental", other);
        assertSame(foreign, legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(other));
    }
}
