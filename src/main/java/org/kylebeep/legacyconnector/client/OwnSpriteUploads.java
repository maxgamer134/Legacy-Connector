package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11C;

/**
 * Sodium's "Animate Only Visible Textures" for the sprites a mod's class redraws itself: the game does not tick those, so Sodium never got to leave one
 * out, and each was sent to the graphics card every tick wherever the player was. The class is still asked each tick and its animation runs on; only a
 * full picture of a sprite nobody drew since the last tick is kept back, and the last one kept is sent as soon as something is about to draw the sprite
 * ({@link #marked}), so it is never seen with an old one. Without Sodium, or
 * with its option off, every picture is sent at once, as before. Render thread.
 */
public final class OwnSpriteUploads {
    private OwnSpriteUploads() {}

    /** Whether a sprite was drawn since it was last asked. */
    public interface Sight {
        /** False: every picture is sent. */
        boolean limits();

        boolean drawn();

        /** The sprite was ticked: it counts as drawn again only once something draws it. */
        void ticked();

        /** What {@link #marked} names the sprite by. */
        Object mark();
    }

    /** A full picture of a sprite, with its smaller ones, for the bound atlas. */
    public record Picture(int[][] levels, int width, int height, int x, int y) {}

    private static final Map<Object, Picture> KEPT = new WeakHashMap<>();
    private record Waiting(Object sprite, Consumer<Picture> send) {}

    /** The sprites of {@link #KEPT} by their marks. */
    private static final Map<Object, Waiting> WAITING = new IdentityHashMap<>();
    private static volatile boolean waits;
    /** Runs something with the block atlas bound; the test has none. */
    static Consumer<Runnable> atlas = OwnSpriteUploads::intoAtlas;
    private static final Map<Object, Optional<Sight>> SIGHTS = new WeakHashMap<>();
    /** The sprite being asked while its pictures are kept back; null otherwise. */
    private static Object asked;
    private static int width, height, x, y;
    private static Picture last;

    /** {@code redraw}: the class's own step; {@code send}: puts a picture into the bound atlas. The sprite sits at {@code x}, {@code y}. */
    public static void tick(Object sprite, Sight sight, int width, int height, int x, int y, Runnable redraw, Consumer<Picture> send) {
        if (sight == null || !sight.limits()) {
            Picture kept = take(sprite, sight); // the option was turned off meanwhile
            if (kept != null) send.accept(kept);
            redraw.run();
            return;
        }
        boolean drawn = sight.drawn();
        OwnSpriteUploads.width = width;
        OwnSpriteUploads.height = height;
        OwnSpriteUploads.x = x;
        OwnSpriteUploads.y = y;
        last = null;
        asked = sprite;
        try {
            redraw.run();
        } finally {
            asked = null;
            if (last != null) {
                KEPT.put(sprite, last);
                WAITING.put(sight.mark(), new Waiting(sprite, send));
                waits = true;
            }
            last = null;
            if (drawn) {
                Picture kept = take(sprite, sight);
                if (kept != null) send.accept(kept);
            }
            sight.ticked();
        }
    }

    private static Picture take(Object sprite, Sight sight) {
        if (sight != null) WAITING.remove(sight.mark());
        waits = !WAITING.isEmpty();
        return KEPT.remove(sprite);
    }

    /** Something is about to draw a sprite: the picture kept for it goes out first. Asked for every sprite Sodium marks. */
    public static void marked(Object mark) {
        if (!waits || !RenderSystem.isOnRenderThread()) return;
        Waiting w = WAITING.remove(mark);
        if (w == null) return;
        waits = !WAITING.isEmpty();
        Picture kept = KEPT.remove(w.sprite);
        if (kept != null) atlas.accept(() -> w.send.accept(kept));
    }

    private static void intoAtlas(Runnable upload) {
        TextureAtlas blocks = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
        if (blocks == null) return;
        int bound = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        blocks.bind();
        upload.run();
        GlStateManager._bindTexture(bound);
    }

    /** Whether an upload was kept back: a whole picture of the sprite being asked. Any other upload goes out at once. */
    public static boolean keep(int[][] levels, int width, int height, int x, int y) {
        if (asked == null || width != OwnSpriteUploads.width || height != OwnSpriteUploads.height || x != OwnSpriteUploads.x || y != OwnSpriteUploads.y) return false;
        last = new Picture(levels, width, height, x, y);
        return true;
    }

    /** Another atlas: nothing kept belongs to it. */
    public static void clear() {
        KEPT.clear();
        WAITING.clear();
        waits = false;
        SIGHTS.clear();
    }

    /** {@link #sodium}, remembered for the sprite until the next atlas. */
    public static Sight sight(Object sprite, TextureAtlas atlas, Supplier<ResourceLocation> name) {
        if (!Sodium.PRESENT) return null;
        return SIGHTS.computeIfAbsent(sprite, s -> Optional.ofNullable(sodium(atlas, name.get()))).orElse(null);
    }

    /** Sodium's view of a sprite of the atlas; null when there is none to ask (no Sodium, another version of it, or a sprite it never marks). */
    private static Sight sodium(TextureAtlas atlas, ResourceLocation name) {
        if (atlas == null || name == null) return null;
        var sprite = atlas.getSprite(name);
        return sprite == null || !name.equals(sprite.contents().name()) ? null : Sodium.sight(sprite.contents());
    }

    private static final class Sodium {
        static final boolean PRESENT;
        private static final java.lang.reflect.Method OPTIONS;
        private static final java.lang.reflect.Field PERFORMANCE, ONLY_VISIBLE;

        static {
            java.lang.reflect.Method options = null;
            java.lang.reflect.Field performance = null, only = null;
            try {
                Class<?> owner;
                try {
                    owner = Class.forName("net.caffeinemc.mods.sodium.client.SodiumClientMod");
                } catch (ClassNotFoundException none) {
                    owner = Class.forName("org.embeddedt.embeddium.impl.Embeddium"); // Sodium's older branch: the same option and the same marks on a sprite
                }
                options = owner.getMethod("options");
                performance = options.getReturnType().getField("performance");
                only = performance.getType().getField("animateOnlyVisibleTextures");
            } catch (ReflectiveOperationException | LinkageError e) {
                only = null; // no Sodium, or another version of it: every picture is sent
            }
            OPTIONS = options;
            PERFORMANCE = performance;
            ONLY_VISIBLE = only;
            PRESENT = only != null;
        }

        static Sight sight(SpriteContents contents) {
            Function<String, java.lang.reflect.Method> of = name -> {
                for (var m : contents.getClass().getMethods()) if (m.getName().equals(name)) return m;
                return null;
            };
            var animated = of.apply("sodium$hasAnimation");
            var active = of.apply("sodium$isActive");
            var set = of.apply("sodium$setActive");
            try {
                // Sodium marks only sprites that have frames for it
                if (animated == null || active == null || set == null || !(Boolean) animated.invoke(contents)) return null;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
            return new Sight() {
                @Override
                public boolean limits() {
                    try {
                        return ONLY_VISIBLE.getBoolean(PERFORMANCE.get(OPTIONS.invoke(null)));
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return false;
                    }
                }

                @Override
                public boolean drawn() {
                    try {
                        return (Boolean) active.invoke(contents);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return true;
                    }
                }

                @Override
                public void ticked() {
                    try {
                        set.invoke(contents, false);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        // it stays marked: its pictures are sent
                    }
                }

                @Override
                public Object mark() {
                    return contents;
                }
            };
        }
    }
}
