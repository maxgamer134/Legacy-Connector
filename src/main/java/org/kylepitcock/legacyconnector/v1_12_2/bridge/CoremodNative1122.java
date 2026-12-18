package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.util.Map;

/**
 * 1.12.2 places whose coremod hooks were performance replacements or fixes of 1.12.2's own bugs and limits, which 1.21 (or NeoForge) already handles: the
 * game's own behaviour runs there, and the start report lists them as handled, not missing. The 1.12.2 half of {@code CoremodSitesWorld.NATIVE}; keyed to
 * the vanilla place, with what handles it.
 */
public final class CoremodNative1122 {
    private CoremodNative1122() {}

    private static final String MC = "net/minecraft/";

    public static final Map<String, String> NATIVE = Map.ofEntries(
            Map.entry(MC + "server/management/PlayerChunkMap.func_72693_b()V#const:49",
                    "1.21 generates chunks off the server thread with its own scheduling (ChunkMap), so a per-tick generation limit has nothing to limit"),
            Map.entry(MC + "server/management/PlayerChunkMap.func_72693_b()V#const:50000000",
                    "1.21 generates chunks off the server thread with its own scheduling (ChunkMap), so a per-tick generation time budget has nothing to limit"),
            Map.entry(MC + "world/WorldServer.<init>(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/world/storage/ISaveHandler;Lnet/minecraft/world/storage/WorldInfo;"
                    + "ILnet/minecraft/profiler/Profiler;)V#replace:newHashSet()Ljava/util/HashSet;",
                    "1.21 keeps scheduled block ticks in its own per-chunk containers (LevelTicks), not in the 1.12.2 hash set this replaced"),
            Map.entry(MC + "entity/player/EntityPlayer.func_174820_d(ILnet/minecraft/item/ItemStack;)Z#before:ifne",
                    "1.21 lets an item into an armor slot by its own equipment slot (NeoForge IItemExtension.getEquipmentSlot, which legacy items answer with theirs), "
                            + "the test this hook added to replaceItemInInventory"),
            Map.entry(MC + "server/management/PlayerInteractionManager.func_180784_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)V#after:aload 0",
                    "1.21 acknowledges every block action with a prediction sequence and resends the real block, so mispredicted (ghost) blocks are corrected"),
            Map.entry(MC + "client/renderer/RenderGlobal.func_174970_a(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V"
                    + "#replace:func_70047_e()F",
                    "1.21's section occlusion graph starts from the sections at the edge of the world when the camera is above or below it, which this hook "
                            + "did for a camera above the build limit"),
            Map.entry(MC + "item/ItemPotion.func_77636_d(Lnet/minecraft/item/ItemStack;)Z#replace:isEmpty()Z",
                    "1.21 potions draw no enchantment glint, with or without effects"),
            Map.entry(MC + "entity/item/EntityXPOrb.func_70071_h_()V#tail",
                    "1.21 merges nearby experience orbs into one orb with a count (ExperienceOrb.tryMergeToExisting)"),
            Map.entry(MC + "network/play/client/CPacketCustomPayload.<init>(Ljava/lang/String;Lnet/minecraft/network/PacketBuffer;)V#const:32767",
                    "NeoForge splits payloads larger than the vanilla limit into parts, and legacy mod packets travel in the layer's own payloads"),
            Map.entry(MC + "network/play/client/CPacketCustomPayload.func_148837_a(Lnet/minecraft/network/PacketBuffer;)V#const:32767",
                    "NeoForge splits payloads larger than the vanilla limit into parts, and legacy mod packets travel in the layer's own payloads"),
            Map.entry(MC + "client/network/NetworkPlayerInfo.func_178839_a(Lnet/minecraft/world/GameType;)V#after:aload 1",
                    "1.21's reach is the block_interaction_range / entity_interaction_range attributes, which follow the game mode on both sides"),
            Map.entry(MC + "client/renderer/EntityRenderer.func_78473_a(F)V#head",
                    "1.21's reach is the block_interaction_range / entity_interaction_range attributes, which follow the game mode on both sides"),
            Map.entry(MC + "server/management/PlayerInteractionManager.func_73076_a(Lnet/minecraft/world/GameType;)V#after:aload 1",
                    "1.21's reach is the block_interaction_range / entity_interaction_range attributes, which follow the game mode on both sides"),
            Map.entry(MC + "client/renderer/tileentity/TileEntityRendererDispatcher.func_180546_a(Lnet/minecraft/tileentity/TileEntity;FI)V#cancel-after:aload 0",
                    "performance-only: block entity render culling; 1.21 culls block entities by the frustum itself, and its performance mods cull natively"),
            Map.entry(MC + "client/renderer/EntityRenderer.func_78479_a(FI)V#after:aload 0",
                    "1.21's Camera already smooths the eye height between ticks (eyeHeightOld lerp), which is what this hook adds"),
            Map.entry(MC + "client/renderer/EntityRenderer.func_78464_a()V#after:aload 0",
                    "1.21's Camera.tick already moves the eye height halfway to its target each tick, the other half of the same smoothing"),
            Map.entry(MC + "world/World.func_72939_s()V#after:aload 3",
                    "1.21 adds a block entity by its position (LevelChunk.setBlockEntity), so the same pending tile entity is never added twice, which is all this hook prevented"),
            Map.entry(MC + "client/renderer/entity/Render.func_177071_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;DDD)Z#after:aload 1",
                    "performance-only: entity culling; 1.21 culls entities by the frustum itself, and its performance mods cull natively"),
            Map.entry(MC + "client/renderer/culling/ClippingHelper.func_78553_b(DDDDDD)Z#replace:func_178624_a([FDDD)D",
                    "performance-only: a faster frustum test; 1.21 has its own frustum (Frustum.cubeInFrustum)"),
            Map.entry(MC + "world/chunk/Chunk.func_76623_d()V#after:aload 0",
                    "1.21 never stores players in a chunk's entity sections, so the bug this hook repaired (players removed with an unloading chunk) cannot happen"),
            Map.entry(MC + "block/BlockEndPortal.func_176225_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z#replace:func_176225_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z",
                    "1.21 TheEndPortalBlockEntity.shouldRenderFace already renders the top and bottom faces, which is what the hook restores"),
            Map.entry(MC + "block/BlockObserver.func_176213_c(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)V#replace:func_180650_b(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;Ljava/util/Random;)V",
                    "1.21 ObserverBlock.onPlace already skips the update when a tick is scheduled (hasScheduledTick), the hook's fix"),
            Map.entry(MC + "client/gui/GuiLanguage$List.func_148144_a(IZII)V#after:putfield net/minecraft/client/settings/GameSettings.field_74363_ab Ljava/lang/String;",
                    "performance only (reloads just the language instead of all resources); 1.21 language selection reloads on its own terms"),
            Map.entry(MC + "server/MinecraftServer.func_71243_i()V#const:-1",
                    "stores spawn-preparation progress for the mod's own loading bar; 1.21 LevelLoadingScreen shows the spawn-preparation progress natively"),
            Map.entry(MC + "server/MinecraftServer.func_71222_d()V#after:iinc 5 1",
                    "same: spawn-preparation progress, shown natively by 1.21 LevelLoadingScreen"),
            Map.entry(MC + "block/BlockDoor.func_176208_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/entity/player/EntityPlayer;)V#replace:func_175698_g(Lnet/minecraft/util/math/BlockPos;)Z@2",
                    "dead in patched 1.12 too: the same transformer replaced its isCreativeMode condition with iconst_0; 1.21's creative break removes the half through removeBlock, which keeps a held fluid (HeldFluids1122)"));

    /** Whether a 1.12.2 place (its key, without an {@code @n} suffix) is one 1.21 handles itself. */
    public static boolean handles(String site) {
        return reason(site) != null;
    }

    /** What handles a 1.12.2 place, or null. */
    public static String reason(String site) {
        String r = NATIVE.get(site);
        if (r != null) return r;
        for (Map.Entry<String, String> e : NATIVE.entrySet()) if (e.getKey().replaceFirst("@\\d+$", "").equals(site)) return e.getValue();
        return null;
    }
}
