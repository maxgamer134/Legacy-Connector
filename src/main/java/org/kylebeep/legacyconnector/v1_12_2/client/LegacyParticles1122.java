package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** Ticks the 1.12.2 mods' particles with the client and draws them right after the vanilla particles. */
public final class LegacyParticles1122 {
    private LegacyParticles1122() {}

    private static final java.util.Map<Class<?>, Boolean> CUSTOM = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(LegacyParticles1122::onTick);
        NeoForge.EVENT_BUS.addListener(LegacyParticles1122::onRender);
    }

    private static ParticleManager effects() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().effectRenderer;
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!effects().mcc$particles().isEmpty()) effects().clearEffects(null);
            return;
        }
        if (!mc.isPaused() && org.kylebeep.legacyconnector.core.WorldRuns.now(mc.level)) effects().updateEffects();
    }

    /** Whether the particle's class draws itself (overrides renderParticle below the shim). */
    private static boolean custom(Class<?> cls) {
        return CUSTOM.computeIfAbsent(cls, c -> {
            for (Class<?> k = c; k != null && k != Particle.class; k = k.getSuperclass()) {
                for (var m : k.getDeclaredMethods()) if (m.getName().equals("renderParticle") && m.getParameterCount() == 8) return true;
            }
            return false;
        });
    }

    private static final boolean CULL_BUILT_IN = org.kylebeep.legacyconnector.core.LegacyConfig.perfCullLegacyParticles();
    /** Mod particles drawing themselves are culled by a box around the particle only on request (beams reach far from it). */
    private static final boolean CULL_MODS = org.kylebeep.legacyconnector.core.LegacyConfig.perfCullModParticles();
    /** The corners of the default quad handed to RenderContext.quad, which copies them (render thread only). */
    private static final double[][] QUAD = new double[4][7];

    private static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (effects().mcc$particles().isEmpty()) return;
        var camera = event.getCamera();
        var cam = camera.getPosition();
        var look = camera.getLookVector();
        Particle.cameraViewDir = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(look.x(), look.y(), look.z());
        // 1.12's ActiveRenderInfo camera basis, in the order renderParticle takes it
        double yaw = Math.toRadians(camera.getYRot());
        double pitch = Math.toRadians(camera.getXRot());
        float rx = (float) Math.cos(yaw);
        float rz = (float) Math.sin(yaw);
        float ryz = (float) (-rz * Math.sin(pitch));
        float rxy = (float) (rx * Math.sin(pitch));
        float rxz = (float) Math.cos(pitch);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var origin = WorldFrame1122.origin(camera, partial);
        WorldFrame1122.tell(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getRenderManager(), origin);
        var pose = event.getPoseStack();
        pose.pushPose();
        WorldFrame1122.toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, buffers, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                RenderContext.KIND_PARTICLES);
        try {
            var frustum = event.getFrustum();
            boolean cullBuiltIn = CULL_BUILT_IN && frustum != null, cullMods = CULL_MODS && frustum != null;
            double[][] v = QUAD;
            Boolean litPass = null;
            var sheet = org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.modern("minecraft", "textures/particle/particles.png");
            RenderContext.bindTexture(sheet);
            for (int[] queue : DRAW_ORDER) {
                int layer = queue[0];
                var particles = effects().mcc$queue(layer, queue[1]);
                if (particles.isEmpty()) continue;
                boolean lit = layer == 3;
                if (litPass == null || litPass != lit) passState(lit);
                litPass = lit;
                // renderLitParticles set nothing per queue and bound no texture
                var texture = layer == 1 ? net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS : sheet;
                if (!lit) {
                    queueState(queue[1]);
                    RenderContext.bindTexture(texture);
                }
                var before = RenderContext.mark(); // each particle starts from here, also after one that failed
                for (Particle p : particles) {
                    try {
                        if (custom(p.getClass())) {
                            if (cullMods && p.mcc$outside(frustum, true)) continue;
                            ParticleManager.CustomRenderer r = ParticleManager.mcc$customRenderer;
                            if (r != null) r.render(p, partial, rx, rxz, rz, ryz, rxy);
                            RenderContext.bindTexture(texture);
                            continue;
                        }
                        if (cullBuiltIn && p.mcc$outside(frustum, false)) continue;
                        if (layer != 0) {
                            // a sprite of the block atlas (or a self-drawing layer): the default renderParticle with the atlas bound
                            ParticleManager.CustomRenderer r = ParticleManager.mcc$customRenderer;
                            if (r != null) r.render(p, partial, rx, rxz, rz, ryz, rxy);
                            RenderContext.bindTexture(texture);
                            continue;
                        }
                        double[][] q = p.mcc$defaultQuad(partial, rx, rxz, rz, ryz, rxy);
                        int light = p.getBrightnessForRender(partial);
                        int argb = p.mcc$argb();
                        for (int i = 0; i < 4; i++) {
                            double[] c = v[i], from = q[i];
                            c[0] = from[0];
                            c[1] = from[1];
                            c[2] = from[2];
                            c[3] = from[3];
                            c[4] = from[4];
                            c[5] = argb;
                            c[6] = light;
                        }
                        RenderContext.quad(v, 0.0F, 1.0F, 0.0F);
                    } catch (RuntimeException | LinkageError e) {
                        RenderContext.back(before);
                        p.setExpired();
                    }
                }
            }
        } finally {
            RenderContext.resetState();
            RenderContext.end();
            pose.popPose();
        }
        buffers.endBatch();
    }

    /**
     * 1.12.2's order of the queues (layer, second index): renderLitParticles (layer 3) ran before renderParticles (layers 0 to 2), each layer
     * first the queue that writes no depth.
     */
    static final int[][] DRAW_ORDER = {{3, 0}, {3, 1}, {0, 0}, {0, 1}, {1, 0}, {1, 1}, {2, 0}, {2, 1}};

    /**
     * The GL state 1.12.2 entered a pass with, set once: what a particle switches lasts into the next ones. Never lit. The lit pass came with blending
     * off, the block damage pass's additive function, depth writes and GL_GREATER 0.1F; renderParticles blended at GL_GREATER 0.003921569F.
     */
    static void passState(boolean lit) {
        RenderContext.setLighting(false);
        RenderContext.setBlend(!lit);
        RenderContext.setBlendFunc(770, lit ? 1 : 771);
        RenderContext.setAlphaFunc(516, lit ? 0.1F : org.kylebeep.legacyconnector.client.FaintParticles.LIMIT);
        if (lit) RenderContext.setDepthWrite(true);
    }

    /** The start of one of renderParticles' queues: the first writes no depth, the second does; white. */
    static void queueState(int index) {
        RenderContext.setDepthWrite(index == 1);
        RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    static void onRegisterProviders(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpecial(org.kylebeep.legacyconnector.v1_12_2.bridge.AddedParticle1122.TYPE, (added, level, x, y, z, vx, vy, vz) -> {
            spawnAdded(effects(), added, x, y, z, vx, vy, vz);
            return null; // the legacy manager ticks and draws it
        });
    }

    /** What 1.12.2's RenderGlobal did with a particle in range: the manager makes it with the factory of its number. */
    static void spawnAdded(ParticleManager manager, org.kylebeep.legacyconnector.v1_12_2.bridge.AddedParticle1122 added, double x, double y, double z,
            double vx, double vy, double vz) {
        manager.spawnEffectParticle(added.id(), x, y, z, vx, vy, vz, added.argumentArray());
    }

    /** A vanilla particle by its 1.12 {@code EnumParticleTypes} id, as the modern particle with the same look. */
    public static void spawnVanilla(int id, double x, double y, double z, double vx, double vy, double vz, int... params) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        ParticleOptions options = options(id, vx, vy, vz, params);
        if (options == null) return;
        if (id == 30) {
            vx = vy = vz = 0.0D; // the colour was passed as the speed
        }
        level.addParticle(options, x, y, z, vx, vy, vz);
    }

    /** The modern particle of a 1.12 {@code EnumParticleTypes} id (no speed or parameters), or null. */
    public static ParticleOptions mcc$options(int id) {
        return options(id, 0.0D, 0.0D, 0.0D, new int[0]);
    }

    private static ParticleOptions options(int id, double vx, double vy, double vz, int[] params) {
        return switch (id) {
            case 0 -> ParticleTypes.POOF;
            case 1 -> ParticleTypes.EXPLOSION;
            case 2 -> ParticleTypes.EXPLOSION_EMITTER;
            case 3 -> ParticleTypes.FIREWORK;
            case 4 -> ParticleTypes.BUBBLE;
            case 5 -> ParticleTypes.SPLASH;
            case 6 -> ParticleTypes.FISHING;
            case 7 -> ParticleTypes.UNDERWATER;
            case 9 -> ParticleTypes.CRIT;
            case 10 -> ParticleTypes.ENCHANTED_HIT;
            case 11 -> ParticleTypes.SMOKE;
            case 12 -> ParticleTypes.LARGE_SMOKE;
            case 13 -> ParticleTypes.EFFECT;
            case 14 -> ParticleTypes.INSTANT_EFFECT;
            case 15, 16 -> net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, (float) vx, (float) vy, (float) vz);
            case 17 -> ParticleTypes.WITCH;
            case 18 -> ParticleTypes.DRIPPING_WATER;
            case 19 -> ParticleTypes.DRIPPING_LAVA;
            case 20 -> ParticleTypes.ANGRY_VILLAGER;
            case 21 -> ParticleTypes.HAPPY_VILLAGER;
            case 8, 22 -> ParticleTypes.MYCELIUM; // one particle class in 1.12.2 (EnumParticleTypes has the same pair)
            case 23 -> ParticleTypes.NOTE;
            case 24 -> ParticleTypes.PORTAL;
            case 25 -> ParticleTypes.ENCHANT;
            case 26 -> ParticleTypes.FLAME;
            case 27 -> ParticleTypes.LAVA;
            case 29 -> ParticleTypes.CLOUD;
            case 30 -> new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(vx == 0.0D ? 1.0F : (float) vx, (float) vy, (float) vz), 1.0F);
            case 31, 32 -> ParticleTypes.ITEM_SNOWBALL;
            case 33 -> ParticleTypes.ITEM_SLIME;
            case 34 -> ParticleTypes.HEART;
            case 36 -> item(params);
            case 37, 38, 46 -> block(id == 46 ? ParticleTypes.FALLING_DUST : ParticleTypes.BLOCK, params);
            case 39 -> ParticleTypes.RAIN;
            case 41 -> ParticleTypes.ELDER_GUARDIAN;
            case 42 -> ParticleTypes.DRAGON_BREATH;
            case 43 -> ParticleTypes.END_ROD;
            case 44 -> ParticleTypes.DAMAGE_INDICATOR;
            case 45 -> ParticleTypes.SWEEP_ATTACK;
            case 47 -> ParticleTypes.TOTEM_OF_UNDYING;
            case 48 -> ParticleTypes.SPIT;
            default -> null;
        };
    }

    private static ParticleOptions item(int[] params) {
        if (params == null || params.length == 0) return null;
        var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getItemById(params[0]);
        if (item == null) return null;
        var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, 1, params.length > 1 ? params[1] : 0));
        return stack.isEmpty() ? null : new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, stack);
    }

    private static ParticleOptions block(net.minecraft.core.particles.ParticleType<net.minecraft.core.particles.BlockParticleOption> type, int[] params) {
        if (params == null || params.length == 0) return null;
        var state = legacyconnector.v1_12_2.net.minecraft.block.Block.getStateById(params[0]);
        var modern = state == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
        return modern == null ? null : new net.minecraft.core.particles.BlockParticleOption(type, modern);
    }
}
