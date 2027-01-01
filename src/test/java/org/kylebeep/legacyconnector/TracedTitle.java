package org.kylebeep.legacyconnector;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;
import org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists;

/** The drawing calls a title screen makes behind its buttons, in a window of 854 to 480: GL itself runs on the render thread only, which no test has. */
public final class TracedTitle {
    private TracedTitle() {}

    private static Object trace(String method) throws ReflectiveOperationException {
        var m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    /** {@code renderSkybox(0, 0, partialTicks)} of the menu. */
    public static List<RenderTrace.Op> skybox(Class<?> menuClass, Object menu, float partialTicks) throws ReflectiveOperationException {
        Method draw = menuClass.getDeclaredMethod("renderSkybox", int.class, int.class, float.class);
        draw.setAccessible(true);
        Method decode = Class.forName("org.kylebeep.legacyconnector.client.renderoracle.Convert1122").getDeclaredMethod("convert", Object.class);
        decode.setAccessible(true);
        var converter = RenderTrace.class.getDeclaredField("converter");
        converter.setAccessible(true);
        Object before = converter.get(null);
        List<RenderTrace.Op> calls = new ArrayList<>();
        try (RunningGame game = new RunningGame()) {
            var window = Allocated.of(com.mojang.blaze3d.platform.Window.class);
            Allocated.set(window, com.mojang.blaze3d.platform.Window.class, "framebufferWidth", 854);
            Allocated.set(window, com.mojang.blaze3d.platform.Window.class, "framebufferHeight", 480);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "window", window);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "mainRenderTarget", Allocated.of(com.mojang.blaze3d.pipeline.MainTarget.class));
            converter.set(null, (Function<Object, Object>) a -> {
                try {
                    return decode.invoke(null, a);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            // as a display list that is only compiled: the draws are kept there, as there is nothing to draw into
            int list = DisplayLists.generate(1);
            try {
                org.kylebeep.legacyconnector.v1_7_10.client.NoPicture.during(() -> DisplayLists.compile(list, () -> {
                    try {
                        trace("start");
                        draw.invoke(menu, 0, 0, partialTicks);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e.getCause() == null ? e : e.getCause());
                    }
                }));
            } finally {
                DisplayLists.delete(list, 1);
            }
        } finally {
            for (Object op : (List<?>) trace("stop")) calls.add((RenderTrace.Op) op);
            converter.set(null, before);
        }
        return calls;
    }

    /** The calls of that name, their arguments as text, without the Tessellator they were made on. */
    public static List<String> named(List<RenderTrace.Op> calls, String name) {
        return calls.stream().filter(c -> c.name().equals(name)).map(c -> java.util.Arrays.stream(c.args()).map(String::valueOf)
                .filter(a -> !a.contains(".Tessellator@")).toList().toString()).toList();
    }
}
