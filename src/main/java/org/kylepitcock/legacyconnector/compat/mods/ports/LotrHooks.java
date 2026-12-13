package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockGrass;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** MOD-SPECIFIC: runtime side of the Lord of the Rings mod fixes ({@code loader/.../compat/ports/LotrFixes}). */
public final class LotrHooks {
    /** How far from a mob spawner a player may be to edit it (the reach of a block click, with room). */
    private static final double SPAWNER_EDIT_RANGE_SQ = 8.0D * 8.0D;

    private LotrHooks() {}

    private static boolean creative(EntityPlayer player) {
        return player != null && player.capabilities != null && PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities);
    }

    /** LOTRPacketEditNPCRespawner: only a creative player's packet may destroy a respawner (its data edit was already creative-only). */
    public static boolean respawnerDestroy(boolean destroy, EntityPlayer player) {
        return destroy && creative(player);
    }

    /** LOTRGuiNPCRespawner: a typed name that is no NPC keeps the old spawn class (1.7.10 cleared it). */
    public static void respawnerClass(Object spawner, Class<?> typed, String field) {
        if (typed != null && spawner != null) Reflect.set(spawner, field, typed);
    }

    /**
     * LOTRPacketMobSpawner: the spawner the packet edits, or null (nothing changes) unless the sender is a creative player in that world
     * within reach of it. 1.7.10 trusted any client.
     */
    public static TileEntity spawnerToEdit(World world, int x, int y, int z, MessageContext context) {
        EntityPlayer player = context == null || context.getServerHandler() == null ? null : context.getServerHandler().playerEntity;
        if (world == null || !creative(player) || Entity.mcc$get$worldObj(player) != world) return null;
        if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > SPAWNER_EDIT_RANGE_SQ) return null;
        return world.getTileEntity(x, y, z);
    }

    /** LOTREntityMarshWraith.attackEntityFrom: /kill (the modern genericKill) goes through; other harm still needs a bane weapon. */
    public static boolean wraithKilled(DamageSource source) {
        // the legacy view of a modern source keeps its message id
        return source != null && "genericKill".equals(source.getDamageType());
    }

    /** LOTRBlockMudGrass.updateTick: 1.7.10 grass's tick, decaying to mud instead of vanilla dirt. */
    public static void mudGrassTick(BlockGrass grass, World world, int x, int y, int z, java.util.Random random, Block mud) {
        BlockGrass.mcc$grassTick(world, x, y, z, random, mud);
    }

    /** LOTRBlockMudGrass.fertilize: bone meal walks across mud grass as well as grass. */
    public static void mudGrassFertilize(BlockGrass grass, World world, java.util.Random random, int x, int y, int z, Block mudGrass) {
        BlockGrass.mcc$growGrass(world, random, x, y, z, mudGrass);
    }

    // ------------------------------------------------------------------ client

    /** LOTRRenderSaruman: the twitch alternates every 60 ticks (1.7.10 flipped it on every frame drawn in such a tick). */
    public static boolean sarumanTwitch(Entity saruman) {
        return saruman != null && (Entity.mcc$get$ticksExisted(saruman) / 60) % 2 == 1;
    }

    /**
     * LOTRRenderBird: the stolen item hangs from the head's pivot only. The head's own rotation (20 degrees when perched) swung the offset,
     * tuned for the level head in flight, back over the bird's shoulders.
     */
    public static void birdHeadPivot(ModelRenderer head, float scale) {
        if (head == null) return;
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef(head.rotationPointX * scale, head.rotationPointY * scale, head.rotationPointZ * scale);
    }

    /** LOTRRenderBlocks.renderInvCommandTable: the two-block-wide table is drawn at half size as an item. */
    public static void commandTableItemStart() {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScalef(0.5F, 0.5F, 0.5F);
    }

    public static void commandTableItemEnd() {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
    }
}
