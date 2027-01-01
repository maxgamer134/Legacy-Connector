package org.kylebeep.legacyconnector.v1_20_1.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.LegacyCallers;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A mod's {@code onDataPacket} that threw was logged by 1.20.1's work queue and the player played on; 1.21.1 ({@code onPacketError}) disconnects. A block
 * entity with the default update tag got a packet without a tag there ({@code getTag()} null, see {@code ApiCompat.blockEntityTag}), and a
 * {@code load(packet.getTag())} failed on its first read and changed nothing. As before for the block entity types of mods hosted in place.
 */
public final class FailedBlockData1201 {
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private FailedBlockData1201() {}

    public static void handle(ClientboundBlockEntityDataPacket packet, Runnable handle) {
        // off the render thread the method only queues itself, by throwing
        if (!Minecraft.getInstance().isSameThread()) {
            handle.run();
            return;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(packet.getType());
        handle(String.valueOf(id), id != null && LegacyCallers.hostedInPlace(id.getNamespace()), handle);
    }

    static void handle(String type, boolean hosted, Runnable handle) {
        if (!hosted) {
            handle.run();
            return;
        }
        try {
            handle.run();
        } catch (Exception | LinkageError | AssertionError e) {
            if (LOGGED.add(type)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").error("The data packet of a {} block entity failed; it is ignored, as in its version", type, e);
            }
        }
    }
}
