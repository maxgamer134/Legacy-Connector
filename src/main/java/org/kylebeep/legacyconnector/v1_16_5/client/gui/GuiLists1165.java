package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;

/**
 * 1.16 list, widget and recipe book calls whose 1.21.1 counterparts take other arguments (rows in {@code forward/1.16.5/mc-calls.tsv} and
 * {@code mc-bridges.tsv}).
 */
public final class GuiLists1165 {
    private GuiLists1165() {}

    /**
     * 1.16's {@code new OptionsRowList(minecraft, width, height, top, bottom, itemHeight)}: 1.21.1's {@code OptionsList} takes its size from an options
     * screen's header and footer layout, and places its rows by that screen's width. A screen of that kind stands in for the mod's screen, sized as the
     * mod asked: the list spans {@code top} to {@code bottom} of a {@code width} by {@code height} screen. Rows are 25 high, as 1.16's options rows were.
     */
    public static OptionsList newOptionsList(Minecraft minecraft, int width, int height, int top, int bottom, int itemHeight) {
        OptionsList list = new OptionsList(minecraft, width, new ListFrame(minecraft.screen, minecraft.options, width, height, top, bottom));
        return org.kylebeep.legacyconnector.v1_19_2.migrate.OptionsLists1192.look(list, width, height);
    }

    /** The options screen an {@link OptionsList} is laid out by: only its size and layout are read. */
    private static final class ListFrame extends OptionsSubScreen {
        ListFrame(Screen last, Options options, int width, int height, int top, int bottom) {
            super(last, options, Component.empty());
            this.width = width;
            this.height = height;
            layout.setHeaderHeight(top);
            layout.setFooterHeight(Math.max(0, height - bottom));
        }

        @Override
        protected void addOptions() {}
    }

    /** 1.16's {@code recipeBook.initVisuals(widthTooNarrow)}: 1.21.1 reads the narrow flag the book was initialised with. */
    public static void initVisuals(RecipeBookComponent book, boolean widthTooNarrow) {
        book.initVisuals();
    }

    /** 1.16's {@code recipeBook.removed()}: it only turned key repeat off again, which 1.21.1 no longer toggles. */
    public static void removed(RecipeBookComponent book) {}

    /**
     * 1.16's {@code list.renderList(pose, x, y, mouseX, mouseY, partialTick)} on a list class that does not declare it: a mod's {@code render} drawing the
     * inherited rows, or its override's {@code super.renderList(...)}. Both mean Minecraft's rows, which 1.21.1 draws in {@code renderListItems} (x and y
     * are not needed: the rows place themselves). The call is made as a super call from the topmost mod class, not virtually: a mod override of
     * {@code renderList} is reached from 1.21.1 through its bridge {@code renderListItems}, which would run the override (and its super call) again.
     */
    public static void renderList(AbstractSelectionList<?> list, com.mojang.blaze3d.vertex.PoseStack pose, int x, int y, int mouseX, int mouseY,
            float partialTick) {
        renderRows(list, org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.graphics(pose), mouseX, mouseY, partialTick);
    }

    /** Minecraft's rows of {@code list} (see {@link #renderList}). */
    static void renderRows(AbstractSelectionList<?> list, net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        java.lang.invoke.MethodHandle rows = MINECRAFT_ROWS.get(list.getClass());
        if (rows == null) {
            ((org.kylebeep.legacyconnector.mixin.SelectionListRenderAccess) list).legacyconnector$renderListItems(graphics, mouseX, mouseY, partialTick);
            return;
        }
        try {
            rows.invoke(list, graphics, mouseX, mouseY, partialTick);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** Per list class: Minecraft's {@code renderListItems} as a super call of its topmost non-Minecraft class (unbound), or null for a Minecraft class. */
    private static final ClassValue<java.lang.invoke.MethodHandle> MINECRAFT_ROWS = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            Class<?> top = type;
            while (top.getSuperclass() != null && !top.getSuperclass().getName().startsWith("net.minecraft.")) top = top.getSuperclass();
            if (top.getName().startsWith("net.minecraft.") || top.getSuperclass() == null) return null;
            try {
                GuiLists1165.class.getModule().addReads(top.getModule());
                java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.privateLookupIn(top, java.lang.invoke.MethodHandles.lookup());
                java.lang.invoke.MethodType t = java.lang.invoke.MethodType.methodType(void.class, net.minecraft.client.gui.GuiGraphicsExtractor.class, int.class, int.class,
                        float.class);
                return lookup.findSpecial(top.getSuperclass(), "renderListItems", t, top)
                        .asType(java.lang.invoke.MethodType.methodType(void.class, Object.class, net.minecraft.client.gui.GuiGraphicsExtractor.class, int.class, int.class,
                                float.class));
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    };

    /**
     * 1.16's {@code OptionsSubScreen.tooltipAt(list, mouseX, mouseY)}: the tooltip of the option widget under the mouse (a {@code TooltipAccessor}:
     * an option button or slider, or a mod's widget with its own 1.16 {@code getTooltip()}), which the screen then draws itself; null without one.
     */
    public static java.util.List<net.minecraft.util.FormattedCharSequence> tooltipAt(OptionsList list, int mouseX, int mouseY) {
        return list.getMouseOver(mouseX, mouseY).flatMap(GuiLists1165::tooltip).orElse(null);
    }

    /**
     * 1.16's {@code TooltipAccessor.getTooltip()} (an {@code Optional} of lines) on {@code widget}: 1.21.1's {@code AbstractWidget.getTooltip()} has the
     * name, so the layer's option button and slider answer it as {@code legacyTooltip()}, and calls of it are made here. A mod class that declares the
     * 1.16 method itself (an override, or its own {@code TooltipAccessor}) is asked that; anything else has none.
     */
    @SuppressWarnings("unchecked")
    public static java.util.Optional<java.util.List<net.minecraft.util.FormattedCharSequence>> tooltip(Object widget) {
        if (widget == null) return java.util.Optional.empty();
        java.lang.invoke.MethodHandle own = LEGACY_TOOLTIP.get(widget.getClass());
        if (own != null) {
            try {
                Object answer = own.invoke(widget);
                return answer == null ? java.util.Optional.empty() : (java.util.Optional<java.util.List<net.minecraft.util.FormattedCharSequence>>) answer;
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        if (widget instanceof SliderButton1165 s) return s.legacyTooltip();
        if (widget instanceof OptionButton1165 b) return b.legacyTooltip();
        return java.util.Optional.empty();
    }

    /** Per class: a mod's own 1.16 {@code getTooltip()} returning {@code Optional} (unbound, receiver Object), or null. */
    private static final ClassValue<java.lang.invoke.MethodHandle> LEGACY_TOOLTIP = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("net.minecraft.") && !c.getName().startsWith("java."); c = c.getSuperclass()) {
                if (c == SliderButton1165.class || c == OptionButton1165.class) break;
                try {
                    java.lang.reflect.Method m = c.getDeclaredMethod("getTooltip");
                    if (m.getReturnType() != java.util.Optional.class) continue;
                    GuiLists1165.class.getModule().addReads(c.getModule());
                    return java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup()).unreflect(m)
                            .asType(java.lang.invoke.MethodType.methodType(Object.class, Object.class));
                } catch (NoSuchMethodException e) {
                    // look further up
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /**
     * 1.16's {@code OptionsRowList.Row.big(options, guiWidth, option)}: a row holding the option's widget, 310 wide and centred on a {@code guiWidth}
     * wide screen, as 1.16 built it.
     */
    public static OptionsList.Entry bigRow(Options options, int guiWidth, org.kylebeep.legacyconnector.v1_16_5.client.Option1165 option) {
        return OptionsList.Entry.big(java.util.List.of(option.createButton(options, guiWidth / 2 - 155, 0, 310)), Minecraft.getInstance().screen);
    }

    /**
     * 1.16's {@code widget.renderBg(pose, minecraft, mouseX, mouseY)} on a widget class that does not declare it: the empty hook of 1.16's
     * {@code AbstractWidget} (1.21.1 has none), so nothing to draw.
     */
    public static void renderBg(net.minecraft.client.gui.components.AbstractWidget widget, com.mojang.blaze3d.vertex.PoseStack pose, Minecraft minecraft,
            int mouseX, int mouseY) {}

    /**
     * Where 1.16's widgets called {@code renderBg(pose, minecraft, mouseX, mouseY)} (after the background, before the label; the render mixins of
     * buttons, sliders and checkboxes): a legacy class's override of it. Its {@code PoseStack} is {@code graphics}'s, so the mod's drawing lands there.
     */
    public static void widgetBackground(net.minecraft.client.gui.components.AbstractWidget widget, net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX,
            int mouseY) {
        if (RENDER_BG.get(widget.getClass()) == null) return;
        callRenderBg(widget, org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(graphics), Minecraft.getInstance(), mouseX, mouseY);
    }

    /** {@code widget}'s legacy {@code renderBg} override, if its class has one. */
    static void callRenderBg(net.minecraft.client.gui.components.AbstractWidget widget, com.mojang.blaze3d.vertex.PoseStack pose, Minecraft minecraft,
            int mouseX, int mouseY) {
        java.lang.invoke.MethodHandle hook = RENDER_BG.get(widget.getClass());
        if (hook == null) return;
        try {
            hook.invoke(widget, pose, minecraft, mouseX, mouseY);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** Per widget class: the nearest {@code renderBg(PoseStack, Minecraft, int, int)} a non-Minecraft class declares (unbound, receiver Object), or null. */
    private static final ClassValue<java.lang.invoke.MethodHandle> RENDER_BG = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("net.minecraft.") && !c.getName().startsWith("java."); c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = c.getDeclaredMethod("renderBg", com.mojang.blaze3d.vertex.PoseStack.class, Minecraft.class, int.class, int.class);
                    if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) return null;
                    GuiLists1165.class.getModule().addReads(c.getModule());
                    return java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup()).unreflect(m)
                            .asType(java.lang.invoke.MethodType.methodType(void.class, Object.class, com.mojang.blaze3d.vertex.PoseStack.class, Minecraft.class,
                                    int.class, int.class));
                } catch (NoSuchMethodException e) {
                    // look further up
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /** The {@code x} 1.16 handed a list's {@code renderList}: the left edge of its rows. */
    public static int rowLeft(Object list) {
        return ((AbstractSelectionList<?>) list).getRowLeft();
    }

    /** The {@code y} 1.16 handed a list's {@code renderList}: the list's top, 4 pixels in, scrolled. */
    public static int listTop(Object list) {
        AbstractSelectionList<?> l = (AbstractSelectionList<?>) list;
        return l.getY() + 4 - (int) l.getScrollAmount();
    }

    /** The same call in 1.15, which drew without a matrix stack: in the frame's own drawing. */
    public static void renderList(AbstractSelectionList<?> list, int x, int y, int mouseX, int mouseY, float partialTick) {
        renderRows(list, org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152.graphics(), mouseX, mouseY, partialTick);
    }
}
