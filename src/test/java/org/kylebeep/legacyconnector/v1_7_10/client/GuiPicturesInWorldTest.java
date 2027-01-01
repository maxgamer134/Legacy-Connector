package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Renderers of items and machines call the old {@code Gui} helpers where there is no screen: 1.7.10 and 1.12.2 drew a quad on the current matrix. */
class GuiPicturesInWorldTest {
    private static final class Gui1710 extends legacyconnector.v1_7_10.net.minecraft.client.gui.Gui {
        Gui1710 at(float z) {
            zLevel = z;
            return this;
        }

        void gradient() {
            drawGradientRect(1, 2, 5, 8, 0xFF102030, 0x80405060);
        }
    }

    private static final class Gui1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.Gui {
        Gui1122 at(float z) {
            zLevel = z;
            return this;
        }

        void gradient() {
            drawGradientRect(1, 2, 5, 8, 0xFF102030, 0x80405060);
        }
    }

    /** The corners, in the order of their places: x y z, and what {@code what} (setUv, setColor) was given. */
    private static List<String> corners(String what, Runnable draw) {
        List<String> out = new ArrayList<>();
        VertexConsumer recorder = (VertexConsumer) java.lang.reflect.Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
                (proxy, method, args) -> {
                    boolean place = method.getName().equals("addVertex") && args.length == 3 && args[0] instanceof Float;
                    boolean asked = method.getName().equals(what) && args.length == (what.equals("setUv") ? 2 : 4) && !(args[0] instanceof Float && what.equals("setColor"));
                    if (method.isDefault() && !place && !asked) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                    if (place) out.add(String.format(Locale.ROOT, "%.0f %.0f %.0f", args));
                    if (asked) out.set(out.size() - 1, out.get(out.size() - 1) + (what.equals("setUv") ? String.format(Locale.ROOT, " at %.3f %.3f", args) : " " + java.util.Arrays.toString(args)));
                    return VertexConsumer.class.isAssignableFrom(method.getReturnType()) ? proxy : null;
                });
        RenderContext.beginWorld(new PoseStack(), type -> recorder, 0, OverlayTexture.NO_OVERLAY);
        try {
            draw.run();
        } finally {
            RenderContext.end();
        }
        out.sort(null);
        return out;
    }

    private static List<String> quad(int z, String texture) {
        String[] t = texture.split(" "); // u0 v0 u1 v1
        return List.of("1 2 " + z + " at " + t[0] + " " + t[1], "1 8 " + z + " at " + t[0] + " " + t[3], "5 2 " + z + " at " + t[2] + " " + t[1], "5 8 " + z + " at " + t[2] + " " + t[3]);
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aPictureIsAQuadAtItsDepth() {
        var whole = quad(7, "0.250 0.500 0.266 0.523"); // 64, 128 and 4 x 6 of 256
        assertEquals(whole, corners("setUv", () -> new Gui1710().at(7).drawTexturedModalRect(1, 2, 64, 128, 4, 6)));
        assertEquals(whole, corners("setUv", () -> new Gui1122().at(7).drawTexturedModalRect(1, 2, 64, 128, 4, 6)));
        assertEquals(whole, corners("setUv", () -> new Gui1122().at(7).drawTexturedModalRect(1.0F, 2.0F, 64, 128, 4, 6)));
        assertEquals(whole, corners("setUv", () -> legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiUtils.drawTexturedModalRect(1, 2, 64, 128, 4, 6, 7)));
        assertEquals(whole, corners("setUv", () -> legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiUtils.drawTexturedModalRect(1, 2, 64, 128, 4, 6, 7)));
    }

    @Test
    void aPictureOfAnotherSizeToo() {
        var part = quad(0, "0.125 0.500 0.250 0.688"); // 4, 16 and 4 x 6 of 32
        assertEquals(part, corners("setUv", () -> legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(1, 2, 4, 16, 4, 6, 32, 32)));
        assertEquals(part, corners("setUv", () -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(1, 2, 4, 16, 4, 6, 32, 32)));
        var scaled = quad(0, "0.125 0.500 0.375 1.000"); // 8 x 16 of it
        assertEquals(scaled, corners("setUv", () -> legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(1, 2, 4, 16, 8, 16, 4, 6, 32, 32)));
        assertEquals(scaled, corners("setUv", () -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawScaledCustomSizeModalRect(1, 2, 4, 16, 8, 16, 4, 6, 32, 32)));
    }

    @Test
    void aGradientHasItsTwoColours() {
        String from = "[16, 32, 48, 255]", to = "[64, 80, 96, 128]";
        var both = List.of("1 2 7 " + from, "1 8 7 " + to, "5 2 7 " + from, "5 8 7 " + to);
        assertEquals(both, corners("setColor", () -> new Gui1710().at(7).gradient()));
        assertEquals(both, corners("setColor", () -> new Gui1122().at(7).gradient()));
        assertEquals(both, corners("setColor", () -> legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiUtils.drawGradientRect(7, 1, 2, 5, 8, 0xFF102030, 0x80405060)));
    }

    @Test
    void aRectangleOf1122IsDrawnWithItsColour() {
        String colour = "[16, 32, 48, 128]";
        assertEquals(List.of("1 2 0 " + colour, "1 8 0 " + colour, "5 2 0 " + colour, "5 8 0 " + colour),
                corners("setColor", () -> legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.drawRect(1, 2, 5, 8, 0x80102030)));
    }
}
