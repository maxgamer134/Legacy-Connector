package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** A 1.12.2 mod's mob with the host it has in the game, for tests. */
public final class HostedMob1122 extends MobHost1122 {
    @SuppressWarnings({"unchecked", "rawtypes"})
    private HostedMob1122(Level level) {
        super((EntityType) EntityType.ZOMBIE, level, null);
    }

    public static <T extends Entity> T of(Class<T> type) throws ReflectiveOperationException {
        return in(type, BlocksLevel.of(Map.of()).withWorldData());
    }

    /** One of several mobs in a level that finds them. */
    static <T extends Entity> T in(Class<T> type, BlocksLevel level) throws ReflectiveOperationException {
        sized(EntityType.ZOMBIE);
        return bound(type, new HostedMob1122(level), MobHost1122.class, level);
    }

    /** An entity that is no living one, with the host it has in the game. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T extends Entity> T thing(Class<T> type, BlocksLevel level) throws ReflectiveOperationException {
        return thing(type, level, EntityType.MARKER);
    }

    /** The same with a type of its own size (a marker is 0 x 0). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T extends Entity> T thing(Class<T> type, BlocksLevel level, EntityType<?> modern) throws ReflectiveOperationException {
        sized(modern);
        return bound(type, new EntityHost1122((EntityType) modern, level, null), EntityHost1122.class, level);
    }

    /** The first size of a type is given to the type itself, through a mixin, which a unit test has not. */
    @SuppressWarnings("unchecked")
    private static void sized(EntityType<?> type) throws ReflectiveOperationException {
        var sized = org.kylebeep.legacyconnector.core.host.LegacyTypeSize.class.getDeclaredField("SIZED");
        sized.setAccessible(true);
        ((java.util.Set<EntityType<?>>) sized.get(null)).add(type);
    }

    private static <T extends Entity, H extends net.minecraft.world.entity.Entity & Host1122> T bound(Class<T> type, H host, Class<?> hosting, BlocksLevel level) throws ReflectiveOperationException {
        var legacy = Hosts1122.construct(type, host, level);
        assertNotNull(legacy, "constructed");
        Allocated.set(host, hosting, "legacy", legacy);
        EntityBridge1122.bind(legacy, host);
        assertTrue(legacy.mcc$hosted());
        level.entities.add(host);
        return type.cast(legacy);
    }

    /** Leaves out the modern game's own part of the living update, which wants a whole world. */
    boolean still;

    @Override
    public void mcc$superAiStep() {
        if (!still) super.mcc$superAiStep();
    }

    static HostedMob1122 host(Entity mob) {
        return (HostedMob1122) mob.mcc$entity;
    }
}
