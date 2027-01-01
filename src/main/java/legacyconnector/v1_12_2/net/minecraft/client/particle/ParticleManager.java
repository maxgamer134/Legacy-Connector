package legacyconnector.v1_12_2.net.minecraft.client.particle;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * {@code Minecraft.effectRenderer}: the mods' particles, ticked with the client and drawn after the vanilla ones (see
 * {@code LegacyParticles1122}). Vanilla particles a mod spawns by id become modern particles; block break and hit effects are the modern
 * particle engine's.
 */
public class ParticleManager {
    public static final ResourceLocation PARTICLE_TEXTURES = new ResourceLocation("textures/particle/particles.png");
    private static final int MAX_PARTICLES = 16384;

    /**
     * Draws a particle that overrides {@code renderParticle} (its own BufferBuilder geometry), for the rendering shim to set: arguments are
     * the particle, partial ticks and 1.12's five camera rotation values in renderParticle's order. Unset, such particles are not drawn.
     */
    public interface CustomRenderer {
        void render(Particle particle, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY, float rotationXZ);
    }

    public static volatile CustomRenderer mcc$customRenderer;

    protected World world;

    /**
     * The particles by layer (0 to 3) and, second index, 0 with those that write no depth and 1 with the others: the store itself, so what a mod takes out of
     * a queue is not ticked or drawn any more.
     */
    public ArrayDeque<Particle>[][] fxLayers = mcc$queues();

    @SuppressWarnings("unchecked")
    private static ArrayDeque<Particle>[][] mcc$queues() {
        ArrayDeque<Particle>[][] layers = new ArrayDeque[4][2];
        for (var layer : layers) for (int j = 0; j < 2; j++) layer[j] = new ArrayDeque<>();
        return layers;
    }

    /** Phantom: what the particles' textures are bound with ({@link #mcc$get$renderer}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager renderer;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager mcc$renderer;

    /** The game's own manager is made before the texture manager is, so it is asked for when read. */
    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager mcc$get$renderer(ParticleManager m) {
        return m.mcc$renderer != null ? m.mcc$renderer : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
    }

    public static void mcc$set$renderer(ParticleManager m, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager value) {
        m.mcc$renderer = value;
    }
    /** Empty: the particles are in {@link #fxLayers}. The member stays for what links to it. */
    @Deprecated
    private final ArrayDeque<Particle> particles = new ArrayDeque<>();
    private final ArrayDeque<Particle> queue = new ArrayDeque<>();
    /**
     * The emitters mods put here themselves; {@link #emitParticleAtEntity} uses the modern engine's. The field was a Queue in 1.12.2 and a List in 1.8.9:
     * the object is both.
     */
    private final java.util.Queue<ParticleEmitter> particleEmitters = new java.util.LinkedList<>();
    private final Random rand = new Random();

    public ParticleManager() {
    }

    /** 1.12's constructor: a separate manager (mods draw particles of their own GUIs or worlds with one); textures are the shared ones. */
    public ParticleManager(World worldIn, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager rendererIn) {
        this.world = worldIn;
        this.mcc$renderer = rendererIn;
    }

    public void addEffect(Particle effect) {
        // a tile entity or entity renderer that spawns particles while it draws runs a second time in Iris's shadow pass
        if (effect == null || org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return;
        if (effect.mcc$putBack() && mcc$holds(effect)) return;
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.Client.PARTICLE_1122.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.Client.PARTICLE_1122.cancels(this, effect)) return;
        synchronized (queue) {
            queue.add(effect);
        }
    }

    /** 1.8.9's particle lists as handed out since the last update: every read of the field gave the same ones, so what a mod changed in one is seen in the next. */
    public Object mcc$layers;

    /** 1.8.9's view of the emitters. */
    @SuppressWarnings("unchecked")
    public List<ParticleEmitter> mcc$emitters() {
        return (List<ParticleEmitter>) particleEmitters;
    }

    private void mcc$updateEmitters() {
        if (particleEmitters.isEmpty()) return;
        List<ParticleEmitter> ended = new ArrayList<>();
        for (ParticleEmitter emitter : particleEmitters) {
            emitter.onUpdate();
            if (!emitter.isAlive()) ended.add(emitter);
        }
        particleEmitters.removeAll(ended);
    }

    public void updateEffects() {
        for (var layer : fxLayers) for (var particles : layer) mcc$tick(particles);
        try {
            mcc$updateEmitters();
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("running a particle emitter", e);
            particleEmitters.clear();
        }
        // what was spawned since the last tick is ticked from the next one on, as in both games
        synchronized (queue) {
            while (!queue.isEmpty()) {
                Particle p = queue.removeFirst();
                var particles = fxLayers[Math.max(0, Math.min(3, p.getFXLayer()))][p.shouldDisableDepth() ? 0 : 1];
                if (particles.size() >= MAX_PARTICLES) particles.removeFirst();
                particles.add(p);
            }
        }
        mcc$layers = null;
    }

    private static void mcc$tick(ArrayDeque<Particle> particles) {
        var it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            try {
                p.onUpdate();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Particles").debug("Legacy particle {} failed: {}", p.getClass().getName(), e.toString());
                p.setExpired();
            }
            if (!p.isAlive()) it.remove();
        }
    }

    public void clearEffects(World worldIn) {
        this.world = worldIn;
        particleEmitters.clear();
        for (var layer : fxLayers) for (var particles : layer) particles.clear();
        mcc$layers = null;
        synchronized (queue) {
            queue.clear();
        }
    }

    /** Whether the particle is drawn or waits to be. */
    public boolean mcc$holds(Particle particle) {
        for (var layer : fxLayers) for (var particles : layer) for (Particle p : particles) if (p == particle) return true;
        synchronized (queue) {
            for (Particle p : queue) if (p == particle) return true;
        }
        return false;
    }

    /** The particles of one queue of {@link #fxLayers}, copied: one that is drawn may add or take out others. */
    public List<Particle> mcc$queue(int layer, int index) {
        return new ArrayList<>(fxLayers[layer][index]);
    }

    /** All of them, layer by layer, those that write no depth first. */
    public List<Particle> mcc$particles() {
        List<Particle> all = new ArrayList<>();
        for (var layer : fxLayers) for (var particles : layer) all.addAll(particles);
        return all;
    }

    public String getStatistics() {
        int count = 0;
        for (var layer : fxLayers) for (var particles : layer) count += particles.size();
        return String.valueOf(count + mcc$modernCount());
    }

    /** The particles of the game itself are in the modern engine; the game's one manager counts them as well. */
    private int mcc$modernCount() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.particleEngine == null || legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().effectRenderer != this) return 0;
        return org.kylebeep.legacyconnector.core.client.ParticleCount.of(mc.particleEngine.countParticles());
    }

    /** A vanilla particle by its 1.12 id ({@code EnumParticleTypes.getParticleID()}); null for a kind that is drawn as the modern particle. */
    public Particle spawnEffectParticle(int particleId, double xCoord, double yCoord, double zCoord, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        IParticleFactory factory = particleTypes.get(particleId);
        if (factory != null) {
            Particle particle = factory.createParticle(particleId, world != null ? world : mcc$clientWorld(), xCoord, yCoord, zCoord, xSpeed, ySpeed, zSpeed, parameters);
            if (particle != null) {
                addEffect(particle);
                return particle;
            }
        }
        org.kylebeep.legacyconnector.v1_12_2.client.LegacyParticles1122.spawnVanilla(particleId, xCoord, yCoord, zCoord, xSpeed, ySpeed, zSpeed, parameters);
        return null;
    }

    public void addBlockDestroyEffects(BlockPos pos, IBlockState state) {
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
        if (modern != null) net.minecraft.client.Minecraft.getInstance().particleEngine.destroy(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), modern);
    }

    public void addBlockHitEffects(BlockPos pos, EnumFacing side) {
        if (side != null) net.minecraft.client.Minecraft.getInstance().particleEngine.crack(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), side.mcc$modern());
    }

    // ------------------------------------------------------------------ particle factories (area R1)

    /** Factories mods registered by id (registerParticle); they take precedence over the vanilla particle of that id. */
    private final java.util.Map<Integer, IParticleFactory> particleTypes = mcc$vanillaParticles();

    /** The game's own factories: a mod goes on with the particle it asked for (its block, its colour). Kinds without a class here stay the modern particle. */
    private static java.util.Map<Integer, IParticleFactory> mcc$vanillaParticles() {
        java.util.Map<Integer, IParticleFactory> made = new java.util.concurrent.ConcurrentHashMap<>();
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_NORMAL, new ParticleExplosion.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_SPLASH, new ParticleSplash.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_BUBBLE, new ParticleBubble.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_WAKE, new ParticleWaterWake.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_DROP, new ParticleRain.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SUSPENDED_DEPTH, new ParticleSuspendedTown.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.CRIT, new ParticleCrit.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.CRIT_MAGIC, new ParticleCrit.MagicFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL, new ParticleSmokeNormal.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, new ParticleSmokeLarge.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL, new ParticleSpell.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_INSTANT, new ParticleSpell.InstantFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_MOB, new ParticleSpell.MobFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_MOB_AMBIENT, new ParticleSpell.AmbientMobFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_WITCH, new ParticleSpell.WitchFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_ANGRY, new ParticleHeart.AngryVillagerFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY, new ParticleSuspendedTown.HappyVillagerFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.TOWN_AURA, new ParticleSuspendedTown.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.PORTAL, new ParticlePortal.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FLAME, new ParticleFlame.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.LAVA, new ParticleLava.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FOOTSTEP, new ParticleFootStep.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.CLOUD, new ParticleCloud.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.REDSTONE, new ParticleRedstone.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FALLING_DUST, new ParticleFallingDust.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SNOWBALL, new ParticleBreaking.SnowballFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SLIME, new ParticleBreaking.SlimeFactory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.HEART, new ParticleHeart.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.ITEM_CRACK, new ParticleBreaking.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_CRACK, new ParticleDigging.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_DUST, new ParticleBlockDust.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_HUGE, new ParticleExplosionHuge.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_LARGE, new ParticleExplosionLarge.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FIREWORKS_SPARK, new ParticleFirework.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.MOB_APPEARANCE, new ParticleMobAppearance.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.DRAGON_BREATH, new ParticleDragonBreath.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.END_ROD, new ParticleEndRod.Factory());
        vanilla(made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.DAMAGE_INDICATOR, new ParticleCrit.DamageIndicatorFactory());
        return made;
    }

    private static void vanilla(java.util.Map<Integer, IParticleFactory> made, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, IParticleFactory factory) {
        made.put(type.getParticleID(), factory);
    }

    /** Forge: the block's own hit effects (IBlock addHitEffects) are the modern engine's; the crack particles of the side that was hit. */
    public void addBlockHitEffects(BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target) {
        if (pos != null && target != null) addBlockHitEffects(pos, target.sideHit);
    }

    /** 1.12's particle emitter (crits, enchanted hits): the modern tracking emitter, 16 particles around the entity over three ticks. */
    public void emitParticleAtEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes particleTypes) {
        if (entityIn == null || particleTypes == null || entityIn.mcc$entity == null) return;
        var options = mcc$emitted(particleTypes);
        if (options != null) net.minecraft.client.Minecraft.getInstance().particleEngine.createTrackingEmitter(entityIn.mcc$entity, options);
    }

    private static net.minecraft.core.particles.ParticleOptions mcc$emitted(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type) {
        return type.mcc$added() ? type.mcc$modern(0.0D, 0.0D, 0.0D)
                : org.kylebeep.legacyconnector.v1_12_2.client.LegacyParticles1122.mcc$options(type.getParticleID());
    }

    /** The same for a number of ticks (a totem's particles). */
    public void emitParticleAtEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes particleTypes,
            int lifetime) {
        if (entityIn == null || particleTypes == null || entityIn.mcc$entity == null) return;
        var options = mcc$emitted(particleTypes);
        if (options != null) net.minecraft.client.Minecraft.getInstance().particleEngine.createTrackingEmitter(entityIn.mcc$entity, options, lifetime);
    }

    /** The modern particle engine draws the particles with the world; a mod's own render pass has nothing to add. */
    public void renderParticles(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, float partialTick) {
    }

    /** Likewise for the light-emitting particles. */
    public void renderLitParticles(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, float partialTick) {
    }

    public void registerParticle(int id, IParticleFactory particleFactory) {
        if (particleFactory != null) particleTypes.put(id, particleFactory);
    }

    private static World mcc$clientWorld() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        return level == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }
}
