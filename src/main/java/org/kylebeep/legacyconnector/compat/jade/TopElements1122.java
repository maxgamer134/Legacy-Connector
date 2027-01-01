package org.kylebeep.legacyconnector.compat.jade;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import legacyconnector.v1_12_2.net.minecraft.client.gui.Gui;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import org.joml.Quaternionf;
import org.kylebeep.legacyconnector.compat.top.TopBridge1122;
import org.kylebeep.legacyconnector.compat.top.TopLayout1122;
import org.kylebeep.legacyconnector.compat.top.TopNode;
import org.kylebeep.legacyconnector.compat.top.TopText1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/** The One Probe's box as pieces of Jade's tooltip: each part in the size, the colours and the place it had there. */
final class TopElements1122 {
    private TopElements1122() {}

    /** The piece for a part of the box; null when nothing can be made of it. */
    static IElement of(TopNode node, HolderLookup.Provider registries) {
        if (node instanceof TopNode.Layout l) return new Box(l, registries);
        if (node instanceof TopNode.Text t) return text(TopText1122.component(t.text(), TopElements1122::translate));
        if (node instanceof TopNode.Item i) return new Stack(ItemStack.parse(registries, i.stack()).orElse(ItemStack.EMPTY), i);
        if (node instanceof TopNode.ItemLabel i) {
            ItemStack stack = ItemStack.parse(registries, i.stack()).orElse(ItemStack.EMPTY);
            return stack.isEmpty() ? null : text(stack.getHoverName());
        }
        if (node instanceof TopNode.Progress p) return new Bar(p);
        if (node instanceof TopNode.Entity e) return new Portrait(e);
        if (node instanceof TopNode.Icon i) return new LegacyElement1122(() -> new Dimension(i.width(), i.height()), () -> draw(i));
        if (node instanceof TopNode.Custom c) {
            var own = TopBridge1122.restore(c);
            return own == null ? null : new LegacyElement1122(() -> new Dimension(own.getWidth(), own.getHeight()), () -> own.render(0, 0));
        }
        return null;
    }

    private static IElement text(Component text) {
        return IElementHelper.get().text(text);
    }

    /** What a part that is only text says, in the player's language; null for any other part. */
    static String words(TopNode node, HolderLookup.Provider registries) {
        if (node instanceof TopNode.Text t) return TopText1122.component(t.text(), TopElements1122::translate).getString();
        if (node instanceof TopNode.ItemLabel i) return ItemStack.parse(registries, i.stack()).map(stack -> stack.getHoverName().getString()).orElse(null);
        return null;
    }

    private static String translate(String key) {
        return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key);
    }

    private static void draw(TopNode.Icon i) {
        var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        if (i.u() == -1) {
            var sprite = mc.getTextureMapBlocks().getAtlasSprite(i.icon());
            if (sprite == null) return;
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            new Gui().drawTexturedModalRect(0, 0, sprite, i.w(), i.h());
        } else {
            mc.getTextureManager().bindTexture(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(i.icon()));
            Gui.drawModalRectWithCustomSizedTexture(0, 0, i.u(), i.v(), i.w(), i.h(), i.textureWidth(), i.textureHeight());
        }
    }

    /** The text on a bar: what stands before it, the current value in the bar's number format and what stands after it. */
    static String barText(TopNode.Progress p) {
        NumberFormat[] formats = NumberFormat.values();
        NumberFormat format = p.format() >= 0 && p.format() < formats.length ? formats[p.format()] : NumberFormat.FULL;
        return p.prefix() + ElementProgress.format(p.current(), format, p.suffix());
    }

    /** A row or a column. */
    private static final class Box extends Element {
        private final List<IElement> parts = new ArrayList<>();
        private final TopLayout1122.Placed placed;
        private final Integer border;

        Box(TopNode.Layout layout, HolderLookup.Provider registries) {
            for (TopNode child : layout.children()) {
                IElement part = of(child, registries);
                if (part != null) parts.add(part);
            }
            border = layout.border();
            placed = TopLayout1122.place(layout.vertical(), layout.spacing(), layout.alignment(), border != null, parts.stream().map(IElement::getCachedSize).toArray(Vec2[]::new));
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(placed.width(), placed.height());
        }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
            if (border != null) {
                graphics.pose().pushPose();
                graphics.pose().translate(x, y, 0);
                graphics.renderOutline(0, 0, (int) placed.width(), (int) placed.height(), border);
                graphics.pose().popPose();
            }
            for (int i = 0; i < parts.size(); i++) {
                Vec2 at = placed.at()[i], size = parts.get(i).getCachedSize();
                parts.get(i).render(graphics, x + at.x, y + at.y, x + at.x + size.x, y + at.y + size.y);
            }
        }

        @Override
        public String getMessage() {
            return parts.stream().map(IElement::getCachedMessage).filter(Objects::nonNull).collect(Collectors.joining(" "));
        }
    }

    private static final class Stack extends Element {
        private final ItemStack stack;
        private final TopNode.Item item;

        Stack(ItemStack stack, TopNode.Item item) {
            this.stack = stack;
            this.item = item;
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(item.width(), item.height());
        }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
            if (stack.isEmpty()) return;
            var font = Minecraft.getInstance().font;
            graphics.pose().pushPose();
            graphics.pose().translate(x + (item.width() - 18) / 2, y + (item.height() - 18) / 2, 0);
            graphics.renderItem(stack, 0, 0);
            graphics.renderItemDecorations(font, stack, 0, 0, "");
            String count = TopLayout1122.count(item.count());
            if (!count.isEmpty()) {
                // the longer the number the smaller, so that it stays on the picture
                float scale = count.length() >= 4 ? 0.5F : count.length() == 3 ? 0.75F : 1.0F;
                graphics.pose().translate(17, 17, 200);
                graphics.pose().scale(scale, scale, 1);
                graphics.drawString(font, count, -font.width(count), -8, 0xFFFFFF);
            }
            graphics.pose().popPose();
        }

        @Override
        public String getMessage() {
            return stack.isEmpty() ? null : stack.getHoverName().getString();
        }
    }

    private static final class Bar extends Element {
        private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full"), HALF_HEART = ResourceLocation.withDefaultNamespace("hud/heart/half"),
                ARMOR = ResourceLocation.withDefaultNamespace("hud/armor_full"), HALF_ARMOR = ResourceLocation.withDefaultNamespace("hud/armor_half");
        private final TopNode.Progress bar;

        Bar(TopNode.Progress bar) {
            this.bar = bar;
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(TopLayout1122.barWidth(bar), bar.height());
        }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            int w = TopLayout1122.barWidth(bar), h = bar.height();
            if (bar.life()) row(graphics, w, HEART, HALF_HEART);
            else if (bar.armor()) row(graphics, w, ARMOR, HALF_ARMOR);
            else {
                if (bar.background() != -1) graphics.fill(1, 1, w - 1, h - 1, bar.background());
                graphics.renderOutline(0, 0, w, h, bar.border());
                int filled = TopLayout1122.filled(bar.current(), bar.max(), w);
                if (bar.filled() == bar.alternate()) graphics.fill(1, 1, 1 + filled, h - 1, bar.filled());
                else for (int i = 1; i <= filled; i++) graphics.fill(i, 1, i + 1, h - 1, (i & 1) == 0 ? bar.filled() : bar.alternate());
            }
            if (bar.showText()) graphics.drawString(Minecraft.getInstance().font, barText(bar), 3, 2, 0xFFFFFF);
            graphics.pose().popPose();
        }

        private void row(GuiGraphics graphics, int width, ResourceLocation whole, ResourceLocation half) {
            if (bar.current() * 4 >= width) {
                graphics.blitSprite(whole, 0, 0, 9, 9);
                graphics.drawString(Minecraft.getInstance().font, String.valueOf(bar.current() / 2), 12, 0, 0xFFFFFF);
                return;
            }
            int at = 0;
            for (int i = 0; i < bar.current() / 2; i++, at += 8) graphics.blitSprite(whole, at, 0, 9, 9);
            if (bar.current() % 2 != 0) graphics.blitSprite(half, at, 0, 9, 9);
        }

        @Override
        public String getMessage() {
            return bar.showText() ? barText(bar) : null;
        }
    }

    private static final class Portrait extends Element {
        private final TopNode.Entity shown;
        private Entity entity;

        Portrait(TopNode.Entity shown) {
            this.shown = shown;
            try {
                entity = make(shown);
            } catch (RuntimeException | LinkageError e) {
                // an entity this client can not make leaves its room empty
            }
        }

        private static Entity make(TopNode.Entity shown) {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            if (shown.player() != -1) return level.getEntity(shown.player());
            if (!shown.saved().isEmpty()) return EntityType.create(shown.saved(), level).orElse(null);
            var legacy = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.createEntityByIDFromName(shown.name(), WorldBridge1122.wrap(level));
            return legacy == null ? null : legacy.mcc$entity;
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(shown.width(), shown.height());
        }

        /** Standing at (8, 24) of its room, turned as in The One Probe, the higher the smaller. */
        @Override
        public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
            if (entity == null) return;
            float scale = shown.scale() * (shown.height() * 14.0F / 25.0F / ((entity.getBbHeight() - 1.0F) * 0.7F + 1.0F));
            var pose = graphics.pose();
            var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            graphics.flush();
            pose.pushPose();
            pose.translate(x + 8, y + 24, 50);
            pose.scale(scale, scale, -scale);
            pose.mulPose(new Quaternionf().rotateZ((float) Math.PI));
            if (entity instanceof HangingEntity) pose.translate(0, 0.5F, 0);
            Lighting.setupForEntityInInventory();
            dispatcher.setRenderShadow(false);
            try {
                RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0, 0, 0, 0, 1, pose, graphics.bufferSource(), 15728880));
                graphics.flush();
            } catch (RuntimeException | LinkageError e) {
                entity = null; // one that can not be drawn is not tried again
            } finally {
                dispatcher.setRenderShadow(true);
                pose.popPose();
                Lighting.setupFor3DItems();
            }
        }

        @Override
        public String getMessage() {
            return shown.name();
        }
    }
}
