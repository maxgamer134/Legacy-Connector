package legacyconnector.v1_12_2.net.minecraft.pathfinding;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

/**
 * A mob's navigation: a view of the modern path navigation of the mob (the modern mob ticks it). Mods' own subclasses keep working
 * through the same calls; their custom node processors are not used (the modern pathfinder finds the paths).
 */
public abstract class PathNavigate {
    protected EntityLiving entity;
    protected World world;
    protected Path currentPath;
    protected double speed;
    protected int totalTicks;
    protected NodeProcessor nodeProcessor;
    protected PathFinder pathFinder;
    protected int ticksAtLastPos;
    protected Vec3d lastPosCheck = Vec3d.ZERO;
    protected Vec3d timeoutCachedNode = Vec3d.ZERO;
    protected long timeoutTimer;
    protected long lastTimeoutCheck;
    protected double timeoutLimit;
    protected float maxDistanceToWaypoint = 0.5F;
    protected boolean tryUpdatePath;
    protected long lastTimeUpdated;
    protected BlockPos targetPos;

    public PathNavigate(EntityLiving entity, World world) {
        this.entity = entity;
        this.world = world;
        try {
            this.pathFinder = getPathFinder();
        } catch (RuntimeException | LinkageError e) {
            // a mod's path finder needing state its constructor sets later: the modern pathfinder finds the paths
        }
    }

    /** The 1.12 path finder (a walking one by default); a mod's override makes this navigator find its paths with it. */
    protected PathFinder getPathFinder() {
        if (nodeProcessor == null) {
            nodeProcessor = new WalkNodeProcessor();
            nodeProcessor.setCanEnterDoors(true);
        }
        return new PathFinder(nodeProcessor);
    }

    /** Whether a mod's own path finder finds this navigator's paths (it overrides {@code getPathFinder}). */
    protected final boolean mcc$customPathing() {
        return pathFinder != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "getPathFinder");
    }

    private World mcc$world() {
        World w = entity == null ? null : Entity.mcc$get$world(entity);
        return w != null ? w : world;
    }

    /** A path found by the mod's own path finder, or null (no path, or the finder failed); on the way there already it is the path of now. */
    private Path mcc$findCustom(BlockPos pos, Entity target) {
        World w = mcc$world();
        if (w == null || !canNavigate()) return null;
        try {
            BlockPos to = target != null ? new BlockPos(target) : pos;
            Path now = getPath();
            if (now != null && !now.isFinished() && to.equals(targetPos)) return now;
            targetPos = to;
            float range = getPathSearchRange();
            Path path = target != null ? pathFinder.findPath(w, entity, target, range) : pathFinder.findPath(w, entity, pos, range);
            return path;
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.failed(getClass(), "path finding", e);
            return null;
        }
    }

    protected final PathNavigation mcc$nav() {
        return entity != null && entity.mcc$entity instanceof Mob m ? m.getNavigation() : null;
    }

    /** The value of {@link #currentPath} the game's navigation and this one last agreed on. */
    private Path mcc$handed;
    /** The value of {@link #speed} the game's navigation got last from this one. */
    private double mcc$speedHanded;

    /**
     * 1.12.2 walked the path in {@code currentPath}; here the game's navigation walks. A mod's navigator may set the field itself (a {@code setPath} that
     * does not call the one it overrides): that path is handed to the game's navigation, and a cleared field stops it. Else the field follows what the game
     * walks. 1.12.2 also read {@code speed} at every step: a mod's {@code setPath} may note it only after the path, and a look at the path in between
     * (its {@code removeSunnyPath}) had handed the way over at the old speed, at first none.
     */
    public final void mcc$sync() {
        var nav = mcc$nav();
        if (nav == null) return;
        Path own = currentPath;
        if (own != mcc$handed) {
            mcc$handed = own;
            if (own == null) nav.stop();
            else mcc$game(() -> nav.moveTo(own.mcc$modern(), speed));
        } else if ((own == null ? null : own.mcc$modern()) != nav.getPath()) {
            currentPath = mcc$handed = Path.mcc$of(nav.getPath());
        }
        if (speed != mcc$speedHanded) {
            mcc$speedHanded = speed;
            nav.setSpeedModifier(speed);
        }
    }

    /** Runs a mod's onUpdateNavigation override (the modern mob ticks the vanilla navigation itself). */
    public final void mcc$tickCustom() {
        try {
            if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "onUpdateNavigation")) onUpdateNavigation();
        } catch (RuntimeException | LinkageError e) {
            // a custom navigator reaching an API the layer lacks: the modern navigation still moves the mob
        }
    }

    /** What a mod's own navigator says to whether the mob can follow its path right now; null: the navigator is the game's in this. */
    public final Boolean mcc$canNavigate() {
        if (mcc$ownFails || !org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "canNavigate")) return null;
        try {
            return canNavigate();
        } catch (RuntimeException | LinkageError e) {
            mcc$ownFails = true;
            org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.failed(getClass(), "canNavigate", e);
            return null;
        }
    }

    private boolean mcc$ownFails;
    private net.minecraft.world.level.pathfinder.Path mcc$followed;

    /** Follows the path of the mob as a mod's own navigator does it; false: the navigator is the game's in this. */
    public final boolean mcc$follow() {
        if (mcc$ownFails || !mcc$followsItself()) return false;
        var nav = mcc$nav();
        var path = nav == null ? null : nav.getPath();
        if (path == null) return false;
        try {
            totalTicks++;
            mcc$readRefresh(nav);
            mcc$sync();
            if (mcc$followed != path) { // 1.12.2 noted the start when the path was set
                mcc$followed = path;
                ticksAtLastPos = totalTicks;
                lastPosCheck = getEntityPosition();
            }
            pathFollow();
            mcc$sync();
            return true;
        } catch (RuntimeException | LinkageError e) {
            mcc$ownFails = true;
            org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.failed(getClass(), "pathFollow", e);
            return false;
        }
    }

    public void setSpeed(double speed) {
        this.speed = speed;
        var nav = mcc$nav();
        if (nav != null) nav.setSpeedModifier(speed);
    }

    public float getPathSearchRange() {
        return entity == null ? 16.0F : (float) entity.getEntityAttribute(legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.FOLLOW_RANGE).getAttributeValue();
    }

    /** Whether a refresh waits for its turn. The game keeps the same note and does the late refresh itself, on a changed block too. */
    public boolean canUpdatePathOnTimeout() {
        mcc$readRefresh(mcc$nav());
        return tryUpdatePath;
    }

    private void mcc$readRefresh(net.minecraft.world.entity.ai.navigation.PathNavigation nav) {
        if (nav == null) return;
        tryUpdatePath = nav.hasDelayedRecomputation;
        lastTimeUpdated = nav.timeLastRecompute;
    }

    public void updatePath() {
        var nav = mcc$nav();
        if (nav == null) return;
        nav.recomputePath(); // at most one search in 20 ticks, the rest wait: the same rule
        mcc$readRefresh(nav);
    }

    public Path getPathToXYZ(double x, double y, double z) {
        return getPathToPos(new BlockPos(x, y, z));
    }

    public Path getPathToPos(BlockPos pos) {
        if (pos != null && mcc$customPathing()) return mcc$findCustom(pos, null);
        var nav = mcc$nav();
        // accuracy 0: 1.12 pathed to the target's own block. With the modern default of 1 a mob stops a block short, outside a small
        // mob's melee reach, and stands there staring
        return nav == null || pos == null ? null : Path.mcc$of(org.kylebeep.legacyconnector.core.entity.OldPaths.orNoneThere(mcc$game(() -> nav.createPath(pos.mcc$modern(), 0))));
    }

    public Path getPathToEntityLiving(Entity target) {
        if (target != null && mcc$customPathing()) return mcc$findCustom(null, target);
        var nav = mcc$nav();
        return nav == null || target == null || target.mcc$entity == null ? null : Path.mcc$of(org.kylebeep.legacyconnector.core.entity.OldPaths.orNoneThere(mcc$game(() -> nav.createPath(target.mcc$entity, 0))));
    }

    public boolean tryMoveToXYZ(double x, double y, double z, double speed) {
        boolean goes = setPath(getPathToXYZ(x, y, z), speed);
        mcc$sync();
        return goes;
    }

    public boolean tryMoveToEntityLiving(Entity target, double speed) {
        Path path = getPathToEntityLiving(target);
        boolean goes = path != null && setPath(path, speed);
        mcc$sync();
        return goes;
    }

    /** The mob takes this path. The game's navigation holds it and cuts it at the sun; a mod's {@link #removeSunnyPath} does its part here. */
    public boolean setPath(Path path, double speed) {
        var nav = mcc$nav();
        if (nav == null) {
            currentPath = path;
            return false;
        }
        if (path == null) {
            currentPath = mcc$handed = null;
            return mcc$game(() -> nav.moveTo((net.minecraft.world.level.pathfinder.Path) null, speed));
        }
        boolean goes = mcc$game(() -> nav.moveTo(path.mcc$modern(), speed));
        var taken = nav.getPath(); // the one it was on when that is the same, with the way it has gone
        currentPath = mcc$handed = taken == path.mcc$modern() ? path : Path.mcc$of(taken);
        if (taken != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "removeSunnyPath")) {
            removeSunnyPath();
            if (currentPath == null || currentPath.getCurrentPathLength() <= 0) return false;
        }
        if (goes) this.speed = speed;
        return goes;
    }

    private boolean mcc$toGame;

    /** This navigator asks the game's navigation itself right now, which then does not ask back. */
    public final boolean mcc$toGame() {
        return mcc$toGame;
    }

    private <T> T mcc$game(java.util.function.Supplier<T> call) {
        boolean before = mcc$toGame;
        mcc$toGame = true;
        try {
            return call.get();
        } finally {
            mcc$toGame = before;
        }
    }

    private boolean mcc$overrides(String method, Class<?>... params) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), method, params);
    }

    private boolean mcc$followsItself() {
        return mcc$overrides("pathFollow") || mcc$overrides("getEntityPosition") || mcc$overrides("checkForStuck", Vec3d.class)
                || mcc$overrides("isDirectPathBetweenPoints", Vec3d.class, Vec3d.class, int.class, int.class, int.class);
    }

    /**
     * Whether a mod's navigator has a say in where the mob goes or how it is sent there. The host's navigation then sends every way through it
     * ({@code HostNavigations1122}), also those of the game's own goals.
     */
    public final boolean mcc$choosesWays() {
        return mcc$customPathing() || mcc$overrides("getPathToPos", BlockPos.class) || mcc$overrides("getPathToEntityLiving", Entity.class)
                || mcc$overrides("tryMoveToXYZ", double.class, double.class, double.class, double.class)
                || mcc$overrides("tryMoveToEntityLiving", Entity.class, double.class)
                || mcc$overrides("setPath", Path.class, double.class) || mcc$overrides("removeSunnyPath");
    }

    public Path getPath() {
        mcc$sync();
        return currentPath;
    }

    /** One step along the path. The mob takes it itself before its tasks run, so only a call from elsewhere takes one more. */
    public void onUpdateNavigation() {
        var nav = mcc$nav();
        if (nav != null && !entity.mcc$inAiStep()) nav.tick();
    }

    public boolean noPath() {
        mcc$sync();
        var nav = mcc$nav();
        return nav == null || nav.isDone();
    }

    /** Vanilla's hook for path debugging (empty in the shipped game; mods override it to show their paths). */
    protected void debugPathFinding() {
    }

    public void clearPath() {
        var nav = mcc$nav();
        if (nav != null) nav.stop();
        currentPath = mcc$handed = null;
    }

    public boolean canEntityStandOnPos(BlockPos pos) {
        var nav = mcc$nav();
        return nav != null && nav.isStableDestination(pos.mcc$modern());
    }

    public BlockPos getTargetPos() {
        var nav = mcc$nav();
        var t = nav == null ? null : nav.getTargetPos();
        return t == null ? null : BlockPos.mcc$of(t);
    }

    protected boolean isInLiquid() {
        return entity != null && (entity.isInWater() || entity.isInLava());
    }

    protected boolean canNavigate() {
        return true;
    }

    public NodeProcessor getNodeProcessor() {
        return nodeProcessor;
    }

    /** Where the mob stands for path following (its feet). */
    protected Vec3d getEntityPosition() {
        return entity == null ? Vec3d.ZERO : new Vec3d(entity.mcc$x(), entity.mcc$y(), entity.mcc$z());
    }

    /** Whether the mob can walk straight between two points (subclasses check the blocks; none by default). */
    protected boolean isDirectPathBetweenPoints(Vec3d posVec31, Vec3d posVec32, int sizeX, int sizeY, int sizeZ) {
        return false;
    }

    private float mcc$heightRequirement = Float.NaN;

    /** 1.8: how near counts as reached, a factor of the mob's squared width. 1.9 made it a distance; a navigator that never sets it follows that rule. */
    public void setHeightRequirement(float requirement) {
        this.mcc$heightRequirement = requirement;
    }

    /** The 1.12 path following: skips reached and directly reachable points of the current path, then checks for being stuck. */
    protected void pathFollow() {
        Path path = getPath();
        if (path == null || entity == null) return;
        Vec3d pos = getEntityPosition();
        int end = path.getCurrentPathLength();
        for (int j = path.getCurrentPathIndex(); j < path.getCurrentPathLength(); ++j) {
            if (path.getPathPointFromIndex(j).y != Math.floor(pos.y)) {
                end = j;
                break;
            }
        }
        float width = Entity.mcc$get$width(entity);
        maxDistanceToWaypoint = width > 0.75F ? width / 2.0F : 0.75F - width / 2.0F;
        if (Float.isNaN(mcc$heightRequirement) && !path.isFinished()) {
            Vec3d current = path.getCurrentPos();
            if (Math.abs(entity.mcc$x() - (current.x + 0.5D)) < maxDistanceToWaypoint && Math.abs(entity.mcc$z() - (current.z + 0.5D)) < maxDistanceToWaypoint
                    && Math.abs(entity.mcc$y() - current.y) < 1.0D) {
                path.setCurrentPathIndex(path.getCurrentPathIndex() + 1);
            }
        }
        if (!Float.isNaN(mcc$heightRequirement)) {
            float reached = width * width * mcc$heightRequirement;
            for (int j = path.getCurrentPathIndex(); j < end; ++j) {
                if (pos.squareDistanceTo(path.getVectorFromIndex(entity, j)) < reached) path.setCurrentPathIndex(j + 1);
            }
        }
        int sx = MathHelper.ceil(width);
        int sy = MathHelper.ceil(Entity.mcc$get$height(entity));
        for (int j = end - 1; j >= path.getCurrentPathIndex(); --j) {
            if (isDirectPathBetweenPoints(pos, path.getVectorFromIndex(entity, j), sx, sy, sx)) {
                path.setCurrentPathIndex(j);
                break;
            }
        }
        checkForStuck(pos);
    }

    /** Drops the path when the mob made no progress for 100 ticks, or took three times longer than expected to its next point. */
    protected void checkForStuck(Vec3d positionVec3) {
        if (totalTicks - ticksAtLastPos > 100) {
            if (positionVec3.squareDistanceTo(lastPosCheck) < 2.25D) clearPath();
            ticksAtLastPos = totalTicks;
            lastPosCheck = positionVec3;
        }
        Path path = getPath();
        if (path != null && !path.isFinished()) {
            Vec3d next = path.getCurrentPos();
            if (next.equals(timeoutCachedNode)) {
                timeoutTimer += System.currentTimeMillis() - lastTimeoutCheck;
            } else {
                timeoutCachedNode = next;
                double d = positionVec3.distanceTo(timeoutCachedNode);
                float aiSpeed = entity.getAIMoveSpeed();
                timeoutLimit = aiSpeed > 0.0F ? d / aiSpeed * 1000.0D : 0.0D;
            }
            if (timeoutLimit > 0.0D && timeoutTimer > timeoutLimit * 3.0D) {
                timeoutCachedNode = Vec3d.ZERO;
                timeoutTimer = 0L;
                timeoutLimit = 0.0D;
                clearPath();
            }
            lastTimeoutCheck = System.currentTimeMillis();
        }
    }

    /** Lifts path points that lie in a cauldron (subclasses also cut the path where it leaves the shade). */
    protected void removeSunnyPath() {
        Path path = getPath();
        World w = mcc$world();
        if (path == null || w == null) return;
        for (int i = 0; i < path.getCurrentPathLength(); ++i) {
            PathPoint p = path.getPathPointFromIndex(i);
            PathPoint next = i + 1 < path.getCurrentPathLength() ? path.getPathPointFromIndex(i + 1) : null;
            if (w.getBlockState(new BlockPos(p.x, p.y, p.z)).getBlock().mcc$modern instanceof net.minecraft.world.level.block.AbstractCauldronBlock) {
                path.setPoint(i, p.cloneMove(p.x, p.y + 1, p.z));
                if (next != null && p.y >= next.y) path.setPoint(i + 1, next.cloneMove(next.x, p.y + 1, next.z));
            }
        }
    }

    public void setCanSwim(boolean canSwim) {
        var nav = mcc$nav();
        if (nav != null) nav.setCanFloat(canSwim);
    }

    public boolean getCanSwim() {
        var nav = mcc$nav();
        return nav != null && nav.canFloat();
    }
}
