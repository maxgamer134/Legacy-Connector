package legacyconnector.v1_12_2.net.minecraft.world.border;

import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/** 1.12.2 world border: a view over a level's modern border (one a mod builds itself is its own modern border). */
public class WorldBorder {
    private net.minecraft.world.level.border.WorldBorder modern;

    public WorldBorder() {
        this(new net.minecraft.world.level.border.WorldBorder());
    }

    private WorldBorder(net.minecraft.world.level.border.WorldBorder modern) {
        this.modern = modern;
    }

    /** The views are held weakly too: a view knows its border, which would otherwise keep its own entry (and the closed level listening to it) for good. */
    private static final java.util.Map<net.minecraft.world.level.border.WorldBorder, java.lang.ref.WeakReference<WorldBorder>> VIEWS = new java.util.WeakHashMap<>();

    public static WorldBorder mcc$of(net.minecraft.world.level.border.WorldBorder modern) {
        if (modern == null) return new WorldBorder();
        synchronized (VIEWS) {
            var ref = VIEWS.get(modern);
            WorldBorder view = ref == null ? null : ref.get();
            if (view == null) VIEWS.put(modern, new java.lang.ref.WeakReference<>(view = new WorldBorder(modern)));
            return view;
        }
    }

    /** The world was left: the border stays as it is, without the game's own (to which the server and its levels listen). */
    public void mcc$left() {
        var last = new net.minecraft.world.level.border.WorldBorder();
        last.setAbsoluteMaxSize(modern.getAbsoluteMaxSize());
        last.applySettings(modern.createSettings());
        modern = last;
    }

    public net.minecraft.world.level.border.WorldBorder mcc$modern() {
        return modern;
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() + 1 > minX() && pos.getX() < maxX() && pos.getZ() + 1 > minZ() && pos.getZ() < maxZ();
    }

    public boolean contains(legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos range) {
        return range.getXEnd() > minX() && range.getXStart() < maxX() && range.getZEnd() > minZ() && range.getZStart() < maxZ();
    }

    public boolean contains(AxisAlignedBB bb) {
        return bb.maxX > minX() && bb.minX < maxX() && bb.maxZ > minZ() && bb.minZ < maxZ();
    }

    public double getClosestDistance(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return getClosestDistance(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(entity), legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posZ(entity));
    }

    public double getClosestDistance(double x, double z) {
        return modern.getDistanceToBorder(x, z);
    }

    public EnumBorderStatus getStatus() {
        return switch (modern.getStatus()) {
            case GROWING -> EnumBorderStatus.GROWING;
            case SHRINKING -> EnumBorderStatus.SHRINKING;
            default -> EnumBorderStatus.STATIONARY;
        };
    }

    public double minX() {
        return modern.getMinX();
    }

    public double minZ() {
        return modern.getMinZ();
    }

    public double maxX() {
        return modern.getMaxX();
    }

    public double maxZ() {
        return modern.getMaxZ();
    }

    public double getCenterX() {
        return modern.getCenterX();
    }

    public double getCenterZ() {
        return modern.getCenterZ();
    }

    public void setCenter(double x, double z) {
        modern.setCenter(x, z);
    }

    public double getDiameter() {
        return modern.getSize();
    }

    public long getTimeUntilTarget() {
        return modern.getLerpRemainingTime();
    }

    public double getTargetSize() {
        return modern.getLerpTarget();
    }

    public void setTransition(double newSize) {
        modern.setSize(newSize);
    }

    public void setTransition(double oldSize, double newSize, long time) {
        modern.lerpSizeBetween(oldSize, newSize, time);
    }

    public void setSize(int size) {
        modern.setAbsoluteMaxSize(size);
    }

    public int getSize() {
        return modern.getAbsoluteMaxSize();
    }

    public double getDamageBuffer() {
        return modern.getDamageSafeZone();
    }

    public void setDamageBuffer(double buffer) {
        modern.setDamageSafeZone(buffer);
    }

    public double getDamageAmount() {
        return modern.getDamagePerBlock();
    }

    public void setDamageAmount(double amount) {
        modern.setDamagePerBlock(amount);
    }

    public double getResizeSpeed() {
        return modern.getLerpSpeed();
    }

    public int getWarningTime() {
        return modern.getWarningTime();
    }

    public void setWarningTime(int time) {
        modern.setWarningTime(time);
    }

    public int getWarningDistance() {
        return modern.getWarningBlocks();
    }

    public void setWarningDistance(int distance) {
        modern.setWarningBlocks(distance);
    }

    /** The legacy listeners of this border, each with its adapter on the modern one. */
    private final java.util.Map<IBorderListener, Adapter> mcc$listeners = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    /** The legacy listeners (a copy); the game's own, which send the border to players, are not among them. */
    public java.util.List<Object> getListeners() {
        synchronized (mcc$listeners) {
            return new java.util.ArrayList<>(mcc$listeners.keySet());
        }
    }

    public void addListener(IBorderListener listener) {
        if (listener == null) return;
        Adapter adapter = new Adapter(this, listener);
        if (mcc$listeners.putIfAbsent(listener, adapter) == null) modern.addListener(adapter);
    }

    public void removeListener(IBorderListener listener) {
        Adapter adapter = mcc$listeners.remove(listener);
        if (adapter != null) modern.removeListener(adapter);
    }

    private record Adapter(WorldBorder view, IBorderListener legacy) implements net.minecraft.world.level.border.BorderChangeListener {
        @Override
        public void onBorderSizeSet(net.minecraft.world.level.border.WorldBorder border, double size) {
            legacy.onSizeChanged(view, size);
        }

        @Override
        public void onBorderSizeLerping(net.minecraft.world.level.border.WorldBorder border, double oldSize, double newSize, long time) {
            legacy.onTransitionStarted(view, oldSize, newSize, time);
        }

        @Override
        public void onBorderCenterSet(net.minecraft.world.level.border.WorldBorder border, double x, double z) {
            legacy.onCenterChanged(view, x, z);
        }

        @Override
        public void onBorderSetWarningTime(net.minecraft.world.level.border.WorldBorder border, int time) {
            legacy.onWarningTimeChanged(view, time);
        }

        @Override
        public void onBorderSetWarningBlocks(net.minecraft.world.level.border.WorldBorder border, int blocks) {
            legacy.onWarningDistanceChanged(view, blocks);
        }

        @Override
        public void onBorderSetDamagePerBlock(net.minecraft.world.level.border.WorldBorder border, double damage) {
            legacy.onDamageAmountChanged(view, damage);
        }

        @Override
        public void onBorderSetDamageSafeZOne(net.minecraft.world.level.border.WorldBorder border, double safeZone) {
            legacy.onDamageBufferChanged(view, safeZone);
        }
    }
}
