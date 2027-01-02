package legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.NetworkManager;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetPassengers;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnExperienceOrb;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnObject;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPainting;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.junit.jupiter.api.Test;

/** Members 1.9 to 1.11 mods use that the probe found made up: they are there with the game's own shapes. */
class OlderSurface1122Test {
    @Test
    void theNetworkManagerIsANettyHandlerAsIn112() {
        assertTrue(io.netty.channel.SimpleChannelInboundHandler.class.isAssignableFrom(NetworkManager.class));
    }

    @Test
    void interactEventsHaveTheFormWithTheHeldStack() throws Exception {
        PlayerInteractEvent.EntityInteract.class.getConstructor(EntityPlayer.class, EnumHand.class, ItemStack.class, Entity.class);
        PlayerInteractEvent.RightClickItem.class.getConstructor(EntityPlayer.class, EnumHand.class, ItemStack.class);
    }

    @Test
    void spawnPacketsCanBeReadAndHandled() throws Exception {
        for (String getter : new String[] {"getPitch", "getYaw", "getSpeedX", "getSpeedY", "getSpeedZ"}) {
            assertEquals(0, SPacketSpawnObject.class.getMethod(getter).invoke(new SPacketSpawnObject()));
        }
        assertEquals(0, new SPacketSetPassengers().getPassengerIds().length);
        INetHandlerPlayClient.class.getMethod("handleSpawnExperienceOrb", SPacketSpawnExperienceOrb.class);
        INetHandlerPlayClient.class.getMethod("handleSpawnPainting", SPacketSpawnPainting.class);
    }

    @Test
    void aQuadWithoutASpriteAsOnOneEight() {
        var quad = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad(new int[28], -1,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP);
        org.junit.jupiter.api.Assertions.assertNull(quad.getSprite());
        org.junit.jupiter.api.Assertions.assertFalse(quad.hasTintIndex());
    }

    @Test
    void realForgesSignatures() {
        legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt copy = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt(3).copy();
        org.junit.jupiter.api.Assertions.assertEquals(3, copy.getInt());
        org.junit.jupiter.api.Assertions.assertTrue(legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.IVertexProducer.class
                .isAssignableFrom(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad.class));
        org.junit.jupiter.api.Assertions.assertTrue(legacyconnector.v1_12_2.net.minecraftforge.client.resource.ISelectiveResourceReloadListener.class
                .isAssignableFrom(legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader.class));
    }
}
