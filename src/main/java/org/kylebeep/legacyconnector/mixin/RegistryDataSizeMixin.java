package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.configuration.ClientboundRegistryDataPacket;
import net.minecraft.resources.ResourceKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Names a synced registry entry too large for the client. 1.21.1's client reads every entry of the configuration phase's registry data with a 2 MiB NBT
 * limit and fails the whole join with "Tried to read NBT tag that was too big", which names neither the registry nor the entry. An entry over half the
 * limit is logged here, once per registry and entry, when the server builds the packet.
 */
@Mixin(ClientboundRegistryDataPacket.class)
public abstract class RegistryDataSizeMixin {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/RegistrySync");
    private static final long WARN_BYTES = 1L << 20;
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$sizes(ResourceKey<? extends Registry<?>> registry, List<RegistrySynchronization.PackedRegistryEntry> entries, CallbackInfo ci) {
        for (RegistrySynchronization.PackedRegistryEntry entry : entries) {
            Tag data = entry.data().orElse(null);
            if (data == null) continue;
            int size = data.sizeInBytes();
            if (size > WARN_BYTES && REPORTED.add(registry.identifier() + " " + entry.id())) {
                LOGGER.warn("Synced registry entry {} of {} is {} bytes of NBT; the client refuses more than 2097152 per entry", entry.id(), registry.identifier(), size);
            }
        }
    }
}
