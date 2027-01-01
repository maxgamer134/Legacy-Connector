package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A dynamic texture that may be closed before it is set up. The game's own, made off the render thread, sets itself up from the render queue and fails
 * there without its pixels, which ended the game's start: a mod's texture deleted at once, or replaced by another under the same name (the texture
 * manager then closes it directly). Here such a close waits until the set-up is done.
 *
 * <p>One made for a legacy texture ({@code source}: the ARGB array the mod draws into and keeps) lets go of the game's own copy of the pixels once they
 * are on the graphics card: legacy mods make thousands of textures that never change. Whoever asks for the pixels gets a copy made from the array, which
 * then stays; so does the copy of a texture that keeps changing.</p>
 */
public class PatientDynamicTexture extends DynamicTexture {
    /** A texture drawn more often than this is an animation: its copy stays instead of being made anew each time. */
    private static final int STILL = 3;

    private int[] source;
    private final int width;
    private final int height;
    private boolean waiting;
    private boolean closed;
    /** The pixels were let go; the graphics card has them. */
    private boolean freed;
    /** Other code has the pixels, and may write to them at any time. */
    private boolean lent;
    private int shown;

    /** The textures that were shown, by their GL number; render thread only. The number comes again once a texture is deleted, so the texture is asked too. */
    private static final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<java.lang.ref.WeakReference<PatientDynamicTexture>> BY_NUMBER =
            new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();

    /** The shown texture that has this GL number now, or null (on the render thread). */
    public static DynamicTexture byNumber(int number) {
        var held = BY_NUMBER.get(number);
        var texture = held == null ? null : held.get();
        return texture != null && texture.id == number ? texture : null;
    }

    public PatientDynamicTexture(NativeImage image) {
        super(image);
        this.width = image.getWidth();
        this.height = image.getHeight();
        if (RenderSystem.isOnRenderThread()) return;
        waiting = true;
        RenderSystem.recordRenderCall(this::ready); // behind the set-up, which the constructor above queued
    }

    /** An empty one, as the game's type; its pixels stay. */
    public static DynamicTexture of(int width, int height) {
        return new PatientDynamicTexture(new NativeImage(width, height, true));
    }

    /**
     * An empty one for a legacy texture that draws into {@code source}. Declared as the game's type, that of the field it goes into: a dedicated server
     * refuses that class, and would load it to check an assignment between two types.
     */
    public static DynamicTexture of(int width, int height, int[] source) {
        var texture = new PatientDynamicTexture(new NativeImage(width, height, true));
        texture.drawFrom(source);
        return texture;
    }

    /** The ARGB array {@link #draw} reads, as large as the texture; the owner keeps it for as long as the texture lives. */
    public synchronized void drawFrom(int[] argb) {
        source = argb;
    }

    private void ready() {
        synchronized (this) {
            waiting = false;
            if (!closed) return;
        }
        super.close();
    }

    /** Takes over what the mod drew into its array (any thread); false when the texture is closed. {@link #show} brings it to the screen. */
    public synchronized boolean draw() {
        NativeImage image = pixels();
        if (image == null) return false;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = source[y * width + x];
                image.setPixelRGBA(x, y, argb & 0xFF00FF00 | (argb >> 16 & 255) | (argb & 255) << 16);
            }
        }
        return true;
    }

    /** Uploads what was drawn (on the render thread) and lets go of the copy when nobody else needs it. */
    public synchronized void show() {
        if (closed || freed) return;
        upload();
        if (id != NOT_ASSIGNED && byNumber(id) != this) BY_NUMBER.put(id, new java.lang.ref.WeakReference<>(this));
        // before the set-up ran the queue still needs the pixels
        if (source == null || lent || waiting || ++shown > STILL) return;
        freed = true;
        super.setPixels(null);
    }

    private NativeImage pixels() {
        if (freed && !closed) {
            super.setPixels(new NativeImage(width, height, false));
            freed = false;
        }
        return super.getPixels();
    }

    @Override
    public synchronized NativeImage getPixels() {
        lent = true;
        if (freed && !closed) draw();
        return super.getPixels();
    }

    @Override
    public synchronized void setPixels(NativeImage pixels) {
        lent = true;
        freed = false;
        super.setPixels(pixels);
    }

    @Override
    public void upload() {
        if (freed) return; // nothing changed since the graphics card got them
        super.upload();
    }

    @Override
    public void dumpContents(ResourceLocation location, Path folder) throws IOException {
        getPixels();
        super.dumpContents(location, folder);
    }

    @Override
    public void close() {
        synchronized (this) {
            closed = true;
            if (waiting) return;
            if (freed) {
                freed = false;
                releaseId(); // the game's close does nothing without pixels
                return;
            }
        }
        super.close();
    }
}
