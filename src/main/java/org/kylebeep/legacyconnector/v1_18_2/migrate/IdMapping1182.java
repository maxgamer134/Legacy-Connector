package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IdMappingEvent;
import net.minecraft.resources.Identifier;

/**
 * Forge 38-40's {@code RegistryEvent.IdMappingEvent}, {@code FMLModIdMappingEvent} before that (Forge 25-37): 1.20.1's {@link IdMappingEvent} with
 * {@code isFrozen} as a public field. It is the class {@code IdMappings1201} posts, so one post reaches the listeners of both. Forge 25-37 declared it a
 * lifecycle event but posted it on the game bus as well; a listener on a mod bus never got it.
 */
public class IdMapping1182 extends IdMappingEvent {
    public final boolean isFrozen;

    public IdMapping1182(Map<Identifier, Map<Identifier, IdRemapping>> remaps, boolean isFrozen) {
        super(remaps, isFrozen);
        this.isFrozen = isFrozen;
    }
}
