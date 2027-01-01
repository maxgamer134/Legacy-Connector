package org.kylebeep.legacyconnector.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.IntSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.slf4j.LoggerFactory;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; Embeddium 1.0, mod id "embeddium", a branch of Sodium 0.5): the members of a chunk renderer that search the
 * sections in view, for {@link SodiumSecondView}. Embeddium's search differs in four things:
 * <ul>
 * <li>It takes the number of the frame. Every section and region keeps the last one it was met in, so a search under a number used before finds
 * nothing, and a section built under a lower number than one before it is thrown away. The number therefore comes from the counter the frames use.</li>
 * <li>The lists are complete after the search; Sodium 0.8 finishes them in a second call.</li>
 * <li>Its graphics calls are refused outside {@code RenderDevice.enterManagedCode}.</li>
 * <li>It draws only the block entities inside the view it was last set up with, which is the main camera's; a search therefore leaves its own there
 * ({@link #view()}). A view that looks another way went without its chests otherwise.</li>
 * </ul>
 */
final class SectionSearch {
    static final String SODIUM = "net.caffeinemc.mods.sodium.client.", EMBEDDIUM = "org.embeddedt.embeddium.impl.";

    private final Method instance, update, finish, updateChunks, markDirty, enter, exit;
    private final Field manager;
    /** Embeddium's view for block entities; null for Sodium 0.8, which has none. */
    private final Field view;
    private final IntSupplier frame;
    /** Null when the renderer has none: only what asks for it goes without. */
    final Method needsUpdate, sectionAt;

    private SectionSearch(String root, ClassLoader loader, IntSupplier frame) throws ReflectiveOperationException {
        boolean embeddium = root.equals(EMBEDDIUM);
        this.frame = frame;
        Class<?> renderer = Class.forName(root + (embeddium ? "render.EmbeddiumWorldRenderer" : "render.SodiumWorldRenderer"), false, loader);
        Class<?> sections = Class.forName(root + "render.chunk.RenderSectionManager", false, loader);
        Class<?> viewport = Class.forName(root + "render.viewport.Viewport", false, loader);
        instance = renderer.getMethod("instanceNullable");
        manager = renderer.getDeclaredField("renderSectionManager");
        manager.setAccessible(true);
        view = embeddium ? renderer.getDeclaredField("currentViewport") : null;
        if (view != null) view.setAccessible(true);
        update = embeddium ? sections.getMethod("update", Camera.class, viewport, int.class, boolean.class)
                : sections.getMethod("update", Camera.class, viewport, boolean.class);
        finish = embeddium ? null : sections.getMethod("finalizeRenderLists", viewport);
        updateChunks = sections.getMethod("updateChunks", boolean.class);
        markDirty = sections.getMethod("markGraphDirty");
        Class<?> device = embeddium ? Class.forName(root + "gl.device.RenderDevice", false, loader) : null;
        enter = device == null ? null : device.getMethod("enterManagedCode");
        exit = device == null ? null : device.getMethod("exitManagedCode");
        needsUpdate = optional(sections, "needsUpdate");
        sectionAt = optional(sections, "getRenderSection", int.class, int.class, int.class);
    }

    /** The search of the renderer whose classes are under {@code root}; {@code frame} gives Embeddium's next frame number. */
    static SectionSearch of(String root, ClassLoader loader, IntSupplier frame) throws ReflectiveOperationException {
        return new SectionSearch(root, loader, frame);
    }

    /** The world renderer; null before there is one. */
    Object renderer() throws ReflectiveOperationException {
        return instance.invoke(null);
    }

    /** Its section manager; null outside a world. */
    Object manager() throws ReflectiveOperationException {
        Object renderer = renderer();
        return renderer == null ? null : manager.get(renderer);
    }

    /** The view block entities are checked against; null when the renderer keeps none. */
    Object view() throws ReflectiveOperationException {
        Object renderer = view == null ? null : renderer();
        return renderer == null ? null : view.get(renderer);
    }

    /** Puts back what {@link #view()} gave before a search. */
    void view(Object viewport) throws ReflectiveOperationException {
        Object renderer = view == null || viewport == null ? null : renderer();
        if (renderer != null) view.set(renderer, viewport);
    }

    void markDirty(Object manager) throws ReflectiveOperationException {
        markDirty.invoke(manager);
    }

    /** One search from {@code camera} and its lists; {@code rebuild}: also submits the rebuilds the view needs. */
    void search(Object manager, Camera camera, Object viewport, boolean rebuild) throws ReflectiveOperationException {
        view(viewport);
        if (enter != null) enter.invoke(null);
        try {
            if (finish == null) update.invoke(manager, camera, viewport, frame.getAsInt(), false);
            else update.invoke(manager, camera, viewport, false);
            if (rebuild) updateChunks.invoke(manager, false);
            if (finish != null) finish.invoke(manager, viewport);
        } finally {
            if (exit != null) exit.invoke(null);
        }
    }

    /** The counter Embeddium's mixin adds to the level renderer: the next number, taken as a frame takes it. */
    static IntSupplier frames(Class<?> owner, java.util.function.Supplier<?> levelRenderer) throws NoSuchFieldException {
        Field counter = owner.getDeclaredField("frame");
        if (counter.getType() != int.class) throw new NoSuchFieldException(owner.getName() + ".frame of type int");
        counter.setAccessible(true);
        return () -> {
            try {
                Object on = levelRenderer.get();
                int next = counter.getInt(on);
                counter.setInt(on, next + 1);
                return next;
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    /** The installed chunk renderer's search; null without one. */
    static SectionSearch installed() throws ReflectiveOperationException {
        var mods = net.neoforged.fml.ModList.get();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (mods.isLoaded("sodium")) return of(SODIUM, loader, null);
        if (mods.isLoaded("embeddium")) {
            return of(EMBEDDIUM, loader, frames(LevelRenderer.class, () -> net.minecraft.client.Minecraft.getInstance().levelRenderer));
        }
        return null;
    }

    /** A method only one part of the second view needs: without it that part does nothing, the rest works on. */
    private static Method optional(Class<?> owner, String name, Class<?>... args) {
        try {
            Method m = owner.getDeclaredMethod(name, args);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/SecondView").info("The chunk renderer has no {}.{}: a legacy second world view goes without it",
                    owner.getSimpleName(), name);
            return null;
        }
    }

    /** What a reflective call threw itself. */
    static Throwable cause(Throwable e) {
        return e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
    }
}
