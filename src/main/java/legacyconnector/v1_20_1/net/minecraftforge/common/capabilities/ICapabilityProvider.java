package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;

/**
 * Forge 1.20.1's capability provider. NeoForge 1.21.1's block entities, entities and stacks have no {@code getCapability}; the translator adds this
 * interface to every legacy class that declares one and routes calls through {@code Caps1201}.
 */
public interface ICapabilityProvider {
    /**
     * Forge's entities, block entities and stacks implemented this themselves, so a mod interface that extends a provider type (Minecolonies' raider
     * entities: {@code ICapabilitySerializable}) left it to them. Here the base object answers what is attached to it, as Forge's base implementation
     * did; a class with its own method overrides this.
     */
    default <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return legacyconnector.v1_20_1.Caps1201.superGetCapability(this, cap, side);
    }

    default <T> LazyOptional<T> getCapability(Capability<T> cap) {
        return getCapability(cap, null);
    }
}
