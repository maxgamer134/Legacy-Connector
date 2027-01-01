package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import legacyconnector.v1_12_2.net.minecraft.client.gui.MapItemRenderer;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The state a map is drawn in and the one it leaves behind (MapItemRenderer.Instance of 1.12.2, its bytecode). */
class MapDrawingState1122Test {
    private static final Pattern STATE = Pattern.compile("GSM\\.(en|dis)able(Blend|Alpha).*|GSM\\.(tryB|b)lendFunc.*|BB\\.draw");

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

    /** A mod's own map: it is drawn from the picture the mod may have written. */
    static class OwnMap extends MapData {
        OwnMap() {
            super("ownmap_0");
        }
    }

    private static net.minecraft.client.Minecraft client() throws ReflectiveOperationException {
        var textures = Allocated.of(net.minecraft.client.renderer.texture.TextureManager.class);
        Allocated.set(textures, net.minecraft.client.renderer.texture.TextureManager.class, "byPath", new java.util.HashMap<>());
        var client = Allocated.of(net.minecraft.client.Minecraft.class);
        Allocated.set(client, net.minecraft.client.Minecraft.class, "textureManager", textures);
        return client;
    }

    /** Names a texture without the client's textures. */
    static class Textures extends legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager {
        Textures() {
            super(null);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getDynamicTextureLocation(String name,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture texture) {
            return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("test", "map");
        }
    }

    @Test
    void thePictureIsBlendedAndItsIconsAreNot() throws Exception {
        MapData data = new OwnMap();
        data.mapDecorations.put("a", new MapDecoration(MapDecoration.Type.PLAYER, (byte) 0, (byte) 0, (byte) 0));
        var renderer = new MapItemRenderer(new Textures());
        var game = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        game.setAccessible(true);
        Object before = game.get(null);
        game.set(null, client()); // the map's own texture is asked for by its number
        try {
            assertEquals(List.of("GSM.enableBlend[]", "GSM.tryBlendFuncSeparate[1, 771, 0, 1]", "GSM.disableAlpha[]", "BB.draw", "GSM.enableAlpha[]",
                    "GSM.disableBlend[]", "BB.draw"), calls(() -> renderer.renderMap(data, false)));
        } finally {
            game.set(null, before);
        }
    }

    /** The game's own renderer draws a map of the game's class; what the caller draws next finds the state 1.12.2 left. */
    @Test
    void aMapOfTheGameLeavesTheSameState() throws Exception {
        assertEquals(List.of("GSM.tryBlendFuncSeparate[1, 771, 0, 1]", "GSM.enableAlpha[]", "GSM.disableBlend[]"),
                calls(() -> new MapItemRenderer(null).renderMap(new MapData("plain"), false)));
    }
}
