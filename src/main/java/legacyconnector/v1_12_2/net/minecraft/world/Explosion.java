package legacyconnector.v1_12_2.net.minecraft.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/**
 * A 1.12.2 explosion, carried out by a modern one: {@link #doExplosionA} finds the blocks and hurts entities, {@link #doExplosionB}
 * breaks the blocks, plays the sound and spawns the particles (and fire). In a generation region nothing explodes. The modern one leads back to this
 * object ({@link #mcc$of}), so the events and everything it hits get it, as the original handed itself on.
 */
public class Explosion {
    private final boolean causesFire;
    private final boolean damagesTerrain;
    private final World world;
    private final double x;
    private final double y;
    private final double z;
    private final Entity exploder;
    private final float size;
    private final List<BlockPos> affectedBlockPositions = new ArrayList<>();
    private final Map<EntityPlayer, Vec3d> playerKnockbackMap = new java.util.HashMap<>();
    private final Vec3d position;
    private net.minecraft.world.level.Explosion modern;
    /** How many of the players the modern one pushed are in {@link #playerKnockbackMap}. */
    private int pushed;
    private static final org.kylebeep.legacyconnector.core.ExplosionViews<Explosion> VIEWS = new org.kylebeep.legacyconnector.core.ExplosionViews<>();

    public Explosion(World world, Entity entity, double x, double y, double z, float size, List<BlockPos> affectedPositions) {
        this(world, entity, x, y, z, size, false, true, affectedPositions);
    }

    public Explosion(World world, Entity entity, double x, double y, double z, float size, boolean causesFire, boolean damagesTerrain,
            List<BlockPos> affectedPositions) {
        this(world, entity, x, y, z, size, causesFire, damagesTerrain);
        if (affectedPositions != null) affectedBlockPositions.addAll(affectedPositions);
    }

    public Explosion(World world, Entity entity, double x, double y, double z, float size, boolean flaming, boolean damagesTerrain) {
        this.world = world;
        this.exploder = entity;
        this.size = size;
        this.x = x;
        this.y = y;
        this.z = z;
        this.causesFire = flaming;
        this.damagesTerrain = damagesTerrain;
        this.position = new Vec3d(x, y, z);
    }

    private Explosion(World world, Entity entity, net.minecraft.world.level.Explosion modern) {
        this(world, entity, modern.center().x, modern.center().y, modern.center().z, modern.radius(), false, modern.interactsWithBlocks());
        this.modern = modern;
        mcc$takeBlocks();
    }

    /** The one legacy object of an explosion of the modern level: the mod's own, or a view of it. */
    public static Explosion mcc$of(World world, Entity entity, net.minecraft.world.level.Explosion modern) {
        if (modern == null) return new Explosion(world, entity, 0, 0, 0, 0, false, false);
        Explosion known = VIEWS.get(modern);
        if (known != null) {
            if (known.modern == modern && known.affectedBlockPositions.isEmpty()) known.mcc$takeBlocks(); // made for its start, before it had found any
            return known;
        }
        var source = entity == null ? modern.getDirectSourceEntity() : null;
        Explosion made = new Explosion(world, source == null ? entity : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(source), modern);
        VIEWS.put(modern, made);
        return made;
    }

    /** Takes over the blocks the modern explosion has found. */
    public void mcc$takeBlocks() {
        affectedBlockPositions.clear();
        for (var p : modern.getToBlow()) affectedBlockPositions.add(BlockPos.mcc$of(p));
    }

    /** Hands the modern explosion the blocks that are listed here now: mods take some out and put others in. */
    public void mcc$giveBlocks() {
        List<net.minecraft.core.BlockPos> now = new ArrayList<>();
        for (BlockPos p : affectedBlockPositions) now.add(new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ()));
        if (now.equals(modern.getToBlow())) return;
        modern.clearToBlow();
        modern.getToBlow().addAll(now);
    }

    private net.minecraft.world.level.Explosion modern() {
        if (modern == null) {
            net.minecraft.world.level.Level level = world == null ? null : world.mcc$liveLevel();
            if (level == null) return null;
            var source = exploder == null ? null : exploder.mcc$modern();
            var interaction = damagesTerrain ? net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                    : net.minecraft.world.level.Explosion.BlockInteraction.KEEP;
            modern = new net.minecraft.world.level.Explosion(level, source, mcc$damage(level, source), null, x, y, z, size, causesFire, interaction,
                    net.minecraft.core.particles.ParticleTypes.EXPLOSION, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE);
            VIEWS.put(modern, this);
            mcc$giveBlocks();
        }
        return modern;
    }

    /** Null: the game's own damage. DamageSource.causeExplosionDamage asked {@link #getExplosivePlacedBy}, which a mod's explosion may answer itself. */
    private net.minecraft.world.damagesource.DamageSource mcc$damage(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity source) {
        if (getClass() == Explosion.class || !org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "getExplosivePlacedBy")) return null;
        var by = getExplosivePlacedBy();
        var attacker = by == null ? null : by.mcc$modern();
        return level.damageSources().explosion(source == null ? attacker : source, attacker);
    }

    /** The modern explosion carrying this one out (null without a live level); not a 1.12 method. */
    public net.minecraft.world.level.Explosion mcc$modern() {
        return modern();
    }

    /** Finds the blocks to destroy and hurts and pushes the entities in range. */
    public void doExplosionA() {
        var m = modern();
        if (m == null) return;
        m.explode();
        mcc$takeBlocks();
        mcc$takePushes();
    }

    private void mcc$takePushes() {
        if (modern == null || modern.getHitPlayers().size() == pushed) return;
        pushed = modern.getHitPlayers().size();
        for (var e : modern.getHitPlayers().entrySet()) {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(e.getKey());
            if (view instanceof EntityPlayer p) playerKnockbackMap.putIfAbsent(p, Vec3d.mcc$of(e.getValue()));
        }
    }

    /** Breaks the affected blocks (and sets fire), with the sound and particles. */
    public void doExplosionB(boolean spawnParticles) {
        var m = modern();
        if (m == null) return;
        mcc$giveBlocks();
        m.finalizeExplosion(spawnParticles);
        // the modern server leaves the sound to its explosion packet; the legacy one played it here
        var level = world == null ? null : world.mcc$liveLevel();
        if (level != null && !level.isClientSide) {
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.BLOCKS, 4.0F,
                    (1.0F + (level.random.nextFloat() - level.random.nextFloat()) * 0.2F) * 0.7F);
        }
    }

    public Map<EntityPlayer, Vec3d> getPlayerKnockbackMap() {
        mcc$takePushes(); // one a handler kept from an event is filled while the explosion goes on
        return playerKnockbackMap;
    }

    public EntityLivingBase getExplosivePlacedBy() {
        if (exploder instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityTNTPrimed tnt) return tnt.getTntPlacedBy();
        if (exploder instanceof EntityLivingBase living) return living;
        var m = modern;
        var indirect = m == null ? null : m.getIndirectSourceEntity();
        return indirect == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(indirect) instanceof EntityLivingBase l ? l : null;
    }

    public void clearAffectedBlockPositions() {
        affectedBlockPositions.clear();
        if (modern != null) modern.clearToBlow();
    }

    public List<BlockPos> getAffectedBlockPositions() {
        return affectedBlockPositions;
    }

    public Vec3d getPosition() {
        return position;
    }

    public float mcc$size() {
        return size;
    }

    public Entity mcc$exploder() {
        return exploder;
    }

    /** The explosion's random (1.12 used it for particles and block drops). */
    public final java.util.Random random = new java.util.Random();
}
