package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;

/**
 * Applies 1.12.2 entity size and eye-height writes ({@code Entity.setSize}, {@code entity.width}, {@code entity.height},
 * {@code player.eyeHeight}) on non-host (vanilla/modern) entities through NeoForge's native {@link EntityEvent.Size}.
 * <p>
 * 1.12.2 resizing mods (LucraftCore / PymTech, etc.) mutate those fields directly on players and mobs every tick; without
 * routing them into {@link Entity#refreshDimensions()}, 1.21.1 keeps the entity's default {@link EntityDimensions} and
 * overwrites any bounding-box edit on the next position update.
 */
public final class LegacyEntitySize1122 {
    private static final float EPS = 1e-4f;
    private static final float RESET_EPS = 1e-3f;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final Map<Entity, Override> OVERRIDES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> REFRESHING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final class Override {
        float width;
        float height;
        float eyeHeight;
    }

    private LegacyEntitySize1122() {}

    private static void ensureInstalled() {
        if (INSTALLED.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, LegacyEntitySize1122::onEntitySize);
        }
    }

    public static void setSize(Entity entity, float width, float height) {
        if (entity == null || width <= 0.0f || height <= 0.0f) return;
        ensureInstalled();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.width = width;
        ov.height = height;
        applyOrClear(entity, ov, had);
    }

    public static void setWidth(Entity entity, float width) {
        if (entity == null || width <= 0.0f) return;
        ensureInstalled();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.width = width;
        applyOrClear(entity, ov, had);
    }

    public static void setHeight(Entity entity, float height) {
        if (entity == null || height <= 0.0f) return;
        ensureInstalled();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
        ov.height = height;
        applyOrClear(entity, ov, had);
    }

    public static void setEyeHeight(Entity entity, float eyeHeight) {
        if (entity == null || eyeHeight <= 0.0f) return;
        ensureInstalled();
        boolean had = hasOverride(entity);
        Override ov = getOrCreate(entity);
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

    private static boolean hasOverride(Entity entity) {
        synchronized (OVERRIDES) {
            return OVERRIDES.containsKey(entity);
        }
    }

    private static Override getOrCreate(Entity entity) {
        synchronized (OVERRIDES) {
            return OVERRIDES.computeIfAbsent(entity, k -> new Override());
        }
    }

    private static void applyOrClear(Entity entity, Override ov, boolean had) {
        EntityDimensions base = entity.getType().getDimensions();
        float w = ov.width > 0.0f ? ov.width : base.width();
        float h = ov.height > 0.0f ? ov.height : base.height();
        boolean widthDefault = Math.abs(w - base.width()) < RESET_EPS;
        boolean heightDefault = Math.abs(h - base.height()) < RESET_EPS;
        boolean eyeDefault = ov.eyeHeight <= 0.0f
                || Math.abs(ov.eyeHeight - base.eyeHeight()) < RESET_EPS
                || (entity instanceof net.minecraft.world.entity.player.Player && Math.abs(ov.eyeHeight - 1.62f) < RESET_EPS);
        if (widthDefault && heightDefault && eyeDefault) {
            synchronized (OVERRIDES) {
                OVERRIDES.remove(entity);
            }
            if (had) refresh(entity);
            return;
        }
        boolean changed = Math.abs(entity.getBbWidth() - w) > EPS
                || Math.abs(entity.getBbHeight() - h) > EPS
                || (ov.eyeHeight > 0.0f && Math.abs(entity.getEyeHeight() - ov.eyeHeight) > EPS);
        if (changed) refresh(entity);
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
        Override ov;
        synchronized (OVERRIDES) {
            ov = OVERRIDES.get(event.getEntity());
        }
        if (ov == null) return;
        EntityDimensions current = event.getNewSize();
        EntityDimensions base = event.getEntity().getType().getDimensions();
        if (event.getPose() != net.minecraft.world.entity.Pose.STANDING && base.width() > EPS && base.height() > EPS) {
            float scaleW = ov.width > 0.0f ? ov.width / base.width() : 1.0f;
            float scaleH = ov.height > 0.0f ? ov.height / base.height()
                    : (ov.eyeHeight > 0.0f && base.eyeHeight() > EPS ? ov.eyeHeight / base.eyeHeight() : 1.0f);
            event.setNewSize(EntityDimensions.scalable(current.width() * scaleW, current.height() * scaleH)
                    .withEyeHeight(current.eyeHeight() * scaleH));
            return;
        }
        float w = ov.width > 0.0f ? ov.width : current.width();
        float h = ov.height > 0.0f ? ov.height : current.height();
        float eye = ov.eyeHeight > 0.0f
                ? ov.eyeHeight
                : (current.height() > EPS ? current.eyeHeight() * (h / current.height()) : current.eyeHeight());
        event.setNewSize(EntityDimensions.scalable(w, h).withEyeHeight(eye));
    }
}
