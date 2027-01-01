package org.kylebeep.legacyconnector.core.client;

import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.function.Function;
import net.minecraft.world.phys.HitResult;

/**
 * The old object for what the crosshair is on: one for each modern result. {@code Minecraft.objectMouseOver} was a field, so every reader and the
 * highlight event had the same object, which mods compare and write into. Client thread only.
 */
public final class LastHit<L> {
    private WeakReference<HitResult> modern = new WeakReference<>(null);
    private SoftReference<L> old = new SoftReference<>(null);

    public L of(HitResult hit, Function<HitResult, L> make) {
        if (hit == null) return null;
        L last = modern.get() == hit ? old.get() : null;
        if (last != null) return last;
        L made = make.apply(hit);
        modern = new WeakReference<>(hit);
        old = new SoftReference<>(made);
        return made;
    }
}
