package org.kylebeep.legacyconnector.core.client;

import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.function.Function;
import net.minecraft.world.phys.HitResult;

/**
 * The old object for what the crosshair is on: one for each modern result. {@code Minecraft.objectMouseOver} was a field, so every reader and the
 * highlight event had the same object, which mods compare and write into. Client thread only.
 *
 * <p>A block that is asked for its own object may read the field itself. It was not written yet then, so the block gets the plain result of the look.
 */
public final class LastHit<L> {
    private WeakReference<HitResult> modern = new WeakReference<>(null);
    private SoftReference<L> old = new SoftReference<>(null);

    private boolean making;

    /** {@code make} may ask mods' blocks; {@code plain} says only what the game's result says. */
    public L of(HitResult hit, Function<HitResult, L> make, Function<HitResult, L> plain) {
        if (hit == null) return null;
        if (making) return plain.apply(hit);
        L last = modern.get() == hit ? old.get() : null;
        if (last != null) return last;
        L made;
        making = true;
        try {
            made = make.apply(hit);
        } finally {
            making = false;
        }
        modern = new WeakReference<>(hit);
        old = new SoftReference<>(made);
        return made;
    }

    /** The world was left: the object may hold a part or a tile entity of it. */
    public void clear() {
        modern = new WeakReference<>(null);
        old = new SoftReference<>(null);
    }
}
