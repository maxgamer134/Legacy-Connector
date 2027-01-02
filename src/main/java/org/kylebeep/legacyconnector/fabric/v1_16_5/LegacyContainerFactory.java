package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** {@code ContainerFactory} of Fabric API's container v0 (gone since 1.17): makes a menu, or on the client also a screen, from the data sent with it. */
public interface LegacyContainerFactory<T> {
    T create(int syncId, ResourceLocation id, Player player, FriendlyByteBuf data);
}
