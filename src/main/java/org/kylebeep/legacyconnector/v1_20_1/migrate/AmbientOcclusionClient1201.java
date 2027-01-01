package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.TriState;

/**
 * Forge 37-47's per-state ambient occlusion of a baked model (1.17.1 to 1.20.1 jars): {@code useAmbientOcclusion(state)} and, from Forge 41,
 * {@code useAmbientOcclusion(state, renderType)}. 1.21.1 asks {@code useAmbientOcclusion(state, data, renderType)} (a {@link TriState}); a model that
 * declares the old ones gets that method as a bridge to {@link #useAmbientOcclusion(Object, BlockState, Object, RenderType)}, which asks the
 * render-type form first, then the state form, as Forge's defaults chained them ({@code (state, type)} answered {@code (state)}, which answered
 * {@code useAmbientOcclusion()}: here {@link TriState#DEFAULT}, so the game asks that itself).
 * <p>A model's own method may make a super call of the old shape into the interface default, which the layer answers by asking the 1.21.1 method
 * again ({@link Round7ClientCompat}); re-entered on the same model, the next form of Forge's chain answers instead, so it never loops.
 */
public final class AmbientOcclusionClient1201 {
    private AmbientOcclusionClient1201() {}

    private static final ClassValue<MethodHandle> BY_STATE = declared(MethodType.methodType(boolean.class, BlockState.class));
    private static final ClassValue<MethodHandle> BY_TYPE = declared(MethodType.methodType(boolean.class, BlockState.class, RenderType.class));

    /** The model whose old method runs on this thread, and how far down Forge's chain it is (2: the render-type form, 1: the state form). */
    private record Running(Object model, int level) {}

    private static final ThreadLocal<Running> RUNNING = new ThreadLocal<>();

    /** 1.21.1's {@code useAmbientOcclusion(state, data, renderType)} of a model that declares Forge 37-47's forms. */
    public static TriState useAmbientOcclusion(Object model, BlockState state, Object data, RenderType type) {
        Running outer = RUNNING.get();
        int below = outer != null && outer.model() == model ? outer.level() : 3;
        Class<?> c = model.getClass();
        MethodHandle byType = below > 2 ? BY_TYPE.get(c) : null;
        if (byType != null) return run(model, 2, outer, byType, state, type);
        MethodHandle byState = below > 1 ? BY_STATE.get(c) : null;
        if (byState != null) return run(model, 1, outer, byState, state);
        return TriState.DEFAULT;
    }

    /** Forge 37 to 47 {@code IForgeBakedModel.useAmbientOcclusion(state)}, asked by an override: the model's own flag. */
    public static boolean byDefault(BakedModel self, BlockState state) {
        return self.useAmbientOcclusion();
    }

    /** Forge 41 to 47 {@code useAmbientOcclusion(state, renderType)}, asked by an override: {@code useAmbientOcclusion(state)}. */
    public static boolean byDefault(BakedModel self, BlockState state, RenderType type) {
        MethodHandle own = BY_STATE.get(self.getClass());
        return own == null ? self.useAmbientOcclusion() : run(self, 1, RUNNING.get(), own, state).isTrue();
    }

    private static TriState run(Object model, int level, Running outer, MethodHandle own, Object... args) {
        RUNNING.set(new Running(model, level));
        try {
            Object[] all = new Object[args.length + 1];
            all[0] = model;
            System.arraycopy(args, 0, all, 1, args.length);
            return (boolean) own.invokeWithArguments(all) ? TriState.TRUE : TriState.FALSE;
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        } finally {
            RUNNING.set(outer);
        }
    }

    /** The old method a (translated) mod class declares, on the class or its supers below Object; null when none does. */
    private static ClassValue<MethodHandle> declared(MethodType type) {
        return new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(Class<?> c) {
                for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
                    try {
                        java.lang.reflect.Method m = k.getDeclaredMethod("useAmbientOcclusion", type.parameterArray());
                        if (m.getReturnType() != type.returnType() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                        m.setAccessible(true);
                        return MethodHandles.lookup().unreflect(m);
                    } catch (NoSuchMethodException ignored) {
                        // not on this class
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return null;
                    }
                }
                return null;
            }
        };
    }
}
