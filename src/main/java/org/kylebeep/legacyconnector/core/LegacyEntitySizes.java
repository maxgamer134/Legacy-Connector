package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies legacy entity size and eye-height writes ({@code Entity.setSize}, {@code entity.width}, {@code entity.height},
 * {@code player.eyeHeight}) on non-host (vanilla/modern) entities, the player included, through NeoForge's native {@link EntityEvent.Size}: a
 * per-entity override that {@link Entity#refreshDimensions()} answers, so the bounding box and eye height follow.
 * <p>
 * Legacy mods mutate those fields directly on players and mobs every tick (1.12.2 resizing mods: LucraftCore / PymTech; 1.7.10 movement
 * mods that crawl); without routing them into {@link Entity#refreshDimensions()}, 1.21.1 keeps the entity's default {@link EntityDimensions}
 * and overwrites any bounding-box edit on the next position update. The override holds while a legacy write is active and is cleared when the
 * legacy code writes the entity's default size back.
 * <p>
 * The default is the size the entity itself has now ({@link #natural}), not its type's: a slime's type is the smallest slime, a baby's the grown
 * animal. A written size is kept as its share of that, so it follows a slime or a baby that grows.
 * <p>
 * {@code absolute}: the legacy size is the entity's size in every pose (1.7.10: a player's height did not change when sneaking, so a mod's
 * height wins over the modern crouching or swimming pose); otherwise a pose other than standing scales the pose's size by the override
 * (1.12.2, whose player shrank when sneaking like the modern one).
 * <p>
 * A player of 1.9 to 1.13.2 took the size of its pose again at the end of every tick where there was room ({@code EntityPlayer.updateSize}), right
 * before {@code PlayerTickEvent} END, in which mods write theirs: such a size holds for one tick and is gone when the mod stops writing it
 * ({@link #endOfTick}, {@link #afterEndOfTick}).
 * <p>
 * The override belongs to the side whose code wrote it. The server's is also written to the entity's {@link SizeAttributes}, which reach every client:
 * a client whose own legacy code gave the entity no size takes the server's. When a client's own code takes its size back, the server's is still the one of
 * some ticks ago: the entity keeps its own size until the server's has gone too ({@link #SETTLING}).
 */
public final class LegacyEntitySizes {
    private static final float EPS = 1e-4f;
    private static final float RESET_EPS = 1e-3f;
    /** For how many ticks a client that gave the default size back waits for the server to do the same. */
    private static final int SETTLING = 100;
    /** How far 1.7.10's sneaking lowered the eyes of a player: {@code ySize} 0.2, of which {@code Entity.moveEntity} left 0.4. */
    private static final float SNEAK_DROP = 0.2F * 0.4F;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    /**
     * By identity (Guava's weak keys): {@code Entity.equals} compares the entity id, and in single player the server's and the client's object of one
     * player have the same id. In a map that asks equals they shared one override: whichever side gave the default size back first took the entry away,
     * the other side then found nothing to undo and kept the changed dimensions (a giant's eye height after the suit was off).
     */
    private static final Map<Entity, Override> OVERRIDES = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final ThreadLocal<Boolean> REFRESHING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final class Override {
        float width;
        float height;
        float eyeHeight;
        boolean absolute;
        /** The entity's own tick until which a default written here holds against the server's older size; 0: a size is written. */
        int settledUntil;
        /** The player's tick is at its end: the player has the size of its pose, and what is written now is the size for the next tick. */
        boolean ending;
        /** The entity's own size when the values above were written. */
        EntityDimensions of;

        float now(float value, float then, float natural) {
            return value > 0.0f && then > EPS && then != natural ? value * (natural / then) : value;
        }
    }

    private LegacyEntitySizes() {}

    /** The standing size the game gives the entity as it is now, without a legacy write: with a slime's size, a baby's scale and the scale attribute. */
    static EntityDimensions natural(Entity entity) {
        return entity.getDimensions(net.minecraft.world.entity.Pose.STANDING);
    }

    static void install() {
        if (INSTALLED.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, LegacyEntitySizes::onEntitySize);
            if (!playersKeepTheirs()) {
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerTickEvent.Post e) -> endOfTick(e.getEntity()));
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerTickEvent.Post e) -> afterEndOfTick(e.getEntity()));
            }
        }
    }

    /** A player of 1.8 did not take its size back; who wrote a size is not known, so with a mod of 1.8 there none does. */
    private static boolean playersKeepTheirs() {
        for (LegacyModRecord mod : LegacyMods.all()) if (mod.minecraftVersion().startsWith("1.8")) return true;
        return false;
    }

    /** The player takes the size of its pose where there is room for it. */
    static void endOfTick(LivingEntity player) {
        Override ov;
        synchronized (OVERRIDES) {
            ov = OVERRIDES.get(player);
        }
        if (ov == null || ov.absolute || ov.width <= 0.0f && ov.height <= 0.0f) return;
        EntityDimensions pose = player.getDimensions(player.getPose());
        if (!player.level().noBlockCollision(player, pose.makeBoundingBox(player.position()))) return;
        ov.width = 0.0f;
        ov.height = 0.0f;
        ov.ending = true;
        refresh(player);
    }

    /** The mods have written the size for the next tick, or none has. */
    static void afterEndOfTick(LivingEntity player) {
        Override ov;
        synchronized (OVERRIDES) {
            ov = OVERRIDES.get(player);
        }
        if (ov == null || !ov.ending) return;
        ov.ending = false;
        applyOrClear(player, ov, true); // a size that is gone now settles as any other
    }

    public static void setSize(Entity entity, float width, float height) {
        setSize(entity, width, height, false);
    }

    public static void setSize(Entity entity, float width, float height, boolean absolute) {
        if (entity == null || width <= 0.0f || height <= 0.0f) return;
        install();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.absolute = absolute;
        ov.width = width;
        ov.height = height;
        applyOrClear(entity, ov, had);
    }

    public static void setWidth(Entity entity, float width) {
        setWidth(entity, width, false);
    }

    public static void setWidth(Entity entity, float width, boolean absolute) {
        if (entity == null || width <= 0.0f) return;
        install();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.absolute = absolute;
        ov.width = width;
        applyOrClear(entity, ov, had);
    }

    public static void setHeight(Entity entity, float height) {
        setHeight(entity, height, false);
    }

    public static void setHeight(Entity entity, float height, boolean absolute) {
        if (entity == null || height <= 0.0f) return;
        install();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.absolute = absolute;
        ov.height = height;
        applyOrClear(entity, ov, had);
    }

    public static void setEyeHeight(Entity entity, float eyeHeight) {
        setEyeHeight(entity, eyeHeight, false);
    }

    public static void setEyeHeight(Entity entity, float eyeHeight, boolean absolute) {
        if (entity == null || eyeHeight <= 0.0f) return;
        install();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.absolute = absolute;
        ov.eyeHeight = eyeHeight;
        applyOrClear(entity, ov, had);
    }

    /** The eye height a legacy write set on this entity, or NaN when none did. */
    public static float storedEyeHeight(Entity entity) {
        synchronized (OVERRIDES) {
            Override ov = OVERRIDES.get(entity);
            return ov != null && ov.eyeHeight > 0.0f ? ov.eyeHeight : Float.NaN;
        }
    }

    /** The height a legacy write set on this entity, or NaN when none holds. */
    public static float storedHeight(Entity entity) {
        synchronized (OVERRIDES) {
            Override ov = OVERRIDES.get(entity);
            return ov != null && ov.height > 0.0f ? ov.height : Float.NaN;
        }
    }

    /** The width a legacy write set on this entity, or NaN when none holds. */
    public static float storedWidth(Entity entity) {
        synchronized (OVERRIDES) {
            Override ov = OVERRIDES.get(entity);
            return ov != null && ov.width > 0.0f ? ov.width : Float.NaN;
        }
    }

    private static boolean hasOverride(Entity entity) {
        synchronized (OVERRIDES) {
            return OVERRIDES.containsKey(entity);
        }
    }

    private static Override getOrCreate(Entity entity) {
        synchronized (OVERRIDES) {
            Override ov = OVERRIDES.computeIfAbsent(entity, k -> new Override());
            EntityDimensions now = natural(entity), then = ov.of;
            if (then != null && !then.equals(now)) { // it grew since: what was written before is meant for the size it had then
                ov.width = ov.now(ov.width, then.width(), now.width());
                ov.height = ov.now(ov.height, then.height(), now.height());
                ov.eyeHeight = ov.now(ov.eyeHeight, then.eyeHeight(), now.eyeHeight());
            }
            ov.of = now;
            return ov;
        }
    }

    private static void applyOrClear(Entity entity, Override ov, boolean had) {
        EntityDimensions base = natural(entity);
        float w = ov.width > 0.0f ? ov.width : base.width();
        float h = ov.height > 0.0f ? ov.height : base.height();
        boolean widthDefault = Math.abs(w - base.width()) < RESET_EPS;
        boolean heightDefault = Math.abs(h - base.height()) < RESET_EPS;
        boolean eyeDefault = ov.eyeHeight <= 0.0f
                || Math.abs(ov.eyeHeight - base.eyeHeight()) < RESET_EPS
                || (entity instanceof net.minecraft.world.entity.player.Player && Math.abs(ov.eyeHeight - 1.62f) < RESET_EPS);
        boolean normal = widthDefault && heightDefault && eyeDefault || eyeDefault && plain(entity, w, h);
        if (entity instanceof LivingEntity living && !ov.ending) { // every client is told once in a tick
            SizeAttributes.write(living, normal || widthDefault ? 0.0f : w, normal || heightDefault ? 0.0f : h, normal || eyeDefault ? 0.0f : ov.eyeHeight, ov.absolute);
        }
        if (normal && !ov.ending) {
            if (ov.settledUntil == 0) ov.settledUntil = entity.tickCount + SETTLING;
            if (had && settling(entity, ov)) {
                ov.width = ov.height = ov.eyeHeight = 0.0f;
            } else {
                synchronized (OVERRIDES) {
                    OVERRIDES.remove(entity);
                }
            }
            if (had) refresh(entity);
            return;
        }
        ov.settledUntil = 0;
        boolean changed = Math.abs(entity.getBbWidth() - w) > EPS
                || Math.abs(entity.getBbHeight() - h) > EPS
                || (ov.eyeHeight > 0.0f && Math.abs(entity.getEyeHeight()
                        - (ov.absolute && entity instanceof net.minecraft.world.entity.player.Player ? sunk(entity, entity.getPose(), ov.eyeHeight) : ov.eyeHeight)) > EPS);
        if (changed) refresh(entity);
    }

    /** A client whose own legacy code gave the default size back, while the server's older size is still there. */
    private static boolean settling(Entity entity, Override ov) {
        return ov.settledUntil > entity.tickCount && entity.level() != null && entity.level().isClientSide() && entity instanceof LivingEntity living
                && SizeAttributes.read(living) != null;
    }

    /**
     * The eye of a player whose size is the same in every pose: 1.7.10's sneaking lowered it by {@link #SNEAK_DROP}, whatever the size (here half of a
     * lower eye at most, it stays above the feet).
     */
    static float sunk(Entity entity, net.minecraft.world.entity.Pose pose, float eye) {
        return pose == net.minecraft.world.entity.Pose.CROUCHING && entity instanceof net.minecraft.world.entity.player.Player ? eye - Math.min(SNEAK_DROP, eye * 0.5F) : eye;
    }

    /** The eye height the entity has standing, with its legacy size. */
    public static float standingEye(Entity entity) {
        EntityDimensions base = natural(entity), sized = sized(entity, net.minecraft.world.entity.Pose.STANDING, base);
        return (sized == null ? base : sized).eyeHeight();
    }

    /** Whether it is the default size without the scale attribute, which the old mod does not know: its own constant for "as usual". */
    private static boolean plain(Entity entity, float width, float height) {
        if (!(entity instanceof LivingEntity living) || living.getScale() == 1.0f) return false;
        EntityDimensions base = natural(entity);
        return Math.abs(width - base.width() / living.getScale()) < RESET_EPS && Math.abs(height - base.height() / living.getScale()) < RESET_EPS;
    }

    private static void refresh(Entity entity) {
        if (Boolean.TRUE.equals(REFRESHING.get())) return;
        REFRESHING.set(Boolean.TRUE);
        try {
            entity.refreshDimensions();
        } finally {
            REFRESHING.set(Boolean.FALSE);
        }
    }

    static void onEntitySize(EntityEvent.Size event) {
        EntityDimensions size = sized(event.getEntity(), event.getPose(), event.getNewSize());
        if (size != null) event.setNewSize(size);
    }

    /** The size a legacy write gives the entity in {@code pose}, where the game gives {@code current}; null: none does. */
    private static EntityDimensions sized(Entity entity, net.minecraft.world.entity.Pose pose, EntityDimensions current) {
        Override ov;
        synchronized (OVERRIDES) {
            ov = OVERRIDES.get(entity);
            if (ov != null && ov.settledUntil != 0) {
                if (settling(entity, ov)) return null;
                OVERRIDES.remove(entity);
                ov = null;
            }
        }
        boolean standing = pose == net.minecraft.world.entity.Pose.STANDING, absolute;
        // the entity's own size is asked only where something was written: its constructor asks here too, before a mod's own answer is ready
        EntityDimensions base, size;
        if (ov == null) {
            SizeAttributes.Size server = entity instanceof LivingEntity living ? SizeAttributes.read(living) : null;
            if (server == null) return null;
            base = natural(entity);
            absolute = server.absolute();
            size = answer(server.width(), server.height(), server.eyeHeight(), absolute, current, base, standing);
        } else {
            base = natural(entity);
            EntityDimensions then = ov.of == null ? base : ov.of;
            absolute = ov.absolute;
            size = answer(ov.now(ov.width, then.width(), base.width()), ov.now(ov.height, then.height(), base.height()),
                    ov.now(ov.eyeHeight, then.eyeHeight(), base.eyeHeight()), absolute, current, base, standing);
        }
        return absolute ? size.withEyeHeight(sunk(entity, pose, size.eyeHeight())) : size;
    }

    /**
     * The dimensions an entity with a legacy override has: {@code width}, {@code height}, {@code eyeHeight} (0 = not set), {@code current}: what the
     * game gives for the pose, {@code base}: the entity's own standing size.
     */
    static EntityDimensions answer(float width, float height, float eyeHeight, boolean absolute, EntityDimensions current, EntityDimensions base,
            boolean standing) {
        if (absolute) {
            float w = width > 0.0f ? width : base.width();
            float h = height > 0.0f ? height : base.height();
            float eye = eyeHeight > 0.0f ? eyeHeight : base.height() > EPS ? base.eyeHeight() * (h / base.height()) : base.eyeHeight();
            return EntityDimensions.scalable(w, h).withEyeHeight(Math.min(eye, h));
        }
        if (!standing && base.width() > EPS && base.height() > EPS) {
            float scaleW = width > 0.0f ? width / base.width() : 1.0f;
            float scaleH = height > 0.0f ? height / base.height()
                    : (eyeHeight > 0.0f && base.eyeHeight() > EPS ? eyeHeight / base.eyeHeight() : 1.0f);
            return EntityDimensions.scalable(current.width() * scaleW, current.height() * scaleH).withEyeHeight(current.eyeHeight() * scaleH);
        }
        float w = width > 0.0f ? width : current.width();
        float h = height > 0.0f ? height : current.height();
        float eye = eyeHeight > 0.0f ? eyeHeight : (current.height() > EPS ? current.eyeHeight() * (h / current.height()) : current.eyeHeight());
        return EntityDimensions.scalable(w, h).withEyeHeight(eye);
    }
}
