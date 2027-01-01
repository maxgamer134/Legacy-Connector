package legacyconnector.v1_7_10.net.minecraft.world;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;

/**
 * A 1.7.10 explosion. {@link World#newExplosion} hands out one that has happened; one a mod makes itself ({@code new Explosion(...)}, or a subclass
 * with its own rules) is carried out by the modern game: {@link #doExplosionA} finds the blocks and hurts and pushes the entities,
 * {@link #doExplosionB} breaks the blocks, sets fire and plays the sound. The mod may change the flags and the block list in between. The modern one
 * leads back to this object ({@link #mcc$of}), so the events and everything it hits get it, as the original handed itself on.
 */
public class Explosion {
    public boolean isFlaming;
    public boolean isSmoking = true;
    public double explosionX;
    public double explosionY;
    public double explosionZ;
    public Entity exploder;
    public float explosionSize;
    public List affectedBlockPositions = new ArrayList();
    public World worldObj;
    public java.util.Map field_77288_k = new java.util.HashMap();

    public Explosion(World world, Entity exploder, double x, double y, double z, float size) {
        this.worldObj = world;
        this.exploder = exploder;
        this.explosionX = x;
        this.explosionY = y;
        this.explosionZ = z;
        this.explosionSize = size;
    }

    private static final org.kylebeep.legacyconnector.core.ExplosionViews<Explosion> VIEWS = new org.kylebeep.legacyconnector.core.ExplosionViews<>();

    /** The one legacy object of an explosion of the modern level: the mod's own, or a view of it. */
    public static Explosion mcc$of(World world, net.minecraft.world.level.Explosion modern) {
        Explosion known = VIEWS.get(modern);
        if (known != null) {
            if (known.affectedBlockPositions.isEmpty()) known.mcc$hit(modern); // made for its start, before it had found any
            return known;
        }
        var source = modern.getDirectSourceEntity();
        var center = modern.center();
        Explosion made = new Explosion(world, source == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(source), center.x, center.y, center.z,
                modern.radius());
        made.isSmoking = modern.interactsWithBlocks();
        made.mcc$hit(modern);
        VIEWS.put(modern, made);
        return made;
    }

    /** The modern explosion that carries this one out, with {@code blocks} listed; null: nothing explodes here. */
    public net.minecraft.world.level.Explosion mcc$modern(List<net.minecraft.core.BlockPos> blocks) {
        var level = worldObj == null ? null : worldObj.mcc$liveLevel();
        if (level == null) return null; // a generation region or a world without a level: nothing explodes
        var source = exploder == null ? null : exploder.mcc$entity();
        var modern = new net.minecraft.world.level.Explosion(level, source, mcc$damage(level, source), null, explosionX, explosionY, explosionZ, explosionSize,
                isFlaming, isSmoking ? net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY : net.minecraft.world.level.Explosion.BlockInteraction.KEEP,
                net.minecraft.core.particles.ParticleTypes.EXPLOSION, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE);
        modern.getToBlow().addAll(blocks);
        VIEWS.put(modern, this);
        return modern;
    }

    /** Null: the game's own damage. DamageSource.setExplosionSource asked {@link #getExplosivePlacedBy}, which a mod's explosion may answer itself. */
    private net.minecraft.world.damagesource.DamageSource mcc$damage(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity source) {
        if (getClass() == Explosion.class || !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "getExplosivePlacedBy")) return null;
        var by = getExplosivePlacedBy();
        var attacker = by == null ? null : by.mcc$entity();
        return level.damageSources().explosion(source == null ? attacker : source, attacker);
    }

    /** Takes over the blocks the modern explosion has found, beside those a mod had listed. */
    public void mcc$takeBlocks(List<net.minecraft.core.BlockPos> found) {
        java.util.Set<Object> known = new java.util.HashSet<>(affectedBlockPositions);
        for (var p : found) {
            var position = new ChunkPosition(p.getX(), p.getY(), p.getZ());
            if (known.add(position)) affectedBlockPositions.add(position);
        }
    }

    /** Hands the modern explosion the blocks that are listed here now: mods take some out and put others in. */
    public void mcc$giveBlocks(List<net.minecraft.core.BlockPos> to) {
        List<net.minecraft.core.BlockPos> now = new ArrayList<>();
        for (Object o : affectedBlockPositions) if (o instanceof ChunkPosition p) now.add(new net.minecraft.core.BlockPos(p.chunkPosX, p.chunkPosY, p.chunkPosZ));
        if (now.equals(to)) return;
        to.clear();
        to.addAll(now);
    }

    /** Takes over what a modern explosion hit: its blocks and the push each player got. */
    void mcc$hit(net.minecraft.world.level.Explosion modern) {
        mcc$takeBlocks(modern.getToBlow());
        for (var e : modern.getHitPlayers().entrySet()) {
            var player = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(e.getKey());
            var push = e.getValue();
            if (player != null) field_77288_k.put(player, legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(push.x, push.y, push.z));
        }
    }

    /** Finds the blocks to destroy ({@link #affectedBlockPositions}) and hurts and pushes the entities in range. */
    public void doExplosionA() {
        var modern = mcc$modern(new ArrayList<>());
        if (modern == null) return;
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.explode(this, modern);
        mcc$hit(modern);
    }

    /** Breaks the listed blocks and sets fire, with the sound and (on the client) the particles. */
    public void doExplosionB(boolean spawnParticles) {
        List<net.minecraft.core.BlockPos> blocks = new ArrayList<>();
        mcc$giveBlocks(blocks);
        var modern = mcc$modern(blocks);
        if (modern == null) return;
        // the modern explosion plays its sound on the client only (the server's own explosions send a packet); 1.7.10's server told everyone near
        var level = worldObj.mcc$liveLevel();
        if (!level.isClientSide()) {
            level.playSound(null, explosionX, explosionY, explosionZ, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 4.0F,
                    (1.0F + (level.random.nextFloat() - level.random.nextFloat()) * 0.2F) * 0.7F);
        }
        modern.finalizeExplosion(spawnParticles);
    }

    /** Player -> knockback vector (Vec3) of the blast. */
    public java.util.Map func_77277_b() {
        return field_77288_k;
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase getExplosivePlacedBy() {
        if (exploder != null && exploder.mcc$entity() instanceof net.minecraft.world.entity.item.PrimedTnt tnt && tnt.getOwner() != null) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(tnt.getOwner()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase by ? by : null;
        }
        if (exploder instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed tnt) return tnt.getTntPlacedBy();
        return exploder instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living ? living : null;
    }

    /** The rays per side of the cube an explosion is made with. */
    private int field_77289_h = 16;
    private java.util.Random explosionRNG = new java.util.Random();
}
