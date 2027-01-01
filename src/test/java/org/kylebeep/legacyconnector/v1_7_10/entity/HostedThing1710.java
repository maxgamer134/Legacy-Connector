package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** A mod's entity that is no living one, with the host it has in the game and the size of a modern type. */
public final class HostedThing1710 extends LegacyEntityHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private Object view;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private HostedThing1710(Level level, EntityType<?> size) {
        super((EntityType) size, level, null);
    }

    public static net.minecraft.world.entity.Entity in(Class<? extends Entity> type, BlocksLevel level, EntityType<?> size) throws ReflectiveOperationException {
        var host = new HostedThing1710(level, size);
        var legacy = LegacyHosts.construct(type, host, level);
        assertNotNull(legacy, "constructed");
        Allocated.set(host, LegacyEntityHost.class, "legacy", legacy);
        EntityBridge.bind(legacy, host);
        level.entities.add(host);
        return host;
    }

    @Override public void mcc$setSize(float width, float height) {}
    @Override public Object legacyconnector$slot1710() { return view; }
    @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
}
