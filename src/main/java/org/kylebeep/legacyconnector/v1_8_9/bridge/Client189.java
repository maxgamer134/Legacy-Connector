package org.kylebeep.legacyconnector.v1_8_9.bridge;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;

/** The client half of {@link Redirects189}: 1.8.9 client members whose 1.12.2 form has another shape (rows of {@code forward/1.8.9}). */
public final class Client189 {
    private Client189() {}

    /** {@code RenderManager.doRenderEntity}: true when a renderer drew the entity. */
    public static boolean doRenderEntity(Object manager, Entity entity, double x, double y, double z, float yaw, float partialTicks, boolean hideDebugBox) {
        RenderManager m = (RenderManager) manager;
        if (entity == null || m.getEntityRenderObject(entity) == null) return false;
        m.renderEntity(entity, x, y, z, yaw, partialTicks, hideDebugBox);
        return true;
    }

    /** {@code PlayerControllerMP.windowClick} with the click mode as a number; the cursor's stack is null when empty (the mod's convention, applied by the caller's bytecode). */
    public static ItemStack windowClick(Object controller, int windowId, int slot, int button, int mode, EntityPlayer player) {
        return ((PlayerControllerMP) controller).windowClick(windowId, slot, button, (ClickType) Redirects189.clickType(mode), player);
    }

    /** {@code TileEntitySkullRenderer.renderSkull} before 1.9 gave the dragon's jaw a time. */
    public static void renderSkull(Object renderer, float x, float y, float z, EnumFacing facing, float rotation, int type, GameProfile profile, int destroyStage) {
        ((TileEntitySkullRenderer) renderer).renderSkull(x, y, z, facing, rotation, type, profile, destroyStage, 0.0F);
    }

    /** {@code RenderGlobal.drawSelectionBoundingBox(box)}: the twelve edges in the current colour (1.9 made the colour an argument). */
    public static void drawSelectionBoundingBox(AxisAlignedBB box) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(1, DefaultVertexFormats.POSITION);
        for (double[] p : edges(box)) buffer.pos(p[0], p[1], p[2]).endVertex();
        tessellator.draw();
    }

    /** {@code RenderGlobal.drawOutlinedBoundingBox(box, red, green, blue, alpha)}: the same edges in a colour of 0 to 255 per part. */
    public static void drawOutlinedBoundingBox(AxisAlignedBB box, int red, int green, int blue, int alpha) {
        RenderGlobal.drawSelectionBoundingBox(box, red / 255.0F, green / 255.0F, blue / 255.0F, alpha / 255.0F);
    }

    /** The ends of a box's twelve edges, two points each. */
    static double[][] edges(AxisAlignedBB b) {
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        double[][] out = new double[24][];
        int n = 0;
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                for (int end = 0; end < 2; end++) out[n++] = new double[] {xs[end], ys[i], zs[j]};
                for (int end = 0; end < 2; end++) out[n++] = new double[] {xs[i], ys[end], zs[j]};
                for (int end = 0; end < 2; end++) out[n++] = new double[] {xs[i], ys[j], zs[end]};
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ the biped model's arms: 1.8 had a flag for the bow and a number per hand, 1.9 one pose per arm

    /** {@code ModelBiped.aimedBow}. */
    public static boolean aimedBow(ModelBiped model) {
        return model.rightArmPose == ModelBiped.ArmPose.BOW_AND_ARROW;
    }

    public static void setAimedBow(ModelBiped model, boolean aimed) {
        if (aimed) model.rightArmPose = ModelBiped.ArmPose.BOW_AND_ARROW;
        else if (aimedBow(model)) model.rightArmPose = ModelBiped.ArmPose.EMPTY;
    }

    /** {@code ModelBiped.heldItemRight}: 0 nothing, 1 an item, 3 blocking with it. */
    public static int heldItemRight(ModelBiped model) {
        return held(model.rightArmPose);
    }

    /** Vanilla set the held item first and the bow flag after it, for every entity it drew. */
    public static void setHeldItemRight(ModelBiped model, int held) {
        model.rightArmPose = pose(model.rightArmPose, held);
    }

    public static int heldItemLeft(ModelBiped model) {
        return held(model.leftArmPose);
    }

    public static void setHeldItemLeft(ModelBiped model, int held) {
        model.leftArmPose = pose(model.leftArmPose, held);
    }

    static int held(ModelBiped.ArmPose pose) {
        return pose == null || pose == ModelBiped.ArmPose.EMPTY ? 0 : pose == ModelBiped.ArmPose.BLOCK ? 3 : 1;
    }

    /** An aimed bow is a held item too: the number alone does not lower it. */
    static ModelBiped.ArmPose pose(ModelBiped.ArmPose now, int held) {
        if (held == 0) return ModelBiped.ArmPose.EMPTY;
        if (held == 3) return ModelBiped.ArmPose.BLOCK;
        return now == ModelBiped.ArmPose.BOW_AND_ARROW ? now : ModelBiped.ArmPose.ITEM;
    }

    // ------------------------------------------------------------------ members 1.9 gave a hand or took a result from

    /** {@code RenderManager.renderEntityStatic}: true when a renderer drew the entity. */
    public static boolean renderEntityStatic(Object manager, Entity entity, float partialTicks, boolean hideDebugBox) {
        RenderManager m = (RenderManager) manager;
        if (entity == null || m.getEntityRenderObject(entity) == null) return false;
        m.renderEntityStatic(entity, partialTicks, hideDebugBox);
        return true;
    }

    /** {@code ItemRenderer.resetEquippedProgress()}: the held item comes up again. */
    public static void resetEquippedProgress(Object renderer) {
        ((legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemRenderer) renderer).resetEquippedProgress(legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND);
    }

    /** {@code PlayerControllerMP.onPlayerRightClick}: a click on a block with the held item; true when it did something. */
    public static boolean onPlayerRightClick(Object controller, legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP player, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient world,
            ItemStack held, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing side, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d point) {
        return ((PlayerControllerMP) controller).processRightClickBlock(player, world, pos, side, point, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND)
                == legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
    }

    // ------------------------------------------------------------------ members 1.9 gave another name, owner or shape (list 2a, first half)

    /** {@code SoundHandler.getSound(id)}: the sounds of an event by its 1.8 name; null for a name nothing registered. */
    public static legacyconnector.v1_12_2.net.minecraft.client.audio.SoundEventAccessor getSound(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler handler, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation id) {
        return id == null ? null : handler.getAccessor(Redirects189.soundId(id));
    }

    public static double soundVolume(legacyconnector.v1_12_2.net.minecraft.client.audio.Sound sound) {
        return sound.getVolume();
    }

    public static double soundPitch(legacyconnector.v1_12_2.net.minecraft.client.audio.Sound sound) {
        return sound.getPitch();
    }

    /** {@code PlayerControllerMP.interactWithEntitySendPacket}: a right click on an entity; true when it did something. */
    public static boolean interactWithEntity(PlayerControllerMP controller, EntityPlayer player, Entity target) {
        return controller.interactWithEntity(player, target, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND) == legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
    }

    /**
     * {@code PlayerControllerMP.isPlayerRightClickingOnEntity}: a right click at a point of an entity. Only that: 1.12's form of the shim goes on to the plain
     * click, which a 1.8 mod sends itself when this answers false.
     */
    public static boolean interactAtEntity(PlayerControllerMP controller, EntityPlayer player, Entity target, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray) {
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game.gameMode == null || game.player == null || target == null || target.mcc$entity == null) return false;
        var hit = new net.minecraft.world.phys.EntityHitResult(target.mcc$entity, new net.minecraft.world.phys.Vec3(ray.hitVec.x, ray.hitVec.y, ray.hitVec.z));
        return game.gameMode.interact(game.player, target.mcc$entity, hit, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction();
    }

    /**
     * {@code PlayerControllerMP.sendUseItem}: uses the held item in the air; true when the stack was replaced or its count changed, so false for a bow being
     * drawn. The item used is the one in the hand, which is what 1.8 mods hand in.
     */
    public static boolean sendUseItem(PlayerControllerMP controller, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, ItemStack stack) {
        var user = net.minecraft.client.Minecraft.getInstance().player;
        if (user == null) return false;
        var before = user.getMainHandItem();
        int count = before.getCount();
        controller.processRightClick(player, world, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND);
        var after = user.getMainHandItem();
        return after != before || after.getCount() != count;
    }

    /** {@code ChunkProviderClient.chunkListing}: the chunks the client has around its player (a copy: chunks come and go with the server's packets). */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> loadedChunks(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ChunkProviderClient provider) {
        java.util.List<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> out = new java.util.ArrayList<>();
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game == null || game.player == null) return out;
        var centre = game.player.chunkPosition();
        int range = game.options.getEffectiveRenderDistance() + 3; // the square the game keeps around the player
        for (int x = centre.x - range; x <= centre.x + range; x++) {
            for (int z = centre.z - range; z <= centre.z + range; z++) {
                legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk = provider.getLoadedChunk(x, z);
                if (chunk != null) out.add(chunk);
            }
        }
        return out;
    }

    /**
     * {@code EffectRenderer.fxLayers}: the particles by layer and, second index, 0 with a translucent and 1 with an opaque one. The layer keeps one queue:
     * a list here is that part of it, a particle added goes into the queue, one taken out expires, and lives on when it is put back into any of them.
     * The same lists are answered until the particles are updated next.
     */
    @SuppressWarnings("unchecked")
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.client.particle.Particle>[][] fxLayers(legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager manager) {
        if (manager.mcc$layers != null) return (java.util.List<legacyconnector.v1_12_2.net.minecraft.client.particle.Particle>[][]) manager.mcc$layers;
        java.util.List<legacyconnector.v1_12_2.net.minecraft.client.particle.Particle>[][] layers = new java.util.List[4][2];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) layers[i][j] = new ParticleLayer(manager);
        for (legacyconnector.v1_12_2.net.minecraft.client.particle.Particle p : manager.mcc$particles()) {
            int layer = p.getFXLayer();
            if (layer >= 0 && layer < 4) ((ParticleLayer) layers[layer][p.shouldDisableDepth() || (p.mcc$argb() >>> 24) != 255 ? 0 : 1]).particles.add(p);
        }
        manager.mcc$layers = layers;
        return layers;
    }

    /** The particles stay in the queue of the manager. */
    public static void setFxLayers(legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager manager, java.util.List<?>[][] layers) {
    }

    private static final class ParticleLayer extends java.util.AbstractList<legacyconnector.v1_12_2.net.minecraft.client.particle.Particle> {
        private final legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager manager;
        final java.util.List<legacyconnector.v1_12_2.net.minecraft.client.particle.Particle> particles = new java.util.ArrayList<>();

        ParticleLayer(legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager manager) {
            this.manager = manager;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.particle.Particle get(int index) {
            return particles.get(index);
        }

        @Override
        public int size() {
            return particles.size();
        }

        @Override
        public void add(int index, legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
            particles.add(index, particle);
            modCount++;
            in(particle);
        }

        private void in(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
            if (particle == null) return;
            particle.mcc$putBack();
            if (!manager.mcc$holds(particle)) manager.addEffect(particle);
        }

        private void out(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
            if (particle == null || !particle.isAlive()) return;
            for (legacyconnector.v1_12_2.net.minecraft.client.particle.Particle p : particles) if (p == particle) return; // it stands in the list a second time, as in the middle of a swap
            particle.mcc$takeOut();
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.particle.Particle remove(int index) {
            legacyconnector.v1_12_2.net.minecraft.client.particle.Particle gone = particles.remove(index);
            modCount++;
            out(gone);
            return gone;
        }

        /** The particle put there goes into the queue in place of the one that was. */
        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.particle.Particle set(int index, legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
            legacyconnector.v1_12_2.net.minecraft.client.particle.Particle gone = particles.set(index, particle);
            if (gone == particle) return gone;
            out(gone);
            in(particle);
            return gone;
        }

        /** The order is this list's own: the queue draws in the order the particles came. */
        @Override
        public void sort(java.util.Comparator<? super legacyconnector.v1_12_2.net.minecraft.client.particle.Particle> order) {
            particles.sort(order);
            modCount++;
        }
    }

    /** {@code ActiveRenderInfo.getBlockAtEntityViewpoint}: the block (or liquid) the entity's eye is in. */
    public static legacyconnector.v1_12_2.net.minecraft.block.Block blockAtEntityViewpoint(legacyconnector.v1_12_2.net.minecraft.world.World world, Entity entity, float partialTicks) {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.ActiveRenderInfo.getBlockStateAtEntityViewpoint(world, entity, partialTicks).getBlock();
    }

    /** {@code BlockModelRenderer.renderModelStandard}: the model without smooth light, for the block at the position (its default state when another stands there). */
    public static boolean renderModelStandard(legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelRenderer renderer, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel model,
            legacyconnector.v1_12_2.net.minecraft.block.Block block, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, BufferBuilder buffer, boolean checkSides) {
        legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state = (legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState) Redirects189.stateAt(block, world, pos);
        return renderer.renderModelFlat(world, model, state, pos, buffer, checkSides, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getPositionRandom(pos));
    }

    /** 1.8 models had no overrides per item. */
    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList noOverrides() {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList.NONE;
    }

    /** The quads per side, a list in the order of {@code EnumFacing} in 1.8 (the inner lists stay the mod's own). */
    public static java.util.Map<EnumFacing, java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad>> quadsBySide(
            java.util.List<java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad>> sides) {
        java.util.Map<EnumFacing, java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad>> out = new java.util.EnumMap<>(EnumFacing.class);
        for (EnumFacing side : EnumFacing.values()) {
            out.put(side, sides != null && side.ordinal() < sides.size() ? sides.get(side.ordinal()) : java.util.List.of());
        }
        return out;
    }

    /** {@code IRenderChunkFactory.makeRenderChunk}: 1.9 made the chunk first and placed it after. */
    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk makeRenderChunk(legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.IRenderChunkFactory factory, legacyconnector.v1_12_2.net.minecraft.world.World world, RenderGlobal renderer,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int index) {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk chunk = factory.create(world, renderer, index);
        if (chunk != null) chunk.setPosition(pos);
        return chunk;
    }

    /** {@code RenderManager.renderEntitySimple}: {@code renderEntityStatic} with the debug boxes. */
    public static boolean renderEntitySimple(RenderManager manager, Entity entity, float partialTicks) {
        return renderEntityStatic(manager, entity, partialTicks, false);
    }
}
