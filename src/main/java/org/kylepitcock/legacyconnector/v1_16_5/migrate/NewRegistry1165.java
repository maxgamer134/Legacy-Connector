package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/**
 * Forge 36's {@code RegistryEvent.NewRegistry}: the event in which a mod made its own registries ({@code new RegistryBuilder<T>()...create()}).
 * Posted on the mod bus of every hosted Forge mod during NeoForge's {@code NewRegistryEvent} ({@link Registry1165}), so the builder's
 * {@code create()} can put the registry into that event, as Forge 36 put it into its registry manager.
 */
public class NewRegistry1165 extends Event implements IModBusEvent {
}
