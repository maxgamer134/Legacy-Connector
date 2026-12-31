package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** A mod's mob with the host it has in the game, for tests. */
public final class HostedMob1710 extends LegacyMobHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private Object view;
    /** The slot keeps nothing, as with perf.entityViewCache off. */
    static boolean noSlot;
    float width;
    float height;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private HostedMob1710(Level level) {
        super((EntityType) EntityType.ZOMBIE, level, null);
    }

    public static <T extends Entity> T of(Class<T> type) throws ReflectiveOperationException {
        return in(type, BlocksLevel.of(Map.of()));
    }

    /** One of several mobs in a level that finds them. */
    static <T extends Entity> T in(Class<T> type, BlocksLevel level) throws ReflectiveOperationException {
        var host = new HostedMob1710(level);
        var legacy = LegacyHosts.construct(type, host, level);
        assertNotNull(legacy, "constructed");
        Allocated.set(host, LegacyMobHost.class, "legacy", legacy);
        EntityBridge.bind(legacy, host);
        assertTrue(legacy.mcc$hosted());
        level.entities.add(host);
        return type.cast(legacy);
    }

    static HostedMob1710 host(Entity mob) {
        return (HostedMob1710) mob.mcc$entity;
    }

    /** Gives the mob's type its size through a mixin, which a unit test has not. */
    @Override
    public void mcc$setSize(float width, float height) {
        this.width = width;
        this.height = height;
    }

    /** Leaves out the modern game's own part of the living update, which wants a whole world. */
    boolean still;

    @Override
    public void mcc$superAiStep() {
        if (!still) super.mcc$superAiStep();
    }

    @Override
    public Object legacyconnector$slot1710() {
        return view;
    }

    @Override
    public void legacyconnector$setSlot1710(Object value) {
        view = noSlot ? null : value;
    }
}
