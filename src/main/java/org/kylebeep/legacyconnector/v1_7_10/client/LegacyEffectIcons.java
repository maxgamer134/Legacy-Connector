package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;

/**
 * Status icons of mod potions. A modern effect's icon is the sprite {@code mob_effect/<name>}, which mod potions do not have
 * (the HUD and the inventory showed the missing texture). 1.7.10 drew {@code getStatusIconIndex()} as an 18x18 cell of the
 * texture bound at that moment: vanilla's inventory.png, or the mod's own sheet when the potion binds one inside that method
 * (the usual way). Cells of vanilla's sheet are drawn as the vanilla effect with that icon; a potion without an icon draws none.
 */
public final class LegacyEffectIcons {
    /** Stands for 1.7.10's inventory.png while the potion picks its icon. */
    private static final ResourceLocation VANILLA_SHEET = org.kylebeep.legacyconnector.core.client.LegacySplitSheets.LEGACY_INVENTORY;

    private LegacyEffectIcons() {}

    public static void register(RegisterClientExtensionsEvent event) {
        var effects = PotionBridge.legacyEffects();
        if (effects.isEmpty()) return;
        event.registerMobEffect(new IClientMobEffectExtensions() {
            @Override
            public boolean renderInventoryIcon(MobEffectInstance instance, EffectRenderingInventoryScreen<?> screen, GuiGraphics graphics, int x, int y,
                    int blitOffset) {
                // x is where the game draws its icon: 1.7.10 drew it 6 right of the row's corner and gave the potion the corner
                draw(instance, graphics, x, y + 7, 1.0F);
                renderInventoryEffect(instance, graphics, x - 6, y);
                return true; // the icon only: names and durations are drawn separately
            }

            /** Forge's shouldRenderInvText: false leaves the name and time out of the inventory's effect panel (true here = drawn, nothing more). */
            @Override
            public boolean renderInventoryText(MobEffectInstance instance, EffectRenderingInventoryScreen<?> screen, GuiGraphics graphics, int x, int y,
                    int blitOffset) {
                Potion potion = PotionBridge.legacyOf(instance.getEffect().value());
                if (potion == null) return false;
                try {
                    return !potion.shouldRenderInvText(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(instance));
                } catch (RuntimeException | LinkageError e) {
                    return false;
                }
            }

            @Override
            public boolean renderGuiIcon(MobEffectInstance instance, net.minecraft.client.gui.Gui gui, GuiGraphics graphics, int x, int y, float z,
                    float alpha) {
                draw(instance, graphics, x + 3, y + 3, alpha);
                return true;
            }
        }, effects.toArray(new MobEffect[0]));
    }

    /**
     * The list 1.7.10's InventoryEffectRenderer drew beside a mod's inventory screen, by potion id: a panel each with the icon, the name with its level (II to
     * IV) and the time left. More than five move closer together.
     */
    public static void list(int x, int y) {
        GuiGraphics graphics = RenderContext.gui();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (graphics == null || mc.player == null) return;
        record Row(MobEffectInstance modern, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {}
        var rows = mc.player.getActiveEffects().stream().map(e -> new Row(e, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(e)))
                .filter(r -> r.effect != null).sorted(java.util.Comparator.comparingInt(r -> r.effect.getPotionID())).toList();
        int step = rows.size() > 5 ? 132 / (rows.size() - 1) : 33;
        for (Row row : rows) {
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            graphics.blitSprite(ResourceLocation.withDefaultNamespace("container/inventory/effect_background_large"), x, y, 120, 32);
            Potion potion = PotionBridge.legacyOf(row.modern.getEffect().value());
            if (potion == null) graphics.blit(x + 6, y + 7, 0, 18, 18, mc.getMobEffectTextures().get(row.modern.getEffect()));
            else draw(row.modern, graphics, x + 6, y + 7, 1.0F);
            renderInventoryEffect(row.modern, graphics, x, y);
            if (potion == null || potion.shouldRenderInvText(row.effect)) {
                var name = row.modern.getEffect().value().getDisplayName().copy();
                int level = row.effect.getAmplifier();
                if (level >= 1 && level <= 3) name.append(" ").append(net.minecraft.network.chat.Component.translatable("enchantment.level." + (level + 1)));
                graphics.drawString(mc.font, name, x + 28, y + 6, 0xFFFFFF);
                graphics.drawString(mc.font, Potion.getDurationString(row.effect), x + 28, y + 16, 0x7F7F7F);
            }
            y += step;
        }
    }

    /** Forge 1.7.10's InventoryEffectRenderer called the potion's {@code renderInventoryEffect} for each row, at the row's corner (mods draw their icon there). */
    private static void renderInventoryEffect(MobEffectInstance instance, GuiGraphics graphics, int x, int y) {
        Potion potion = PotionBridge.legacyOf(instance.getEffect().value());
        if (potion == null || !OWN_ROW.get(potion.getClass())) return;
        ResourceLocation previous = RenderContext.texture();
        RenderContext.beginGui(graphics);
        try {
            potion.renderInventoryEffect(x, y, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(instance),
                    legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            // the row keeps the icon drawn above
        } finally {
            RenderContext.end();
            if (previous != null) RenderContext.bindTexture(previous);
        }
    }

    /** Whether the potion's class draws something of its own in the inventory. */
    private static final ClassValue<Boolean> OWN_ROW = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != Potion.class; k = k.getSuperclass()) {
                try {
                    k.getDeclaredMethod("renderInventoryEffect", int.class, int.class, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.class,
                            legacyconnector.v1_7_10.net.minecraft.client.Minecraft.class);
                    return true;
                } catch (NoSuchMethodException ignored) {
                    // keep looking up
                } catch (LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    private static void draw(MobEffectInstance instance, GuiGraphics graphics, int x, int y, float alpha) {
        Potion potion = PotionBridge.legacyOf(instance.getEffect().value());
        if (potion == null) return;
        ResourceLocation previous = RenderContext.texture();
        try {
            if (!potion.hasStatusIcon()) return;
            RenderContext.bindTexture(VANILLA_SHEET);
            int index = potion.getStatusIconIndex();
            ResourceLocation sheet = RenderContext.texture();
            graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
            try {
                if (sheet == null || sheet.equals(VANILLA_SHEET)) {
                    var vanilla = PotionBridge.vanillaWithIcon(index);
                    if (vanilla != null) graphics.blit(x, y, 0, 18, 18, Minecraft.getInstance().getMobEffectTextures().get(vanilla));
                } else {
                    graphics.blit(sheet, x, y, index % 8 * 18, 198 + index / 8 * 18, 18, 18, 256, 256);
                }
            } finally {
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        } catch (RuntimeException | LinkageError e) {
            // no icon rather than a broken HUD
        } finally {
            if (previous != null) RenderContext.bindTexture(previous);
        }
    }
}
