package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** 1.13 and 1.14 drew an entity without a renderer as its nearest superclass that has one. */
class ClassRenderers1144Test {
    static class Ghoul extends Husk {
        Ghoul(EntityType<? extends Husk> type, Level level) {
            super(type, level);
        }
    }

    static class GhoulKing extends Ghoul {
        GhoulKing(EntityType<? extends Husk> type, Level level) {
            super(type, level);
        }
    }

    abstract static class Shade extends Monster {
        Shade(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }
    }

    /** Only their types are left out of the line about entities that draw nothing: whether they have a renderer shows with the first entity. */
    @Test
    void theVersionsThatFindARendererByClass() {
        assertEquals(java.util.List.of("1.13.2", "1.14.4"),
                java.util.stream.Stream.of("1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.20.1", "").filter(ClassRenderers1144::byClass).toList());
    }

    @Test
    void theNearestSuperclassOfTheGame() {
        Map<Class<?>, String> game = Map.of(Zombie.class, "zombie", Husk.class, "husk");
        assertEquals("husk", ClassRenderers1144.nearestOfTheGame(GhoulKing.class, game::get));
        assertEquals("zombie", ClassRenderers1144.nearestOfTheGame(GhoulKing.class, Map.of(Zombie.class, "zombie")::get));
        assertNull(ClassRenderers1144.nearestOfTheGame(Shade.class, game::get));
        assertNull(ClassRenderers1144.nearestOfTheGame(Mob.class, Map.of(Entity.class, "box")::get));
    }

    /** Pets Mod 1.13.2 puts renderers into the dispatcher's map by class, with no dispatcher state needed. */
    @Test
    void aRendererPutIntoTheOldMapIsKeptByItsClass() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var dispatcher = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.entity.EntityRenderDispatcher.class);
        var first = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.entity.NoopRenderer.class);
        var second = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.entity.NoopRenderer.class);
        var map = org.kylebeep.legacyconnector.v1_16_5.client.EntityRenderers1165.ofDispatcher(dispatcher);
        assertNull(map.put(GhoulKing.class, first));
        assertSame(first, map.get(GhoulKing.class));
        assertSame(first, map.put(GhoulKing.class, second));
        assertSame(second, org.kylebeep.legacyconnector.v1_16_5.client.EntityRenderers1165.ofDispatcher(dispatcher).get(GhoulKing.class));
        assertNull(ClassRenderers1144.given(Ghoul.class));
    }

    @Test
    void onlyTheVersionsThatLookedByClass() {
        assertTrue(ClassRenderers1144.byClass("1.13.2"));
        assertTrue(ClassRenderers1144.byClass("1.14.4"));
        for (String v : new String[] {"1.15.2", "1.16.5", "1.20.1", ""}) assertFalse(ClassRenderers1144.byClass(v), v);
    }
}
