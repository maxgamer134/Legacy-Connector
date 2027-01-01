package org.kylebeep.legacyconnector.compat.fusion;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.slf4j.LoggerFactory;

/**
 * PACK COMPAT (mod id "fusion", translated from Forge 1.14-1.20.1, with Sodium 0.8): textures that take a biome's colour by themselves. A texture whose
 * Fusion metadata says {@code "tinting": "biome_grass" | "biome_foliage" | "biome_water"} gets quads with the tint index 39216, which no block
 * colour knows. Fusion answers that index with hooks: one in vanilla's {@code ModelBlockRenderer.putQuadData}, which still applies, and one in
 * {@code BlockRenderer.getVertexColors} of Sodium 0.5 (Rubidium, Embeddium), or {@code BlockRenderer.renderQuad} of its older builds. Sodium 0.8
 * has neither method, nor their context and quad types, and it draws the blocks outside chunks itself too, so the quads kept their untinted (mostly grey) colours.
 *
 * <p>{@link #tint} does the hook's work in 0.8's {@code colorizeQuad} ({@code SodiumQuadTintMixin}): same index, same sprite check, the colour from the
 * mod's own {@code QuadTintingHelper}, for every block, also one without a block colour. The colour is multiplied with the quad's own vertex
 * colours as 0.8 does with every tint; the old hook's array was used alone by Rubidium and multiplied by Embeddium (the same for the white
 * vertex colours of a block model).
 *
 * <p>Embeddium for 1.21.1 still has {@code getVertexColors}, in a package of its own; {@link #colors} answers there ({@code EmbeddiumQuadTintMixin}).
 *
 * <p>Read in Fusion 1.2.11a (1.20.1), 1.3.18 (1.19.2) and 1.3.17 (1.16.5, 1.17.1), Sodium 0.8.15. Both mods are reached reflectively. A native
 * build of Fusion brings its own hooks and is left alone.
 */
public final class FusionQuadTint {
    private FusionQuadTint() {}

    /** {@code BaseModelQuad}'s tint index for a texture with a tinting. */
    public static final int TINT_INDEX = 39216;

    private static final String MOD = "com.supermartijn642.fusion.";
    private static volatile Tinting tinting;
    private static volatile boolean resolved;
    private static volatile Quads quads;
    private static volatile boolean failed;

    /** Finds a class by name, null when there is none. */
    interface Types {
        Class<?> find(String name);
    }

    /**
     * Colours a quad of the mod's tinted textures.
     *
     * @param renderer Sodium's block renderer (its {@code level}, {@code state} and {@code pos} are the block's)
     * @return whether the quad was coloured here; false leaves it to Sodium
     */
    public static boolean tint(Object renderer, Object quad) {
        if (failed) return false;
        try {
            Tinting mod = tinting();
            if (mod == null) return false;
            Quads access = quads;
            if (access == null) quads = access = new Quads(renderer.getClass(), quad.getClass(), FusionQuadTint::find);
            return tint(mod, access, renderer, quad);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return failed(e);
        }
    }

    /**
     * Embeddium's side: the four colours it multiplies with a quad's own ({@code BlockRenderer.getVertexColors}), as the old hook answered them.
     *
     * @return whether they were filled in; false leaves the quad to Embeddium
     */
    public static boolean colors(DrawnBlock block, Object sprite, int[] colors) {
        if (failed) return false;
        try {
            Tinting mod = tinting();
            return mod != null && colors(mod, sprite, block.state(), block.localSlice(), block.pos(), colors);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return failed(e);
        }
    }

    static boolean colors(Tinting mod, Object sprite, Object state, Object level, Object pos, int[] colors) throws ReflectiveOperationException {
        Object kind = mod.of(sprite);
        if (kind == null) return false;
        Arrays.fill(colors, FastColor.ABGR32.fromArgb32(mod.color(kind, state, level, pos) | 0xFF000000));
        return true;
    }

    private static Tinting tinting() throws ReflectiveOperationException {
        if (!resolved) {
            tinting = InPlaceMods.isInPlaceNamespace("fusion") ? Tinting.of(FusionQuadTint::find) : null;
            resolved = true;
        }
        return tinting;
    }

    private static boolean failed(Exception e) {
        failed = true;
        Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        LoggerFactory.getLogger("LegacyConnector/Render").warn("Fusion's tinted textures keep their own colours: this build of Fusion or of the chunk"
                + " renderer has other members", cause);
        return false;
    }

    static boolean tint(Tinting mod, Quads access, Object renderer, Object quad) throws ReflectiveOperationException {
        Object kind = mod.of(access.sprite(quad));
        if (kind == null) return false;
        color(mod, kind, access, renderer, quad);
        return true;
    }

    static void color(Tinting mod, Object kind, Quads access, Object renderer, Object quad) throws ReflectiveOperationException {
        int color = mod.color(kind, access.state.get(renderer), access.level.get(renderer), access.pos.get(renderer)) | 0xFF000000;
        for (int vertex = 0; vertex < 4; vertex++) {
            access.setColor.invoke(quad, vertex, access.multiply.invoke(null, color, access.color.invoke(quad, vertex)));
        }
    }

    private static Class<?> find(String name) {
        try {
            return Class.forName(name, false, FusionQuadTint.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    /** The mod's side: which tinting a sprite has, and its colour at a position. */
    static final class Tinting {
        private final Method color, tintingOfData;
        /** 1.3: {@code SpriteHelper.getTextureInstance(sprite)}, then {@code getCustomData()}; null in 1.2. */
        private final Method instance, customData;
        /** 1.2: {@code BaseTextureSprite.data()}. */
        private final Method spriteData;

        private Tinting(Method color, Method tintingOfData, Method instance, Method customData, Method spriteData) {
            this.color = color;
            this.tintingOfData = tintingOfData;
            this.instance = instance;
            this.customData = customData;
            this.spriteData = spriteData;
        }

        /** Null for a build without tinted textures (1.1). */
        static Tinting of(Types types) throws ReflectiveOperationException {
            Class<?> helper = types.find(MOD + "texture.QuadTintingHelper");
            if (helper == null) return null;
            Method color = null;
            for (Method m : helper.getDeclaredMethods()) {
                if (m.getName().equals("getColor") && Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 4) color = m;
            }
            if (color == null) throw new NoSuchMethodException("QuadTintingHelper.getColor");
            // QuadTinting is nested in BaseTextureData, whose package differs between 1.2 and 1.3
            Method tintingOfData = color.getParameterTypes()[0].getDeclaringClass().getMethod("getTinting");
            Class<?> sprites = types.find(MOD + "api.texture.SpriteHelper");
            if (sprites != null) {
                for (Method m : sprites.getMethods()) {
                    if (m.getName().equals("getTextureInstance") && m.getParameterCount() == 1) {
                        return new Tinting(color, tintingOfData, m, m.getReturnType().getMethod("getCustomData"), null);
                    }
                }
            }
            Class<?> sprite = types.find(MOD + "texture.types.base.BaseTextureSprite");
            if (sprite == null) throw new ClassNotFoundException("BaseTextureSprite");
            return new Tinting(color, tintingOfData, null, null, sprite.getMethod("data"));
        }

        /** The {@code QuadTinting} of a sprite, null for another sprite or a texture without one. */
        Object of(Object sprite) throws ReflectiveOperationException {
            if (sprite == null) return null;
            Object data;
            if (instance != null) {
                Object texture = instance.invoke(null, sprite);
                data = texture == null ? null : customData.invoke(texture);
            } else {
                data = spriteData.getDeclaringClass().isInstance(sprite) ? spriteData.invoke(sprite) : null;
            }
            return tintingOfData.getDeclaringClass().isInstance(data) ? tintingOfData.invoke(data) : null;
        }

        /** ARGB, as Sodium 0.8 colours quads (0.5 wanted ABGR, to which the old hook converted). */
        int color(Object kind, Object state, Object level, Object pos) throws ReflectiveOperationException {
            return (int) color.invoke(null, kind, state, level, pos);
        }
    }

    /** Sodium's side: the block a renderer is at and the quad's colours. */
    static final class Quads {
        private final Field level, state, pos;
        private final Method sprite, color, setColor, multiply;
        private final Object finder;

        Quads(Class<?> renderer, Class<?> quad, Types types) throws ReflectiveOperationException {
            level = field(renderer, "level");
            state = field(renderer, "state");
            pos = field(renderer, "pos");
            color = method(quad, "color", int.class);
            setColor = method(quad, "color", int.class, int.class);
            // the renderer's own way to a quad's sprite: the one it was baked with, else the one at its coordinates
            Method find = null;
            for (Class<?> c = quad; c != null && find == null; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals("sprite") && m.getParameterCount() == 1 && TextureAtlasSprite.class.isAssignableFrom(m.getReturnType())) find = m;
                }
            }
            if (find == null) throw new NoSuchMethodException(quad.getName() + ".sprite");
            find.setAccessible(true);
            sprite = find;
            Class<?> finders = types.find("net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache");
            if (finders == null) throw new ClassNotFoundException("SpriteFinderCache");
            finder = finders.getMethod("forBlockAtlas").invoke(null);
            Class<?> mixer = types.find("net.caffeinemc.mods.sodium.api.util.ColorMixer");
            if (mixer == null) throw new ClassNotFoundException("ColorMixer");
            multiply = mixer.getMethod("mulComponentWise", int.class, int.class);
        }

        Object sprite(Object quad) throws ReflectiveOperationException {
            return sprite.invoke(quad, finder);
        }

        private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException next) {
                    // declared by a superclass
                }
            }
            throw new NoSuchFieldException(owner.getName() + "." + name);
        }

        private static Method method(Class<?> owner, String name, Class<?>... args) throws NoSuchMethodException {
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod(name, args);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException next) {
                    // declared by a superclass
                }
            }
            throw new NoSuchMethodException(owner.getName() + "." + name);
        }
    }
}
