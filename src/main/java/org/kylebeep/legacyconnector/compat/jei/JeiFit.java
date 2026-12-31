package org.kylebeep.legacyconnector.compat.jei;

import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import org.kylebeep.legacyconnector.compat.nei.PageFit;
import org.kylebeep.legacyconnector.util.Declared;

/** {@link PageFit} in JEI, which draws the slots itself: each gets a renderer of the smaller size. */
final class JeiFit {
    /** What JEI leaves free inside its window beside the head, and around a recipe. */
    private static final int EDGES = 8, BORDER = 8;
    private static Method area;
    private static Field head;
    private static boolean unknown;

    private JeiFit() {}

    /** How a page of this size is shown in JEI's recipe window as it is now. */
    static PageFit of(IJeiRuntime runtime, int width, int height) {
        if (runtime == null || PageFit.isWhole() || !RenderSystem.isOnRenderThread()) return PageFit.FULL;
        return PageFit.in(width, height, 0, room(runtime.getRecipesGui()));
    }

    /** The height JEI has for one recipe, 0 when it does not say (its API has no question for it). */
    private static int room(Object gui) {
        if (unknown) return 0;
        try {
            if (area == null) {
                Field h = gui.getClass().getDeclaredField("headerHeight");
                h.setAccessible(true);
                head = h;
                area = Declared.publicMethod(gui.getClass(), "getArea");
            }
            Object rect = area.invoke(gui);
            int height = (int) Declared.publicMethod(rect.getClass(), "getHeight").invoke(rect);
            return height <= 0 ? 0 : Math.max(1, height - head.getInt(gui) - EDGES - BORDER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            unknown = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI").warn("JEI's recipe window has no known size, tall recipe pages may leave it: {}", e.toString());
            return 0;
        }
    }

    static int x(PageFit fit, int x) {
        return (int) Math.floor(fit.outX(x));
    }

    static int y(PageFit fit, int y) {
        return (int) Math.floor(fit.outY(y));
    }

    /** {@code inner} for a slot at ({@code x}, {@code y}) of the page. A slot stands on a whole pixel, its place in the smaller page may be between two. */
    static <T> IIngredientRenderer<T> of(IIngredientRenderer<T> inner, PageFit fit, int x, int y) {
        return fit.full() ? inner : new Renderer<>(inner, fit, fit.outX(x) - x(fit, x), fit.outY(y) - y(fit, y));
    }

    private record Renderer<T>(IIngredientRenderer<T> inner, PageFit fit, float dx, float dy) implements IIngredientRenderer<T> {
        @Override
        public void render(GuiGraphics graphics, T shown) {
            graphics.pose().pushPose();
            graphics.pose().translate(dx, dy, 0);
            graphics.pose().scale(fit.scale(), fit.scale(), 1);
            try {
                inner.render(graphics, shown);
            } finally {
                graphics.pose().popPose();
            }
        }

        @Override
        @SuppressWarnings({"deprecation", "removal"})
        public List<Component> getTooltip(T shown, TooltipFlag flag) {
            return inner.getTooltip(shown, flag);
        }

        @Override
        public void getTooltip(mezz.jei.api.gui.builder.ITooltipBuilder tooltip, T shown, TooltipFlag flag) {
            inner.getTooltip(tooltip, shown, flag);
        }

        @Override
        public Font getFontRenderer(Minecraft minecraft, T shown) {
            return inner.getFontRenderer(minecraft, shown);
        }

        @Override
        public int getWidth() {
            return fit.size(inner.getWidth());
        }

        @Override
        public int getHeight() {
            return fit.size(inner.getHeight());
        }
    }

    /** What is drawn over or under a slot. */
    static IDrawable of(IDrawable inner, PageFit fit) {
        if (fit.full()) return inner;
        return new IDrawable() {
            @Override
            public int getWidth() {
                return fit.size(inner.getWidth());
            }

            @Override
            public int getHeight() {
                return fit.size(inner.getHeight());
            }

            @Override
            public void draw(GuiGraphics graphics, int x, int y) {
                graphics.pose().pushPose();
                graphics.pose().translate(x, y, 0);
                graphics.pose().scale(fit.scale(), fit.scale(), 1);
                try {
                    inner.draw(graphics, 0, 0);
                } finally {
                    graphics.pose().popPose();
                }
            }
        };
    }
}
