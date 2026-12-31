package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderEntity;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderMooshroom;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPig;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityMooshroom;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 drew every entity by {@code RenderManager.entityRenderMap}: a renderer a mod puts there for one of the game's own is that entity's. */
class RendererMap1710Test {
    /** A mod's own: one of 1.7.10's registered again changes nothing. */
    private static final class Mods extends RenderEntity {}

    private final Render mine = new Mods();
    private RenderManager manager;

    @BeforeEach
    void manager() throws Exception {
        GameForTests.boot();
        manager = new RenderManager();
        classes().clear();
    }

    @AfterEach
    void forget() throws Exception {
        classes().clear();
    }

    /** The classes whose types the game draws by the map: other tests of this run change the one map of the game. */
    private static Set<?> classes() throws Exception {
        var f = VanillaOverrides1710.class.getDeclaredField("CLASSES");
        f.setAccessible(true);
        return (Set<?>) f.get(null);
    }

    private void drawsPigs(Render expected) {
        assertTrue(VanillaOverrides1710.known(EntityPig.class), "the game was told to ask the map");
        assertSame(expected, manager.mcc$replacement(EntityPig.class));
        assertSame(expected, manager.getEntityClassRenderObject(EntityPig.class));
        assertSame(expected, manager.entityRenderMap.get(EntityPig.class));
    }

    @Test
    void theMapHoldsTheGamesRenderers() {
        boolean zombie = false, player = false;
        int all = 0;
        for (Class<?> cls : manager.entityRenderMap.keySet()) {
            all++;
            zombie |= cls == EntityZombie.class;
            player |= cls == EntityPlayer.class;
        }
        assertTrue(zombie && player);
        assertTrue(all > 40, all + " renderers");
        assertNull(manager.registeredRenderer(EntityZombie.class), "none of them is a mod's");
        assertNull(manager.registeredRenderer(EntityPlayer.class));
        assertFalse(VanillaOverrides1710.known(EntityZombie.class), "going through the map replaces nothing");
    }

    @Test
    void aRendererPutForOneOfTheGamesReplacesIt() {
        Render before = manager.entityRenderMap.put(EntityPig.class, mine);
        assertNotNull(before, "1.7.10's map had one");
        assertNotSame(mine, before);
        drawsPigs(mine);
        manager.entityRenderMap.put(EntityPig.class, before);
        assertNull(manager.mcc$replacement(EntityPig.class), "the game's own was put back");
    }

    /** 1.7.10's map had a renderer for the mushroom cow, so one put for the cow was never found for it. */
    @Test
    void aSubclassWithARendererOfItsOwnKeepsIt() {
        manager.entityRenderMap.put(EntityCow.class, mine);
        assertInstanceOf(RenderMooshroom.class, manager.getEntityClassRenderObject(EntityMooshroom.class));
        assertNull(manager.mcc$replacement(EntityMooshroom.class));
        assertNull(manager.registeredRenderer(EntityMooshroom.class), "nothing was written down for it");
    }

    @Test
    void entitiesOfLaterGamesAreNotTheOldOnes() {
        assertTrue(VanillaOverrides1710.types(EntitySkeleton.class).contains(EntityType.WITHER_SKELETON));
        assertTrue(VanillaOverrides1710.types(EntityHorse.class).contains(EntityType.DONKEY));
        Set<EntityType<?>> all = new HashSet<>();
        for (Class<?> cls : manager.entityRenderMap.keySet()) all.addAll(VanillaOverrides1710.types(cls));
        assertTrue(all.contains(EntityType.ZOMBIE));
        for (var type : new EntityType<?>[] {EntityType.HUSK, EntityType.DROWNED, EntityType.STRAY, EntityType.BOGGED, EntityType.LLAMA, EntityType.TRADER_LLAMA,
                EntityType.CAMEL, EntityType.GLOW_SQUID, EntityType.SPECTRAL_ARROW, EntityType.TRIDENT, EntityType.GLOW_ITEM_FRAME, EntityType.DRAGON_FIREBALL,
                EntityType.WIND_CHARGE, EntityType.BREEZE_WIND_CHARGE, EntityType.CHEST_BOAT, EntityType.PLAYER}) {
            assertFalse(all.contains(type), type.toString());
        }
    }

    @Test
    void anEntrysNewValueCounts() {
        for (Map.Entry<Class<?>, Render> e : manager.entityRenderMap.entrySet()) if (e.getKey() == EntityPig.class) e.setValue(mine);
        drawsPigs(mine);
        assertNull(manager.mcc$replacement(EntityCow.class));
    }

    @Test
    void aRenderersWrapperPutOverAllOfThemCounts() {
        manager.entityRenderMap.replaceAll((cls, renderer) -> cls == EntityPig.class ? mine : renderer);
        drawsPigs(mine);
        assertFalse(VanillaOverrides1710.known(EntityCow.class));
        assertNull(manager.mcc$replacement(EntityCow.class));
    }

    @Test
    void theOtherWaysToChangeAnEntryCount() {
        var map = manager.entityRenderMap;
        assertNotSame(mine, map.replace(EntityPig.class, mine));
        drawsPigs(mine);
        Render other = new Mods();
        assertTrue(map.replace(EntityPig.class, mine, other));
        drawsPigs(other);
        assertSame(mine, map.compute(EntityPig.class, (cls, renderer) -> renderer == other ? mine : null));
        drawsPigs(mine);
        assertSame(other, map.computeIfPresent(EntityPig.class, (cls, renderer) -> other));
        drawsPigs(other);
        assertSame(mine, map.merge(EntityPig.class, mine, (before, added) -> added));
        drawsPigs(mine);
        map.putAll(Map.of(EntityPig.class, other));
        drawsPigs(other);
    }

    /** 1.7.10's map had one for the pig, so nothing is put. */
    @Test
    void puttingIfAbsentFindsTheGames() {
        Render games = manager.entityRenderMap.putIfAbsent(EntityPig.class, mine);
        assertInstanceOf(RenderPig.class, games);
        assertSame(games, manager.entityRenderMap.get(EntityPig.class));
        assertSame(games, manager.entityRenderMap.computeIfAbsent(EntityPig.class, cls -> mine));
        assertNull(manager.mcc$replacement(EntityPig.class));
        assertFalse(VanillaOverrides1710.known(EntityPig.class));
    }

    /** A mod takes the game's out, wraps it and puts its own in. */
    @Test
    void whatIsTakenOutIsGoneUntilSomethingIsPut() {
        var map = manager.entityRenderMap;
        int all = map.size();
        assertInstanceOf(RenderPig.class, map.remove(EntityPig.class));
        assertNull(map.get(EntityPig.class));
        assertFalse(map.containsKey(EntityPig.class));
        assertEquals(all - 1, map.size());
        assertNull(map.putIfAbsent(EntityPig.class, mine));
        drawsPigs(mine);
    }

    /** With the mooshroom's own taken out, 1.7.10's class walk went on to the cow's. */
    @Test
    void withoutItsOwnAClassIsDrawnByTheOneAbove() {
        var map = manager.entityRenderMap;
        map.put(EntityCow.class, mine);
        for (var each = map.keySet().iterator(); each.hasNext();) if (each.next() == EntityMooshroom.class) each.remove();
        assertFalse(map.containsKey(EntityMooshroom.class));
        assertSame(mine, manager.mcc$replacement(EntityMooshroom.class));
    }
}
