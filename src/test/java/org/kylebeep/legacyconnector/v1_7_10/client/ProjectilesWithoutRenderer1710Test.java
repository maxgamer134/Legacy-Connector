package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderEntity;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderFireball;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyProjectileHost;
import testmod1710.Thrown1710;

/**
 * A mod's projectile no renderer was registered for. 1.7.10 mapped the large and the small fireball, not {@code EntityFireball}: a class
 * directly on it that FML spawned (registerModEntity) reached {@code Entity}'s white box. Any other came to the client as the game's large fireball.
 */
class ProjectilesWithoutRenderer1710Test {
    private static Map<Object, Object> fallback;
    private static Map<Object, Object> before;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        var field = LegacyHosts.class.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        fallback = (Map<Object, Object>) field.get(null);
        before = new HashMap<>(fallback);
        fallback.put(LegacyHosts.Kind.PROJECTILE, EntityType.MARKER);
    }

    @AfterAll
    static void restore() {
        fallback.clear();
        fallback.putAll(before);
    }

    private static Render of(Entity entity, EntityType<?> type) throws Exception {
        var host = Allocated.of(LegacyProjectileHost.class);
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "type", type);
        entity.mcc$entity = host;
        return RenderManager.instance.getEntityRenderObject(entity);
    }

    /** As FML after a mod's registerModEntity of the class, for the time of the look. */
    private static Render registered(boolean gamesPackets, Entity entity, Class<?> cls) throws Exception {
        var made = EntityRegistry.EntityRegistration.class.getDeclaredConstructor(Class.class, String.class, int.class, Object.class, int.class, int.class, boolean.class);
        made.setAccessible(true);
        var registration = made.newInstance(cls, "ball", 1, null, 64, 10, true);
        registration.setCustomSpawning(null, gamesPackets);
        var table = EntityRegistry.mcc$get$entityClassRegistrations(EntityRegistry.instance());
        table.put(cls, registration);
        try {
            return of(entity, EntityType.PIG);
        } finally {
            table.remove(cls);
        }
    }

    @Test
    void aFireballSpawnedByFmlIsTheWhiteBox() throws Exception {
        assertSame(RenderEntity.class, registered(false, new Thrown1710.Ball((World) null), Thrown1710.Ball.class).getClass());
        assertSame(RenderEntity.class, registered(false, new Thrown1710.Ball((World) null) {}, Thrown1710.Ball.class).getClass(), "one on a registered class");
    }

    @Test
    void anyOtherFireballCameAsTheLargeOne() throws Exception {
        assertInstanceOf(RenderFireball.class, of(new Thrown1710.Ball((World) null), EntityType.MARKER), "not registered");
        assertInstanceOf(RenderFireball.class, of(new Thrown1710.Ball((World) null), EntityType.PIG), "known to EntityList only");
        assertInstanceOf(RenderFireball.class, registered(true, new Thrown1710.Ball((World) null), Thrown1710.Ball.class), "asked for the game's own packets");
    }

    @Test
    void aClassOnTheLargeFireballIsOneEitherWay() throws Exception {
        assertInstanceOf(RenderFireball.class, of(new Thrown1710.Large((World) null), EntityType.PIG));
        assertInstanceOf(RenderFireball.class, of(new Thrown1710.Large((World) null), EntityType.MARKER));
    }

    @Test
    void aThrownThingIsTheBoxOnlyWhenRegistered() throws Exception {
        assertSame(RenderEntity.class, of(new Thrown1710.Letter((World) null), EntityType.PIG).getClass());
        assertFalse(of(new Thrown1710.Letter((World) null), EntityType.MARKER) instanceof RenderEntity);
    }
}
