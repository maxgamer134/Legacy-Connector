package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimension1152;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** What mods attach to a level, and the {@code Dimension} old mods see of it, refer back to the level: they live in it and are freed with it. */
@Mixin(Level.class)
public abstract class LevelForgeCapsMixin implements Caps1201.Holder1201, ICapabilityProvider, LegacyDimension1152.Holder {
    @Unique
    private Object legacyconnector$caps;
    @Unique
    private volatile LegacyDimension1152 legacyconnector$dimension;

    @Override
    public Object legacyconnector$caps() {
        return legacyconnector$caps;
    }

    @Override
    public void legacyconnector$caps(Object caps) {
        legacyconnector$caps = caps;
    }

    @Override
    public LegacyDimension1152 legacyconnector$dimension() {
        return legacyconnector$dimension;
    }

    @Override
    public void legacyconnector$dimension(LegacyDimension1152 dimension) {
        legacyconnector$dimension = dimension;
    }

    /** Forge's level was a capability provider up to 1.20.1: a mod may keep it as one, which no cast shows (see {@link Caps1201#objectGetCapability}). */
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return Caps1201.objectGetCapability(this, cap, side);
    }
}
