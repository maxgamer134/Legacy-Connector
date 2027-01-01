package legacyconnector.v1_7_10.net.minecraft.client.particle;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo;
import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;
import org.slf4j.LoggerFactory;

/**
 * Legacy particles: four layers ticked every client tick and drawn after the world (see LegacyParticles). Layers 0-2 are
 * drawn in one Tessellator batch per particle with the legacy sheet, block atlas or item atlas bound; layer 3 particles
 * bind their textures and run the Tessellator themselves (1.7.10's renderLitParticles).
 */
public class EffectRenderer {
    /** The 1.7.10 particle sheet, composed from the modern sprites at the old cells (LegacyParticleSheets). */
    public static final ResourceLocation particleTextures = new ResourceLocation("textures/particle/particles.png");
    private static final ResourceLocation BLOCKS = new ResourceLocation("textures/atlas/blocks.png");
    private static final int MAX_PER_LAYER = 4000;

    @SuppressWarnings("unchecked")
    public List<EntityFX>[] fxLayers = new List[4];
    protected World worldObj;
    public TextureManager renderer;
    public Random rand = new Random();

    public EffectRenderer(World world, TextureManager textures) {
        this.worldObj = world;
        this.renderer = textures;
        for (int i = 0; i < fxLayers.length; i++) fxLayers[i] = new ArrayList<>();
    }

    /** The world particles spawn in: the one given at construction, else the client's current world. */
    private World mcc$world() {
        if (worldObj != null) return worldObj;
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(null);
    }

    public void addEffect(EntityFX fx) {
        // a tile entity or entity renderer that spawns particles while it draws runs a second time in Iris's shadow pass
        if (fx == null || org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return;
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.Client.PARTICLE.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.Client.PARTICLE.cancels(this, fx)) return;
        int layer = mcc$layerOf(fx.getFXLayer());
        List<EntityFX> list = fxLayers[layer];
        if (list.size() >= MAX_PER_LAYER) list.remove(0);
        list.add(fx);
        if (mcc$DEBUG) mcc$debug(fx, layer);
    }

    /**
     * The list a particle of this layer goes to: 0 to 3; past 3 only when a coremod steps the unlit pass through more layers
     * ({@code CoremodSites.Client.PARTICLE_NEXT_LAYER}, which goes with the mod's own larger layer array), else the lit layer.
     */
    @SuppressWarnings("unchecked")
    private int mcc$layerOf(int layer) {
        if (layer < 0) return 0;
        if (layer < fxLayers.length) return layer;
        if (layer > 63 || !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PARTICLE_NEXT_LAYER.listed()) return 3;
        List<EntityFX>[] grown = java.util.Arrays.copyOf(fxLayers, layer + 1);
        for (int i = fxLayers.length; i < grown.length; i++) grown[i] = new ArrayList<>();
        fxLayers = grown;
        return layer;
    }

    /** {@code -Dlegacyconnector.particleDebug=true}: logs which legacy particle classes spawn within 8 blocks of the camera (class, layer, icon, count). */
    private static final boolean mcc$DEBUG = Flags.PARTICLE_DEBUG.on();
    private static final java.util.Map<String, int[]> mcc$debugCounts = new java.util.HashMap<>();
    private static long mcc$debugFlush;

    private static void mcc$debug(EntityFX fx, int layer) {
        try {
            var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
            if (!cam.isInitialized()) return;
            var pos = cam.getPosition();
            double dx = Entity.mcc$get$posX(fx) - pos.x, dy = Entity.mcc$get$posY(fx) - pos.y, dz = Entity.mcc$get$posZ(fx) - pos.z;
            if (dx * dx + dy * dy + dz * dz > 64.0D) return;
            String icon = fx.particleIcon == null ? "sheet " + fx.particleTextureIndexX + "," + fx.particleTextureIndexY : fx.particleIcon.getIconName();
            String key = fx.getClass().getName() + " layer " + layer + " icon " + icon;
            var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Particles");
            int[] n = mcc$debugCounts.get(key);
            if (n == null) {
                mcc$debugCounts.put(key, n = new int[1]);
                log.info("New legacy particle near the camera: {} (at {}, {}, {} from the camera)", key, Math.round(dx), Math.round(dy), Math.round(dz));
            }
            n[0]++;
            long now = System.currentTimeMillis();
            if (now - mcc$debugFlush > 10000L) {
                mcc$debugFlush = now;
                mcc$debugCounts.forEach((k, v) -> {
                    if (v[0] > 0) log.info("legacy particles near the camera in the last 10 s: {} x{}", k, v[0]);
                    v[0] = 0;
                });
            }
        } catch (RuntimeException | LinkageError e) {
            // a diagnostic must never break rendering
        }
    }

    public void updateEffects() {
        for (List<EntityFX> list : fxLayers) {
            for (int i = 0; i < list.size(); i++) {
                EntityFX fx = list.get(i);
                if (fx == null) {
                    list.remove(i--);
                    continue;
                }
                try {
                    fx.onUpdate();
                } catch (RuntimeException | LinkageError e) {
                    LoggerFactory.getLogger("LegacyConnector/Particles").debug("Legacy particle {} failed: {}", fx.getClass().getName(), e.toString());
                    fx.setDead();
                }
                if (!fx.isEntityAlive()) list.remove(i--);
            }
        }
    }

    /** Reused copy of a layer while it draws (a particle may spawn or kill particles while drawing; a new list per layer and frame otherwise). */
    private List<EntityFX> mcc$snapshot;

    /** Draws all particles; the camera basis arguments follow the legacy ActiveRenderInfo convention. */
    public void mcc$render(float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
        mcc$render(partialTicks, rx, rxz, rz, ryz, rxy, null, false, false);
    }

    /**
     * Whether a particle class draws with a built-in renderParticle whose quad stays within {@code 0.1 * particleScale} of the
     * particle (the default camera-facing quad and the vanilla particles): culling those by a box around the particle hides
     * nothing that would show. Classes with their own renderParticle (beams, rings, trails reaching far from the particle) are
     * not known to stay near it. EntityLargeExplodeFX draws a quad sized by its own field.
     */
    private static final ClassValue<Boolean> mcc$BUILT_IN_RENDER = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Class<?> owner = org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "renderParticle", Tessellator.class, float.class, float.class, float.class, float.class, float.class,
                        float.class);
                return owner.getName().startsWith("legacyconnector.v1_7_10.net.minecraft.") && owner != EntityLargeExplodeFX.class;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                return false;
            }
        }
    };

    /**
     * Whether a particle can be skipped this frame: its box (previous to current position, grown by its drawn size and a margin)
     * is outside the view. 1.7.10 drew every particle; the modern particle engine culls its own the same way.
     */
    private static boolean mcc$culled(EntityFX fx, net.minecraft.client.renderer.culling.Frustum frustum, boolean builtIn, boolean mods) {
        boolean own = mcc$BUILT_IN_RENDER.get(fx.getClass());
        if (own ? !builtIn : !mods) return false;
        double r = 0.15D * Math.abs(fx.particleScale) + 1.0D;
        if (!own) r += Math.max(Entity.mcc$get$width(fx), Entity.mcc$get$height(fx)) + 2.0D;
        double x = fx.mcc$x(), y = fx.mcc$y(), z = fx.mcc$z();
        double px = Entity.mcc$get$prevPosX(fx), py = Entity.mcc$get$prevPosY(fx), pz = Entity.mcc$get$prevPosZ(fx);
        if (!Double.isFinite(x + y + z + px + py + pz + r)) return false;
        return !frustum.isVisible(new net.minecraft.world.phys.AABB(Math.min(x, px) - r, Math.min(y, py) - r, Math.min(z, pz) - r,
                Math.max(x, px) + r, Math.max(y, py) + r, Math.max(z, pz) + r));
    }

    /**
     * Draws all particles; with a frustum, particles outside it are skipped ({@code cullBuiltIn}: those drawn by the built-in
     * renderers, {@code cullMods}: those drawn by mod code).
     */
    public void mcc$render(float partialTicks, float rx, float rxz, float rz, float ryz, float rxy, net.minecraft.client.renderer.culling.Frustum frustum,
            boolean cullBuiltIn, boolean cullMods) {
        // 1.7.10's EntityRenderer.renderWorld: the item lighting is off since the entities, then the lit layer, then the others. Those write no depth, so a
        // lit layer drawn after them would be drawn over those in front of it
        RenderContext.setLighting(false);
        mcc$litLayerState();
        mcc$renderLayers(3, 3, partialTicks, rx, rxz, rz, ryz, rxy, frustum, cullBuiltIn, cullMods);
        mcc$renderUnlit(partialTicks, rx, rxz, rz, ryz, rxy, frustum, cullBuiltIn, cullMods);
        RenderContext.setLighting(true);
    }

    /**
     * The GL state the old game entered the lit layer with: blending off (the block damage pass ended so), its additive function
     * still set, so that a particle switching blending on without a function adds its light.
     */
    public static void mcc$litLayerState() {
        RenderContext.setBlend(false);
        RenderContext.setBlendFunc(770, 1);
    }

    /**
     * 1.7.10's renderParticles loop: layers 0 to 2; with a coremod stepping it ({@code PARTICLE_NEXT_LAYER}) every list the hooks step to (a mod's layer 4
     * past the lit layer 3).
     */
    private void mcc$renderUnlit(float partialTicks, float rx, float rxz, float rz, float ryz, float rxy,
            net.minecraft.client.renderer.culling.Frustum frustum, boolean cullBuiltIn, boolean cullMods) {
        boolean stepped = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PARTICLE_NEXT_LAYER.active();
        int end = stepped ? fxLayers.length : 3;
        // 1.7.10's renderParticles: glAlphaFunc(GL_GREATER, 0.003921569F) before its layers, 0.1F after them; the lit layer is drawn at 0.1
        // (depth writing off and blending on for each of these layers, the other way round after it: see mcc$renderLayers)
        RenderContext.setAlphaFunc(516, org.kylebeep.legacyconnector.client.FaintParticles.LIMIT);
        // EntityRenderer: RenderHelper.disableStandardItemLighting() before these layers; lit, a flame had three quarters of its colour (#103)
        RenderContext.setLighting(false);
        RenderContext.setBlend(true); // as renderParticles does for its layers, whatever the lit layer left
        RenderContext.setBlendFunc(770, 771);
        for (int layer = 0; layer < end; layer = stepped ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.nextParticleLayer(layer) : layer + 1) {
            if (layer == 3) continue; // the lit layer is drawn by its own pass
            mcc$renderLayers(layer, layer, partialTicks, rx, rxz, rz, ryz, rxy, frustum, cullBuiltIn, cullMods);
        }
        RenderContext.setAlphaFunc(516, 0.1F);
        mcc$depthMask(true);
    }

    /** glDepthMask, for what goes through the layer's state and for what a particle draws with GL itself. */
    private static void mcc$depthMask(boolean on) {
        RenderContext.setDepthWrite(on);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(on);
    }

    /** The culling of the frame being drawn, for renderParticles / renderLitParticles (set by the layer's particle pass). */
    private static net.minecraft.client.renderer.culling.Frustum mcc$frameFrustum;
    private static boolean mcc$frameCullBuiltIn, mcc$frameCullMods;

    public static void mcc$beginFrame(net.minecraft.client.renderer.culling.Frustum frustum, boolean cullBuiltIn, boolean cullMods) {
        mcc$frameFrustum = frustum;
        mcc$frameCullBuiltIn = cullBuiltIn;
        mcc$frameCullMods = cullMods;
    }

    public static void mcc$endFrame() {
        mcc$frameFrustum = null;
    }

    /**
     * Whether a renderer class replaces renderParticles / renderLitParticles (a mod's own EffectRenderer put into
     * Minecraft.effectRenderer, such as DragonAPI's ThrottleableEffectRenderer, which draws its own lists and those of the
     * particle engines it delegates to): its particles are not in this renderer's layers, so the frame must call its methods.
     */
    private static final ClassValue<Boolean> mcc$OWN_RENDER = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "renderParticles", Entity.class, float.class) != EffectRenderer.class
                        || org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "renderLitParticles", Entity.class, float.class) != EffectRenderer.class;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether this renderer draws through its own renderParticles / renderLitParticles. */
    public boolean mcc$ownRender() {
        return mcc$OWN_RENDER.get(getClass());
    }

    private void mcc$renderLayers(int from, int to, float partialTicks, float rx, float rxz, float rz, float ryz, float rxy,
            net.minecraft.client.renderer.culling.Frustum frustum, boolean cullBuiltIn, boolean cullMods) {
        if (frustum == null) cullBuiltIn = cullMods = false;
        boolean cull = cullBuiltIn || cullMods;
        Tessellator t = Tessellator.mcc$get$instance();
        for (int layer = from; layer <= to; layer++) {
            List<EntityFX> list = fxLayers[layer];
            if (list.isEmpty()) continue;
            // the default of 1.7.10's switch: a layer a coremod adds draws from the particle sheet too, unless its hook binds another
            if (layer == 0 || layer > 3) RenderContext.bindTexture(TextureLocations.modern(particleTextures.getResourceDomain(), particleTextures.getResourcePath()));
            if (layer == 1 || layer == 2) RenderContext.bindTexture(TextureLocations.modern(BLOCKS.getResourceDomain(), BLOCKS.getResourcePath()));
            if (layer != 3) {
                RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F); // renderParticles reset the colour per layer: a particle's glColor tinted the next layers
                // renderParticles: glDepthMask(false) before each layer. With depth written, the see-through part of a puff cut a square out of those behind it
                mcc$depthMask(false);
                RenderContext.setBlend(true);
                RenderContext.setBlendFunc(770, 771);
            }
            if (layer != 3 && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PARTICLE_LAYER_TEXTURE.active())
                org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PARTICLE_LAYER_TEXTURE.fire(layer);
            List<EntityFX> snapshot = mcc$snapshot == null ? new ArrayList<>() : mcc$snapshot;
            var before = RenderContext.mark(); // each particle starts from here, also after one that failed
            mcc$snapshot = null; // a particle that draws particles itself gets a list of its own
            for (int i = 0, n = list.size(); i < n; i++) snapshot.add(list.get(i)); // (addAll copies through a new array)
            for (int i = 0, n = snapshot.size(); i < n; i++) {
                EntityFX fx = snapshot.get(i);
                if (fx == null) continue;
                try {
                    if (cull && mcc$culled(fx, frustum, cullBuiltIn, cullMods)) continue;
                    if (layer == 3) {
                        // lit particles bind their own texture and start/draw the Tessellator themselves
                        t.setBrightness(fx.getBrightnessForRender(partialTicks));
                        fx.renderParticle(t, partialTicks, rx, rxz, rz, ryz, rxy);
                        if (t.isDrawing) t.draw();
                        continue;
                    }
                    t.startDrawingQuads();
                    t.setBrightness(fx.getBrightnessForRender(partialTicks));
                    fx.renderParticle(t, partialTicks, rx, rxz, rz, ryz, rxy);
                    if (t.isDrawing) t.draw();
                } catch (RuntimeException | LinkageError e) {
                    RenderContext.back(before);
                    fx.setDead();
                }
            }
            snapshot.clear(); // else the last frame's particles hold the world they were in after it is left
            mcc$snapshot = snapshot;
            if (layer != 3) {
                RenderContext.setBlend(false);
                RenderContext.setDepthWrite(true);
            }
        }
    }

    /** 1.7.10: draws the unlit layers (0 to 2) facing the camera basis of ActiveRenderInfo. */
    public void renderParticles(Entity viewer, float partialTicks) {
        mcc$renderUnlit(partialTicks, ActiveRenderInfo.rotationX, ActiveRenderInfo.rotationXZ, ActiveRenderInfo.rotationZ,
                ActiveRenderInfo.rotationYZ, ActiveRenderInfo.rotationXY, mcc$frameFrustum, mcc$frameCullBuiltIn, mcc$frameCullMods);
    }

    /** 1.7.10: draws the lit layer (3), whose particles bind their own textures. */
    public void renderLitParticles(Entity viewer, float partialTicks) {
        mcc$renderLayers(3, 3, partialTicks, ActiveRenderInfo.rotationX, ActiveRenderInfo.rotationXZ, ActiveRenderInfo.rotationZ,
                ActiveRenderInfo.rotationYZ, ActiveRenderInfo.rotationXY, mcc$frameFrustum, mcc$frameCullBuiltIn, mcc$frameCullMods);
    }

    public void clearEffects(World world) {
        this.worldObj = world;
        for (List<EntityFX> list : fxLayers) list.clear();
    }

    /** The 64 digging particles of a broken block, unless the block draws its own (Block.addDestroyEffects). */
    public void addBlockDestroyEffects(int x, int y, int z, Block block, int meta) {
        World world = mcc$world();
        if (world == null || block == null || block.isAir(world, x, y, z) || block.addDestroyEffects(world, x, y, z, meta, this)) return;
        int n = 4;
        for (int i = 0; i < n; ++i) {
            for (int j = 0; j < n; ++j) {
                for (int k = 0; k < n; ++k) {
                    double px = x + (i + 0.5D) / n, py = y + (j + 0.5D) / n, pz = z + (k + 0.5D) / n;
                    addEffect(new EntityDiggingFX(world, px, py, pz, px - x - 0.5D, py - y - 0.5D, pz - z - 0.5D, block, meta)
                            .applyColourMultiplier(x, y, z));
                }
            }
        }
    }

    /** The same by legacy numeric block id (1.6.4). */
    public void addBlockDestroyEffects(int x, int y, int z, int id, int meta) {
        addBlockDestroyEffects(x, y, z, legacyconnector.v1_6_4.net.minecraft.util.Ids.blockOrAir(id), meta);
    }

    /** One digging particle on the given face of the block being mined. */
    public void addBlockHitEffects(int x, int y, int z, int side) {
        World world = mcc$world();
        if (world == null) return;
        Block block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() == Material.air) return;
        float f = 0.1F;
        double px = x + rand.nextDouble() * (block.getBlockBoundsMaxX() - block.getBlockBoundsMinX() - f * 2.0F) + f + block.getBlockBoundsMinX();
        double py = y + rand.nextDouble() * (block.getBlockBoundsMaxY() - block.getBlockBoundsMinY() - f * 2.0F) + f + block.getBlockBoundsMinY();
        double pz = z + rand.nextDouble() * (block.getBlockBoundsMaxZ() - block.getBlockBoundsMinZ() - f * 2.0F) + f + block.getBlockBoundsMinZ();
        switch (side) {
            case 0 -> py = y + block.getBlockBoundsMinY() - f;
            case 1 -> py = y + block.getBlockBoundsMaxY() + f;
            case 2 -> pz = z + block.getBlockBoundsMinZ() - f;
            case 3 -> pz = z + block.getBlockBoundsMaxZ() + f;
            case 4 -> px = x + block.getBlockBoundsMinX() - f;
            case 5 -> px = x + block.getBlockBoundsMaxX() + f;
            default -> {
            }
        }
        addEffect(new EntityDiggingFX(world, px, py, pz, 0.0D, 0.0D, 0.0D, block, world.getBlockMetadata(x, y, z), side)
                .applyColourMultiplier(x, y, z).multiplyVelocity(0.2F).multipleParticleScaleBy(0.6F));
    }

    /** Forge: lets the block draw its own hit particles (Block.addHitEffects) before the default ones. */
    public void addBlockHitEffects(int x, int y, int z, MovingObjectPosition target) {
        World world = mcc$world();
        if (world == null || target == null) return;
        Block block = world.getBlock(x, y, z);
        if (block != null && !block.addHitEffects(world, target, this)) addBlockHitEffects(x, y, z, target.sideHit);
    }

    /** Whether no legacy particle is alive (nothing to draw: the frame skips the draw setup and the buffer flush). */
    public boolean mcc$isEmpty() {
        for (List<EntityFX> list : fxLayers) if (!list.isEmpty()) return false;
        return true;
    }

    public String getStatistics() {
        int n = 0;
        for (List<EntityFX> list : fxLayers) n += list.size();
        // the particles of the game itself are in the modern engine; the game's one renderer counts them as well
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && mc.particleEngine != null && legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().effectRenderer == this)
            n += org.kylebeep.legacyconnector.core.client.ParticleCount.of(mc.particleEngine.countParticles());
        var count = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PARTICLE_COUNT;
        if (count.active() && count.replace(n, (Object) fxLayers) instanceof Number hooked) n = hooked.intValue();
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game != null && game.particleEngine != null) n += Integer.parseInt(game.particleEngine.countParticles()); // smoke and the like are drawn there
        return String.valueOf(n);
    }
}
