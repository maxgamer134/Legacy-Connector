package org.kylebeep.legacyconnector.v1_6_4.bridge;

import legacyconnector.v1_6_4.net.minecraft.util.ChatMessageComponent;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;

/**
 * Targets of the loader's 1.6.4 call redirects ({@code legacyconnector/forward/1.6.4/call-redirects.tsv}): static methods taking the
 * receiver of the redirected call as an {@code Object}.
 */
public final class Redirects164 {
    private Redirects164() {}

    /** {@code sender.sendChatToPlayer(ChatMessageComponent)}: 1.7.10 sends {@code IChatComponent}s. */
    public static void sendChatToPlayer(Object receiver, ChatMessageComponent message) {
        if (message == null) return;
        IChatComponent component = message.mcc$toLegacy();
        if (receiver instanceof ICommandSender sender) sender.addChatMessage(component);
        else if (receiver instanceof EntityPlayer player) player.addChatComponentMessage(component);
    }

    /** For {@code BridgeMethods}: 1.6.4's message as the component that took its place. */
    public static Object messageToChat(Object message) {
        return message == null ? null : ((ChatMessageComponent) message).mcc$toLegacy();
    }

    /** For {@code BridgeMethods}: a component as 1.6.4's message. */
    public static Object chatToMessage(Object component) {
        return component == null ? null : ChatMessageComponent.mcc$of((IChatComponent) component);
    }

    /** For {@code BridgeMethods}: up to 1.5.2 what a sender was told was a text (with its section signs). */
    public static Object textToChat(Object text) {
        return text == null ? null : new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText((String) text);
    }

    /** For {@code BridgeMethods}: the words of a component, with the codes of its colours when it has any. */
    public static Object chatToText(Object component) {
        if (component == null) return null;
        String plain = ((IChatComponent) component).getUnformattedText(), coded = ((IChatComponent) component).getFormattedText();
        return coded.replace("\u00a7r", "").equals(plain) ? plain : coded;   // a component without a style only gets resets
    }

    /** {@code world.getWorldVec3Pool()}: the shared stateless pool. */
    public static legacyconnector.v1_6_4.net.minecraft.util.Vec3Pool getWorldVec3Pool(Object world) {
        return legacyconnector.v1_6_4.net.minecraft.util.Vec3Pool.INSTANCE;
    }

    /** {@code AxisAlignedBB.getAABBPool()}: the shared stateless pool. */
    public static legacyconnector.v1_6_4.net.minecraft.util.AABBPool getAABBPool() {
        return legacyconnector.v1_6_4.net.minecraft.util.AABBPool.INSTANCE;
    }

    /** Forge 1.5.2's {@code MinecraftForge.setBlockHarvestLevel(block, toolClass, level)}. */
    public static void setBlockHarvestLevel(legacyconnector.v1_7_10.net.minecraft.block.Block block, String toolClass, int level) {
        if (block != null) block.setHarvestLevel(toolClass, level);
    }

    /**
     * 1.4.7 / 1.5.2's {@code bucket.tryPlaceContainedLiquid(world, x, y, z, i, j, k)}: the doubles only placed the Nether fizz, the liquid
     * went to block {@code i, j, k}; 1.6 dropped the doubles.
     */
    public static boolean tryPlaceContainedLiquid(legacyconnector.v1_7_10.net.minecraft.item.ItemBucket bucket,
            legacyconnector.v1_7_10.net.minecraft.world.World world, double x, double y, double z, int i, int j, int k) {
        return bucket != null && bucket.tryPlaceContainedLiquid(world, i, j, k);
    }

    /** ... and the variant for one metadata value. */
    public static void setBlockHarvestLevel(legacyconnector.v1_7_10.net.minecraft.block.Block block, int metadata, String toolClass, int level) {
        if (block != null) block.setHarvestLevel(toolClass, level, metadata);
    }




    /** {@code BlockFence.isIdAFence(id)}: whether the block with that id is a fence. */
    /** {@code Property.getInt()} up to Forge for 1.6.4: -1 for a setting that is no whole number (1.7.10 asks the default and stops with an error). */
    public static int propertyInt(Object property) {
        return ((legacyconnector.v1_7_10.net.minecraftforge.common.config.Property) property).getInt(-1);
    }

    public static boolean isIdAFence(int id) {
        return legacyconnector.v1_7_10.net.minecraft.block.BlockFence.isFence(legacyconnector.v1_6_4.net.minecraft.util.Ids.block(id));
    }

    /** {@code netServerHandler.sendPacketToPlayer(Packet)} is 1.7.10's {@code sendPacket}. */
    public static void sendPacketToPlayer(Object handler, Packet packet) {
        if (handler instanceof NetHandlerPlayServer server && packet != null) server.sendPacket(packet);
    }
}
