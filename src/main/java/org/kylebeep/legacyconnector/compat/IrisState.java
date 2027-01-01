package org.kylebeep.legacyconnector.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Iris's state, read reflectively so Legacy Connector does not depend on Iris: whether a shader pack renders right now
 * ({@code IrisApi.getInstance().isShaderPackInUse()}), whether the shadow pass is being drawn ({@code isRenderingShadowPass()}),
 * and the class Iris's batched entity rendering sorts a render type into ({@code BlendingStateHolder}). Everything answers
 * "no Iris" when Iris is not installed or its API cannot be reached.
 */
public final class IrisState {
    private static volatile boolean resolved;
    private static MethodHandle inUse, shadowPass, currentPack;
    /** {@code Iris.getPipelineManager()}, {@code getPipelineNullable()}, {@code ShaderRenderingPipeline.shouldOverrideShaders()}; null when unreachable. */
    private static MethodHandle pipelineManager, pipelineNullable, overridesShaders;
    private static Class<?> shaderPipeline;
    private static ThreadLocal<Boolean> skipExtension;
    private static Class<?> blendingHolder;
    private static MethodHandle getTransparency, setTransparency, transparencyValueOf;
    /** {@code render.irisCompat}: the adaptations of legacy rendering to a shader pack (see docs/wiki/Rendering.md). */
    private static final boolean COMPAT = org.kylebeep.legacyconnector.core.LegacyConfig.renderIrisCompat();

    private IrisState() {}

    public static Boolean shaderPackInUse() {
        if (!resolved) resolve();
        if (inUse == null) return null;
        try {
            return (boolean) inUse.invoke();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Iris is installed and its API answers. */
    public static boolean installed() {
        if (!resolved) resolve();
        return inUse != null;
    }

    /**
     * A shader pack renders, or (before the world's pipeline exists: mod loading, the title screen) Iris has loaded one ({@code Iris.getCurrentPack()},
     * present only while shaders are on and a pack is chosen). Null without Iris.
     */
    public static Boolean shadersOn() {
        Boolean now = shaderPackInUse();
        if (now == null) return null;
        if (now) return true;
        if (currentPack == null) return false;
        try {
            return ((java.util.Optional<?>) currentPack.invoke()).isPresent();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Runs {@code make} (constructing a {@code BufferBuilder}) so that Iris keeps the vertex format it is given: with a shader pack, Iris widens every
     * {@code BLOCK} / {@code NEW_ENTITY} builder made during level rendering to its own terrain / entity format ({@code ImmediateState.skipExtension}
     * off). A legacy mod's own builder (its {@code new BufferBuilder(capacity)}) is read back byte by byte in the format the mod asked for, so it must
     * keep that format. Plain {@code make.get()} without Iris.
     */
    public static <T> T unextended(java.util.function.Supplier<T> make) {
        if (!resolved) resolve();
        ThreadLocal<Boolean> skip = skipExtension;
        if (skip == null) return make.get();
        Boolean before = skip.get();
        skip.set(Boolean.TRUE);
        try {
            return make.get();
        } finally {
            skip.set(before);
        }
    }

    /** A shader pack is in use and legacy rendering adapts to it ({@code render.irisCompat}). */
    public static boolean compatPack() {
        if (!COMPAT) return false;
        Boolean b = shaderPackInUse();
        return b != null && b;
    }

    /**
     * A shader pack is in use, Iris replaces the core shaders right now and legacy rendering adapts to it ({@code render.irisCompat}): Iris's
     * {@code ShaderRenderingPipeline.shouldOverrideShaders()}, true while it renders the level into its own targets. Outside that (a screen, the HUD)
     * Iris draws with the game's core shaders, and any other program draws as without a pack. When that answer cannot be read, {@link #compatPack}.
     */
    public static boolean overridingShaders() {
        if (!compatPack()) return false;
        MethodHandle manager = pipelineManager, nullable = pipelineNullable, overrides = overridesShaders;
        if (manager == null || nullable == null || overrides == null) return true;
        try {
            Object pipeline = nullable.invoke(manager.invoke());
            return shaderPipeline.isInstance(pipeline) && (boolean) overrides.invoke(pipeline);
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Iris draws its shadow map right now (entities and block entities, legacy renderers included, are drawn a second time
     * from the sun) and legacy rendering adapts to it ({@code render.irisCompat}). Only meaningful on the render thread.
     */
    public static boolean compatShadowPass() {
        return COMPAT && shadowPass();
    }

    private static volatile boolean phaseResolved;
    private static MethodHandle currentPhase;
    private static Object blockEntities;

    /**
     * Iris draws block entities right now ({@code GbufferPrograms.getCurrentPhase()}): the entity shaders, the one for glowing eyes too, all take the
     * pack's block entity program then. False without Iris or when that class changed. Only meaningful on the render thread.
     */
    public static boolean blockEntityPhase() {
        if (!phaseResolved) {
            phaseResolved = true;
            try {
                Class<?> phase = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPhase");
                blockEntities = phase.getField("BLOCK_ENTITIES").get(null);
                currentPhase = MethodHandles.publicLookup().findStatic(Class.forName("net.irisshaders.iris.layer.GbufferPrograms"), "getCurrentPhase",
                        MethodType.methodType(phase));
            } catch (Throwable t) {
                currentPhase = null; // no Iris, or another one
            }
        }
        if (currentPhase == null) return false;
        try {
            return (Object) currentPhase.invoke() == blockEntities;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Iris draws its shadow map right now. */
    public static boolean shadowPass() {
        if (!resolved) resolve();
        if (shadowPass == null) return false;
        try {
            return (boolean) shadowPass.invoke();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Puts a render type into one of the classes Iris's batched entity rendering draws in order (OPAQUE, OPAQUE_DECAL,
     * GENERAL_TRANSPARENT, DECAL, WATER_MASK, LINES): Iris classifies by the vanilla state shards it knows, so a type with a
     * state shard of its own fell into the general class. No-op without Iris.
     */
    public static void setBatchingClass(Object renderType, String transparencyType) {
        if (!resolved) resolve();
        if (setTransparency == null || !blendingHolder.isInstance(renderType)) return;
        try {
            setTransparency.invoke(renderType, transparencyValueOf.invoke(transparencyType));
        } catch (Throwable t) {
            // older or newer Iris without this class: its own classification stays
        }
    }

    /** Gives a render type that wraps another the class Iris's batched rendering gave the wrapped one. */
    public static void copyBatchingClass(Object from, Object to) {
        if (!resolved) resolve();
        if (getTransparency == null || !blendingHolder.isInstance(from) || !blendingHolder.isInstance(to)) return;
        try {
            setTransparency.invoke(to, getTransparency.invoke(from));
        } catch (Throwable t) {
            // keep Iris's own classification
        }
    }

    /** A render type of Iris's solid classes, which are drawn first, goes to its blended class; later classes stay. */
    public static void liftToBlended(Object renderType) {
        if (!resolved) resolve();
        if (getTransparency == null || !blendingHolder.isInstance(renderType)) return;
        try {
            Object now = getTransparency.invoke(renderType);
            if (now instanceof Enum<?> e && e.name().startsWith("OPAQUE")) setBatchingClass(renderType, "GENERAL_TRANSPARENT");
        } catch (Throwable t) {
            // keep Iris's own classification
        }
    }

    /** Whether Iris draws this type with its solid classes, before all blended ones. */
    public static boolean solidClass(Object renderType) {
        if (!resolved) resolve();
        if (getTransparency == null || !blendingHolder.isInstance(renderType)) return false;
        try {
            return getTransparency.invoke(renderType) instanceof Enum<?> e && e.name().startsWith("OPAQUE");
        } catch (Throwable t) {
            return false;
        }
    }

    private static long groups, openGroup;

    /** Iris opened a group (told by {@code IrisGroupMixin}, render thread). */
    public static void groupStarted() {
        openGroup = ++groups;
    }

    public static void groupEnded() {
        openGroup = 0;
    }

    /** A number for Iris's open group, another one for each; 0 when none is open or nothing tells. */
    public static long group() {
        return openGroup;
    }

    private static volatile boolean groupsResolved;
    private static Class<?> groupable, wrapper;
    private static MethodHandle maybeStartGroup, endGroup, original;

    /**
     * The buffer source behind {@code buffers}: under a shader pack Iris hands each entity and block entity renderer a wrapper, which marks the
     * types it is asked for. Geometry still goes through the wrapper; only what batches it is asked for here.
     */
    public static net.minecraft.client.renderer.MultiBufferSource unwrapped(net.minecraft.client.renderer.MultiBufferSource buffers) {
        if (!groupsResolved) resolveGroups();
        try {
            for (int i = 0; i < 4 && wrapper != null && wrapper.isInstance(buffers); i++)
                buffers = (net.minecraft.client.renderer.MultiBufferSource) original.invoke(buffers);
        } catch (Throwable t) {
            // as it is
        }
        return buffers;
    }

    /** The buffer source is Iris's batching one: it sorts render types by class and cannot be flushed while the level is drawn. */
    public static boolean batches(Object source) {
        if (!groupsResolved) resolveGroups();
        return groupable != null && groupable.isInstance(source);
    }

    /** Starts a group, in which Iris keeps the order of the types of a class; false when one is open already or cannot be started. */
    public static boolean startGroup(Object source) {
        try {
            return batches(source) && (boolean) maybeStartGroup.invoke(source);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void endGroup(Object source) {
        try {
            if (batches(source)) endGroup.invoke(source);
        } catch (Throwable t) {
            // the group was ended already
        }
    }

    private static synchronized void resolveGroups() {
        if (groupsResolved) return;
        try {
            Class<?> c = Class.forName("net.irisshaders.batchedentityrendering.impl.Groupable");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            maybeStartGroup = lookup.findVirtual(c, "maybeStartGroup", MethodType.methodType(boolean.class));
            endGroup = lookup.findVirtual(c, "endGroup", MethodType.methodType(void.class));
            groupable = c;
        } catch (Throwable t) {
            groupable = null; // no Iris
        }
        try {
            Class<?> c = Class.forName("net.irisshaders.iris.layer.BufferSourceWrapper");
            original = MethodHandles.publicLookup().findVirtual(c, "getOriginal", MethodType.methodType(net.minecraft.client.renderer.MultiBufferSource.class));
            wrapper = c;
        } catch (Throwable t) {
            wrapper = null;
        }
        groupsResolved = true;
    }

    /** The fields Iris adds to the level renderer for the level render that runs: its pipeline and its batching source. Null: not looked up yet. */
    private static java.util.List<java.lang.reflect.Field> levelFields;

    /**
     * Iris keeps the pipeline of the running level render in a field of the level renderer and clears it at the end of {@code renderLevel}, also
     * without a shader pack: after a render nested in the frame the frame's own next step found none. Answers the action that puts the fields back;
     * it does nothing without Iris. Render thread only.
     */
    public static Runnable keepLevelRender(net.minecraft.client.renderer.LevelRenderer renderer) {
        if (!installed()) return () -> {};
        java.util.List<java.lang.reflect.Field> fields = levelFields;
        if (fields == null) {
            fields = new java.util.ArrayList<>();
            for (java.lang.reflect.Field f : net.minecraft.client.renderer.LevelRenderer.class.getDeclaredFields()) {
                String type = f.getType().getName();
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !type.equals("net.irisshaders.iris.pipeline.WorldRenderingPipeline")
                        && !type.equals("net.irisshaders.batchedentityrendering.impl.Groupable")) continue;
                try {
                    f.setAccessible(true);
                    fields.add(f);
                } catch (RuntimeException e) {
                    // stays as the nested render leaves it
                }
            }
            levelFields = fields;
        }
        Object[] values = new Object[fields.size()];
        try {
            for (int i = 0; i < values.length; i++) values[i] = fields.get(i).get(renderer);
        } catch (IllegalAccessException e) {
            return () -> {};
        }
        java.util.List<java.lang.reflect.Field> kept = fields;
        return () -> {
            try {
                for (int i = 0; i < values.length; i++) kept.get(i).set(renderer, values[i]);
            } catch (IllegalAccessException e) {
                // cannot happen: they were read above
            }
        };
    }

    private static volatile boolean counterResolved;
    private static MethodHandle beginFrame;

    /**
     * Counts one more frame for Iris ({@code SystemTimeUniforms.COUNTER.beginFrame()}). Its programs read the camera, the view matrices and the
     * sun once per counted frame, and it counts once per frame of the game: a level drawn a second time within that frame, from another camera,
     * is a frame of its own for them. No-op without Iris.
     */
    public static void newFrame() {
        if (!installed()) return;
        if (!counterResolved) {
            counterResolved = true;
            try {
                Object counter = Class.forName("net.irisshaders.iris.uniforms.SystemTimeUniforms").getField("COUNTER").get(null);
                beginFrame = MethodHandles.publicLookup().findVirtual(counter.getClass(), "beginFrame", MethodType.methodType(void.class)).bindTo(counter);
            } catch (Throwable t) {
                beginFrame = null; // another Iris: its uniforms keep the frame's first camera
            }
        }
        if (beginFrame == null) return;
        try {
            beginFrame.invoke();
        } catch (Throwable t) {
            // the counter stays
        }
    }

    private static volatile boolean capturedResolved;
    private static MethodHandle currentAlphaTest;

    /**
     * The alpha test reference of the Iris program applied last ({@code CapturedRenderingState.INSTANCE.getCurrentAlphaTest()}): Iris 1.8.14's
     * {@code ExtendedShader.apply} sets it to the program's own cut-off (its {@code ShaderKey}'s {@code AlphaTests}: 1e-4, 0.1, or
     * {@code Float.MAX_VALUE} for the per-vertex test) before it uploads the uniforms, and that cut-off is compiled into the program as
     * {@code if (!(alpha > ref)) discard;}. NaN without Iris or when that class changed.
     */
    public static float programAlphaTest() {
        if (!capturedResolved) resolveCaptured();
        MethodHandle h = currentAlphaTest;
        if (h == null) return Float.NaN;
        try {
            return (float) h.invoke();
        } catch (Throwable t) {
            return Float.NaN;
        }
    }

    /** The chosen shader pack's name ({@code Iris.getCurrentPackName()}), or "shader pack" when it cannot be read. */
    public static String packName() {
        try {
            Object name = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
            return name instanceof String n && !n.isEmpty() ? n : "shader pack";
        } catch (Throwable t) {
            return "shader pack";
        }
    }

    private static synchronized void resolveCaptured() {
        if (capturedResolved) return;
        try {
            Class<?> c = Class.forName("net.irisshaders.iris.uniforms.CapturedRenderingState");
            Object instance = c.getField("INSTANCE").get(null);
            currentAlphaTest = MethodHandles.publicLookup().findVirtual(c, "getCurrentAlphaTest", MethodType.methodType(float.class)).bindTo(instance);
        } catch (Throwable t) {
            currentAlphaTest = null;
            if (installed()) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Iris").info(
                    "Iris's CapturedRenderingState.getCurrentAlphaTest is not reachable ({}); legacy alpha tests are passed to shader packs without comparing Iris's own cut-off", t.toString());
        }
        capturedResolved = true;
    }

    private static synchronized void resolve() {
        if (resolved) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            inUse = lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
            try {
                shadowPass = lookup.findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(instance);
            } catch (ReflectiveOperationException e) {
                shadowPass = null;
            }
            try {
                currentPack = lookup.findStatic(Class.forName("net.irisshaders.iris.Iris"), "getCurrentPack", MethodType.methodType(java.util.Optional.class));
            } catch (Throwable e) {
                currentPack = null;
            }
            try {
                Class<?> managerClass = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
                Class<?> pipeline = Class.forName("net.irisshaders.iris.pipeline.ShaderRenderingPipeline");
                MethodHandle manager = lookup.findStatic(Class.forName("net.irisshaders.iris.Iris"), "getPipelineManager", MethodType.methodType(managerClass))
                        .asType(MethodType.methodType(Object.class));
                MethodHandle nullable = lookup.findVirtual(managerClass, "getPipelineNullable",
                        MethodType.methodType(Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline")))
                        .asType(MethodType.methodType(Object.class, Object.class));
                MethodHandle overrides = lookup.findVirtual(pipeline, "shouldOverrideShaders", MethodType.methodType(boolean.class))
                        .asType(MethodType.methodType(boolean.class, Object.class));
                shaderPipeline = pipeline;
                pipelineManager = manager;
                pipelineNullable = nullable;
                overridesShaders = overrides;
            } catch (Throwable e) {
                pipelineManager = null; // another Iris: overridingShaders() answers as compatPack()
            }
        } catch (Throwable t) {
            inUse = null; // no Iris
            shadowPass = null;
        }
        try {
            @SuppressWarnings("unchecked")
            ThreadLocal<Boolean> skip = (ThreadLocal<Boolean>) Class.forName("net.irisshaders.iris.vertices.ImmediateState").getField("skipExtension").get(null);
            skipExtension = skip;
        } catch (Throwable t) {
            skipExtension = null; // no Iris, or it no longer widens formats this way
        }
        try {
            Class<?> holder = Class.forName("net.irisshaders.batchedentityrendering.impl.BlendingStateHolder");
            Class<?> type = Class.forName("net.irisshaders.batchedentityrendering.impl.TransparencyType");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            MethodHandle get = lookup.findVirtual(holder, "getTransparencyType", MethodType.methodType(type))
                    .asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle set = lookup.findVirtual(holder, "setTransparencyType", MethodType.methodType(void.class, type))
                    .asType(MethodType.methodType(void.class, Object.class, Object.class));
            MethodHandle valueOf = lookup.findStatic(type, "valueOf", MethodType.methodType(type, String.class))
                    .asType(MethodType.methodType(Object.class, String.class));
            blendingHolder = holder;
            getTransparency = get;
            setTransparency = set;
            transparencyValueOf = valueOf;
        } catch (Throwable t) {
            setTransparency = null; // no Iris, or its batching changed
            getTransparency = null;
        }
        resolved = true;
    }
}
