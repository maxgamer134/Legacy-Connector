package org.kylebeep.legacyconnector.compat.fusion;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.LoggerFactory;

/**
 * PACK COMPAT (mod id "fusion" 1.3, translated from Forge 1.14-1.20.1, with Sodium 0.8): the other things Fusion 1.3 hooks into Sodium 0.5 (Rubidium,
 * Embeddium) for. Its mixin plugin looks for the old Sodium's classes, so with 0.8 none of these hooks is even offered:
 * <ul>
 * <li>A block model modifier may give each model it adds a random offset of its own ({@code ModelsByRandomOffset}). The hook in
 * {@code BlockRenderer.renderModel} draws the parts one by one, each at the block's place plus its own offset, in place of the block's offset. Without
 * it the parts are drawn as one model, all at the block's offset. {@link #render} and {@link #offset} do the same in 0.8's {@code renderModel},
 * {@link #renderInContext} in that of Embeddium for 1.21.1, whose packages the mod does not know either.</li>
 * <li>The model conditions on a dimension or a biome ask the level they are given for {@code Dimensional} and {@code BiomeGetter}, which the mod's
 * mixins give to the level, vanilla's chunk region and the old Sodium's {@code WorldSlice}; both answers of the slice come from its level. For any
 * other view the dimension condition counts as the overworld and the biome condition as false. {@link #level} hands them the level behind 0.8's {@code LevelSlice}.</li>
 * <li>An interpolated animation of a cut texture is uploaded by the mod's own {@code InterpolationData}. Sodium overwrites the vanilla method the mod
 * overrides; {@link #upload} calls the mod's, as its hook at the head of that method did.</li>
 * </ul>
 *
 * <p>Read in Fusion 1.3.18 (1.18.2, 1.19.2, 1.20.1) and Sodium 0.8.15. Fusion 1.2 has none of this. A native build of Fusion is left alone.
 */
public final class FusionModelParts {
    private FusionModelParts() {}

    private static final String MOD = "com.supermartijn642.fusion.";
    private static final String PARTS = MOD + "model.modifiers.block.ModelsByRandomOffset";
    private static volatile Parts parts;
    private static volatile boolean resolved;
    private static volatile Uploads uploads;
    private static volatile boolean uploadsResolved;
    private static volatile Field sliceLevel;

    /** Draws one part's model at a block, as the renderer does with a whole model. */
    interface Draw {
        void model(BakedModel part) throws ReflectiveOperationException;
    }

    /** At the head of Sodium's {@code renderModel}: whether the model was drawn here, part by part. */
    public static boolean render(Object renderer, BakedModel model, BlockState state, BlockPos pos, BlockPos origin) {
        Parts mod = parts();
        if (mod == null || !mod.modifier.isInstance(model)) return false;
        try {
            BlockAndTintGetter level = (BlockAndTintGetter) find(renderer.getClass(), "slice").get(renderer);
            // the block entity's data; Sodium gives ModelData an interface of its own
            ModelData data = (ModelData) Declared.publicMethod(level.getClass(), "getPlatformModelData", BlockPos.class).invoke(level, pos);
            Method whole = Declared.publicMethod(renderer.getClass(), "renderModel", BakedModel.class, BlockState.class, BlockPos.class, BlockPos.class);
            draw(mod, model, level, state, pos, state.getOffset(level, pos), model.getModelData(level, pos, state, data),
                    part -> whole.invoke(renderer, part, state, pos, origin));
            return true;
        } catch (InvocationTargetException e) {
            // a model or the renderer itself threw: it reaches the caller, as from the mod's hook
            if (e.getCause() instanceof RuntimeException thrown) throw thrown;
            if (e.getCause() instanceof Error thrown) throw thrown;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException | ClassCastException e) {
            fail("a block model's parts keep the block's own offset", e);
            parts = null;
            return false;
        }
    }

    /**
     * In place of Embeddium's one call of {@code renderModel}, which has everything about the block in one object; {@code draw} makes that call. Whether
     * the model was drawn here, part by part. The place is the object's origin plus the block's offset, so the origin moves by the difference to the part's.
     */
    public static boolean renderInContext(DrawnBlock context, Runnable draw) {
        Parts mod = parts();
        BakedModel model = context.model();
        if (mod == null || !mod.modifier.isInstance(model)) return false;
        try {
            BlockState state = context.state();
            Vec3 blockOffset = state.hasOffsetFunction() ? state.getOffset(context.localSlice(), context.pos()) : Vec3.ZERO;
            drawInContext(mod, context, model, context.localSlice(), state, context.pos(), blockOffset, context.modelData(), draw);
            return true;
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException thrown) throw thrown;
            if (e.getCause() instanceof Error thrown) throw thrown;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException | ClassCastException e) {
            fail("a block model's parts keep the block's own offset", e);
            parts = null;
            return false;
        }
    }

    static void drawInContext(Parts mod, Object context, BakedModel model, BlockAndTintGetter level, BlockState state, BlockPos pos, Vec3 blockOffset,
            ModelData data, Runnable draw) throws ReflectiveOperationException {
        Field drawn = find(context.getClass(), "model");
        Vector3f origin = (Vector3f) find(context.getClass(), "origin").get(context);
        Vector3f start = new Vector3f(origin);
        try {
            draw(mod, model, level, state, pos, blockOffset, data, part -> {
                Vec3 own = mod.part.isInstance(part) ? mod.offset(part) : blockOffset;
                origin.set((float) (start.x + own.x - blockOffset.x), (float) (start.y + own.y - blockOffset.y), (float) (start.z + own.z - blockOffset.z));
                drawn.set(context, part);
                draw.run();
            });
        } finally {
            origin.set(start);
            drawn.set(context, model);
        }
    }

    static void draw(Parts mod, BakedModel model, BlockAndTintGetter level, BlockState state, BlockPos pos, Vec3 blockOffset, ModelData data,
            Draw draw) throws ReflectiveOperationException {
        Object collected = mod.collected.get();
        if (collected == null) mod.collected.set(collected = mod.create.newInstance());
        ReflectiveOperationException[] failure = new ReflectiveOperationException[1];
        try {
            mod.setContext.invoke(collected, pos, blockOffset);
            mod.collect.invoke(model, collected, level, pos, state, data);
            mod.foreach.invoke(collected, (Consumer<Object>) part -> {
                if (failure[0] != null) return;
                try {
                    draw.model((BakedModel) part);
                } catch (ReflectiveOperationException e) {
                    failure[0] = e;
                }
            });
        } finally {
            mod.reset.invoke(collected);
        }
        if (failure[0] != null) throw failure[0];
    }

    /** After Sodium's {@code renderModel} has set the place it draws at (chunk origin plus the block's offset): a part's own offset instead. */
    public static void offset(Object renderer, BakedModel model, BlockPos origin) {
        Parts mod = parts();
        if (mod == null || !mod.part.isInstance(model)) return;
        try {
            Vec3 offset = mod.offset(model);
            ((Vector3f) find(renderer.getClass(), "posOffset").get(renderer))
                    .set((float) (origin.getX() + offset.x), (float) (origin.getY() + offset.y), (float) (origin.getZ() + offset.z));
        } catch (ReflectiveOperationException | ClassCastException e) {
            fail("a block model's parts keep the block's own offset", e);
            parts = null;
        }
    }

    /** The level behind Sodium's or Embeddium's slice, for the mod's dimension and biome conditions; any other view as it is. */
    public static BlockAndTintGetter level(BlockAndTintGetter view) {
        if (view == null) return view;
        String field = switch (view.getClass().getName()) {
            case "net.caffeinemc.mods.sodium.client.world.LevelSlice" -> "level";
            case "org.embeddedt.embeddium.impl.world.WorldSlice" -> "world";
            default -> null;
        };
        if (field == null) return view;
        try {
            Field level = sliceLevel;
            if (level == null) sliceLevel = level = find(view.getClass(), field);
            return (BlockAndTintGetter) level.get(view);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return view;
        }
    }

    /** At the head of vanilla's {@code InterpolationData.uploadInterpolatedFrame}: whether the mod uploaded its own frame. */
    public static boolean upload(Object interpolation, int x, int y, Object ticker) {
        if (!uploadsResolved) {
            uploads = InPlaceMods.isInPlaceNamespace("fusion") ? Uploads.of(FusionModelParts::type) : null;
            uploadsResolved = true;
        }
        Uploads mod = uploads;
        if (mod == null || !mod.type.isInstance(interpolation)) return false;
        try {
            mod.upload.invoke(interpolation, x, y, ticker);
            return true;
        } catch (ReflectiveOperationException e) {
            uploads = null;
            fail("its interpolated animations are drawn by Sodium", e);
            return false;
        }
    }

    private static Parts parts() {
        if (!resolved) {
            try {
                parts = InPlaceMods.isInPlaceNamespace("fusion") ? Parts.of(FusionModelParts::type) : null;
            } catch (ReflectiveOperationException e) {
                fail("a block model's parts keep the block's own offset", e);
            }
            resolved = true;
        }
        return parts;
    }

    private static void fail(String what, Exception e) {
        Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        LoggerFactory.getLogger("LegacyConnector/Render").warn("Fusion under Sodium: {}; this build of Fusion or Sodium has other members", what, cause);
    }

    private static Class<?> type(String name) {
        try {
            return Class.forName(name, false, FusionModelParts.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static Field find(Class<?> owner, String name) throws NoSuchFieldException {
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

    /** The mod's block model modifiers. */
    static final class Parts {
        final Class<?> modifier, part;
        private final Constructor<?> create;
        private final Method setContext, collect, foreach, reset, offset;
        /** One collector a thread, as the mod keeps one for each of the old Sodium's renderers. */
        private final ThreadLocal<Object> collected = new ThreadLocal<>();

        private Parts(Class<?> modifier, Class<?> collector, Class<?> part) throws ReflectiveOperationException {
            this.modifier = modifier;
            this.part = part;
            create = collector.getConstructor();
            setContext = method(collector, "setContext", 2);
            foreach = method(collector, "foreach", 1);
            reset = method(collector, "reset", 0);
            collect = method(modifier, "collectByOffset", 5);
            offset = method(part, "getOffset", 0);
        }

        /** Null for a build without block model modifiers (1.2). */
        static Parts of(FusionQuadTint.Types types) throws ReflectiveOperationException {
            Class<?> modifier = types.find(MOD + "model.modifiers.block.BlockModelModifierBakedModel");
            Class<?> collector = types.find(PARTS), part = types.find(PARTS + "$Entry");
            return modifier == null || collector == null || part == null ? null : new Parts(modifier, collector, part);
        }

        /** The part's offset; its vector class differs between the versions, its getters do not. */
        Vec3 offset(Object model) throws ReflectiveOperationException {
            Object v = offset.invoke(model);
            Class<?> type = offset.getReturnType();
            return new Vec3((float) type.getMethod("x").invoke(v), (float) type.getMethod("y").invoke(v), (float) type.getMethod("z").invoke(v));
        }

        private static Method method(Class<?> owner, String name, int parameters) throws NoSuchMethodException {
            for (Method m : owner.getMethods()) if (m.getName().equals(name) && m.getParameterCount() == parameters && !m.isBridge()) return m;
            throw new NoSuchMethodException(owner.getName() + "." + name);
        }
    }

    /** The mod's own upload of an interpolated frame. */
    record Uploads(Class<?> type, Method upload) {
        static Uploads of(FusionQuadTint.Types types) {
            Class<?> type = types.find(MOD + "texture.FusionSpriteContents$SodiumBypassingInterpolationData");
            if (type == null) return null;
            for (Method m : type.getMethods()) {
                if (m.getName().equals("bypassSodiumUploadInterpolatedFrameOverwrite") && m.getParameterCount() == 3) return new Uploads(type, m);
            }
            return null;
        }
    }
}
