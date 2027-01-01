package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.net.minecraft.client.gui.MapItemRenderer;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapData;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;

/** The state a map is drawn in and the one it leaves behind (MapItemRenderer.Instance of 1.7.10, its bytecode): blended, since unmapped places are nearly see-through. */
class MapDrawingState1710Test {
    private static final Pattern STATE = Pattern.compile("GL11\\.gl(En|Dis)able\\[(3008|3042)\\]|OGH\\.glBlendFunc.*|GL11\\.glBlendFunc.*|T7\\.draw");

    /** Takes every vertex and keeps none. */
    private static final VertexConsumer ANYWHERE = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
            new Class<?>[] {VertexConsumer.class}, (proxy, method, args) -> method.getReturnType() == void.class ? null : proxy);

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static Object trace(String method) throws Exception {
        var m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    /** The blending and alpha test calls of the drawing, and its draws, in order: GL itself runs on the render thread only, which no test has. */
    private static List<String> calls(Runnable drawing) throws Exception {
        RenderContext.beginWorld(new PoseStack(), type -> ANYWHERE, 0, OverlayTexture.NO_OVERLAY);
        List<?> ops;
        trace("start");
        try {
            org.kylebeep.legacyconnector.core.pack.GeneratedPack.whileBuilding(drawing); // binds no texture: there is no client
        } finally {
            ops = (List<?>) trace("stop");
            RenderContext.end();
        }
        List<String> out = new ArrayList<>();
        for (Object o : ops) {
            var op = (RenderTrace.Op) o;
            String call = op.name() + (op.name().endsWith(".draw") ? "" : Arrays.toString(op.args()));
            if (STATE.matcher(call).matches()) out.add(call);
        }
        return out;
    }

    /** A map whose texture is there already. */
    private static void draw(MapData data, boolean onFrame) throws Exception {
        var renderer = new MapItemRenderer(null);
        var make = MapItemRenderer.class.getDeclaredMethod("instance", MapData.class);
        make.setAccessible(true);
        Object instance = make.invoke(renderer, data);
        var location = instance.getClass().getDeclaredField("location");
        location.setAccessible(true);
        location.set(instance, net.minecraft.resources.ResourceLocation.withDefaultNamespace("map"));
        renderer.func_148250_a(data, onFrame);
    }

    private static List<String> drawn(boolean onFrame) throws Exception {
        MapData data = new MapData("modmap_0");
        data.playersVisibleOnMap.put("a", data.new MapCoord((byte) 0, (byte) 0, (byte) 0, (byte) 0));
        data.playersVisibleOnMap.put("b", data.new MapCoord((byte) 1, (byte) 0, (byte) 0, (byte) 0));
        return calls(() -> {
            try {
                draw(data, onFrame);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void thePictureIsBlendedAndItsIconsAreNot() throws Exception {
        List<String> picture = List.of("GL11.glEnable[3042]", "OGH.glBlendFunc[1, 771, 0, 1]", "GL11.glDisable[3008]", "T7.draw",
                "GL11.glEnable[3008]", "GL11.glDisable[3042]");
        List<String> both = new ArrayList<>(picture);
        both.add("T7.draw");
        List<String> onFrame = List.copyOf(both);
        both.add("T7.draw");
        assertEquals(both, drawn(false));
        assertEquals(onFrame, drawn(true), "a frame shows the frames' icons only");
    }
}
