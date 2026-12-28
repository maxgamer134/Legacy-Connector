package org.kylebeep.legacyconnector.mixinplugin.late;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Applies {@code LivingRenderParts1144Mixin} to the game's {@code LivingEntityRenderer} in a JVM of its own (arguments: the file for the class, the config),
 * loads that class, which verifies it, and calls the three merged handlers on a renderer that has neither of 1.14's parts, with an original call that records itself.
 */
public final class LivingRenderPartsRun {
    static final String TARGET = "net.minecraft.client.renderer.entity.LivingEntityRenderer";

    private LivingRenderPartsRun() {}

    /** A renderer of the game or of any other mod. */
    public static class Plain extends LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> {
        public Plain(EntityRendererProvider.Context context) {
            super(context, null, 0.0F);
        }

        @Override
        public Identifier getTextureLocation(LivingEntity entity) {
            return null;
        }
    }

    private static final class Ref implements LocalRef<float[]> {
        private float[] value;

        @Override
        public float[] get() {
            return value;
        }

        @Override
        public void set(float[] v) {
            value = v;
        }
    }

    /** The mixed class and the renderer above come from here, everything else from the class path. */
    private static final class Mixed extends ClassLoader {
        private final byte[] target;

        Mixed(byte[] target) {
            super(LivingRenderPartsRun.class.getClassLoader());
            this.target = target;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            boolean fixture = name.equals(Plain.class.getName());
            if (!fixture && !name.equals(TARGET)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c != null) return c;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    byte[] b = fixture ? in.readAllBytes() : target;
                    return defineClass(name, b, 0, b.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Mixins.addConfiguration(args[1]);
        var transformer = FixtureMixinService.factory().createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        byte[] mixed;
        try (InputStream in = LivingRenderPartsRun.class.getClassLoader().getResourceAsStream(TARGET.replace('.', '/') + ".class")) {
            mixed = transformer.transformClassBytes(TARGET, TARGET, in.readAllBytes());
        }
        Files.write(Path.of(args[0]), mixed);

        Class<?> plain = new Mixed(mixed).loadClass(Plain.class.getName());
        Object renderer = allocate(plain); // initialises, so verifies, the mixed class
        if (plain.getSuperclass() == LivingEntityRenderer.class) throw new AssertionError("the class without the mixin");
        System.out.println("loaded=" + plain.getSuperclass().getName());
        for (String handler : List.of("posed1144", "model1144", "layers1144")) {
            for (boolean posed : new boolean[] {false, true}) {
                Ref ref = new Ref();
                if (posed) ref.value = new float[5];
                System.out.println("plain " + handler + (posed ? " set" : "") + ": " + call(plain, renderer, handler, ref));
            }
        }
    }

    /** What the handler did: how often the original ran, whether it got the handler's own arguments and its result came back, and whether the pose was kept. */
    private static String call(Class<?> type, Object renderer, String handler, Ref ref) throws Exception {
        Method found = null;
        for (Method m : type.getSuperclass().getDeclaredMethods()) if (m.getName().endsWith("$legacyconnector$" + handler)) found = m;
        if (found == null) return "no handler";
        found.setAccessible(true);
        Class<?>[] types = found.getParameterTypes();
        Object[] given = new Object[types.length];
        int[] calls = {0};
        Object[][] got = new Object[1][];
        Iterator<?> result = List.of("layer").iterator();
        int operation = -1;
        for (int i = 0; i < types.length; i++) {
            if (types[i] == Operation.class) {
                operation = i;
                given[i] = (Operation<Object>) a -> {
                    calls[0]++;
                    got[0] = a;
                    return handler.equals("layers1144") ? result : null;
                };
            } else if (types[i] == LocalRef.class) given[i] = ref;
            else if (types[i] == float.class) given[i] = i + 0.5F;
            else if (types[i] == int.class) given[i] = i;
            else if (types[i] == List.class) given[i] = List.of("layer");
        }
        float[] before = ref.value;
        Object back = found.invoke(renderer, given);
        boolean same = got[0] != null && java.util.Arrays.equals(got[0], java.util.Arrays.copyOf(given, operation));
        boolean returned = !handler.equals("layers1144") || back == result;
        return "original=" + calls[0] + " arguments=" + same + " result=" + returned + " pose=" + (ref.value == before ? "kept" : "written");
    }

    private static Object allocate(Class<?> type) throws Exception {
        Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
    }
}
