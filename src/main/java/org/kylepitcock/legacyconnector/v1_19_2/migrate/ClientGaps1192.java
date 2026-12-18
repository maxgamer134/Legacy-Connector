package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.kylepitcock.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.ConnectionCompat;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.Round7ClientCompat;

/**
 * Client API of Minecraft/Forge 1.19.2 that the ATM 8 survey found unlinked after forward stage C ({@code forward/1.19.2}, sections
 * "ATM8 client gaps"): projection sorting, atlas lookups, model and widget constructors, creative tab index, tooltips, focus of plain
 * event listeners, the default drawing of a bare {@code AbstractWidget}, item decorators, commands and connecting.
 */
public final class ClientGaps1192 {
    private ClientGaps1192() {}

    // ------------------------------------------------------------------ rendering

    /** {@code new SheetedDecalTextureGenerator(consumer, pose, normal)}: 1.20 added the texture scale; 1.19.2 drew the decal at scale 1. */
    public static SheetedDecalTextureGenerator sheetedDecal(VertexConsumer delegate, Matrix4f pose, Matrix3f normal) {
        return Round7ClientCompat.newSheetedDecal(delegate, pose, normal, 1.0F);
    }

    /** {@code =args} token of {@code new ItemRenderer(textures, models, colors, bewlr)}: 1.20.2 put the game first. */
    public static Minecraft minecraft(TextureManager ignored) {
        return Minecraft.getInstance();
    }

    /** {@code sprite.mainImage} (1.19.3 moved the mip levels to the sprite's contents). */
    public static com.mojang.blaze3d.platform.NativeImage[] mainImage(TextureAtlasSprite sprite) {
        return sprite.contents().byMipLevel;
    }

    private static volatile Field atlasField;

    /** {@code bakery.getAtlasSet()}: the atlases are the model manager's since 1.19.3. */
    public static AtlasSet getAtlasSet(ModelBakery ignored) {
        ModelManager manager = Minecraft.getInstance().getModelManager();
        try {
            Field f = atlasField;
            if (f == null) {
                for (Field c : ModelManager.class.getDeclaredFields()) {
                    if (c.getType() == AtlasSet.class) {
                        c.setAccessible(true);
                        atlasField = f = c;
                        break;
                    }
                }
            }
            return f == null ? null : (AtlasSet) f.get(manager);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code atlasSet.getSprite(material)}: the sprite of the material's atlas (what 1.19.2's set looked up; {@code Material.sprite()} does the same). */
    public static TextureAtlasSprite getSprite(AtlasSet ignored, Material material) {
        return material.sprite();
    }

    // ------------------------------------------------------------------ models

    /**
     * {@code =args} token of {@code new BlockModel(..., boolean ambientOcclusion, ...)}: 1.19.2's flag was true unless the json said false, and a true
     * flag asked the parent; 1.21.1 keeps null for "ask the parent (else true)".
     */
    public static Boolean ambientOcclusion(boolean flag) {
        return flag ? null : Boolean.FALSE;
    }

    /** {@code model.hasAmbientOcclusion} read as 1.19.2's field: true unless the model itself said false. */
    public static boolean hasAmbientOcclusionField(BlockModel model) {
        Boolean b = model.hasAmbientOcclusion;
        return b == null || b;
    }

    /**
     * {@code =args} token of {@code super(bakery, model, ...)} in a 1.19.2 {@code ItemOverrides} subclass: the baker of the bake in progress, else one over
     * the bakery the mod passed (a model built in a baking event handler), else {@link #SPRITES_ONLY}: 1.21.1's constructor always reads the baker's
     * sprite getter, also with no overrides (null failed the first client resource reload, ATM8 client run 21).
     */
    public static ModelBaker baker(ModelBakery bakery) {
        try {
            return Bakery1192.baker(bakery);
        } catch (IllegalStateException e) {
            return SPRITES_ONLY;
        }
    }

    // --- ATM8 client gaps
    /** A baker with nothing to bake: sprites from the stitched atlases; no models (an override asked of it bakes to none). */
    static final ModelBaker SPRITES_ONLY = (ModelBaker) java.lang.reflect.Proxy.newProxyInstance(ModelBaker.class.getClassLoader(),
            new Class<?>[] {ModelBaker.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getModelTextureGetter" -> (java.util.function.Function<net.minecraft.client.resources.model.Material,
                        net.minecraft.client.renderer.texture.TextureAtlasSprite>) net.minecraft.client.resources.model.Material::sprite;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "ModelBaker(sprites only)";
                default -> null;
            });
    // --- END ATM8 client gaps

    // ------------------------------------------------------------------ screens and widgets

    private static volatile Field selectedTabField;

    /** {@code CreativeModeInventoryScreen.getSelectedTab()}: the index of the 1.19.2 tab that is (or took over) the selected 1.21.1 tab, else -1. */
    public static int getSelectedTab(CreativeModeInventoryScreen screen) {
        CreativeModeTab selected;
        try {
            Field f = selectedTabField;
            if (f == null) {
                f = CreativeModeInventoryScreen.class.getDeclaredField("selectedTab");
                f.setAccessible(true);
                selectedTabField = f;
            }
            selected = (CreativeModeTab) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
        if (selected == null) return -1;
        var key = BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(selected).orElse(null);
        for (LegacyCreativeModeTab1192 tab : LegacyCreativeModeTab1192.TABS) {
            if (tab == null) continue;
            if (tab.modern == selected || key != null && key.equals(tab.modernKey())) return tab.getId();
        }
        return -1;
    }

    private static final Map<Object, Boolean> FOCUSED = new MapMaker().weakKeys().makeMap();

    /** {@code GuiEventListener.isFocused()} of a 1.19.2 class that implements the interface itself (1.19.4 made it abstract). */
    public static boolean isFocused(Object self) {
        return Boolean.TRUE.equals(FOCUSED.get(self));
    }

    /** {@code GuiEventListener.setFocused(boolean)} of such a class: remembered for {@link #isFocused}. */
    public static void setFocused(Object self, boolean focused) {
        if (focused) FOCUSED.put(self, Boolean.TRUE);
        else FOCUSED.remove(self);
    }

    private static final WidgetSprites BUTTON = new WidgetSprites(ResourceLocation.withDefaultNamespace("widget/button"),
            ResourceLocation.withDefaultNamespace("widget/button_disabled"), ResourceLocation.withDefaultNamespace("widget/button_highlighted"));

    private static final ClassValue<Method> RENDER_BG = new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> type) {
            return find(type, "renderBg", PoseStack.class, Minecraft.class, int.class, int.class);
        }
    };

    private static final ClassValue<Method> RENDER_BUTTON = new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> type) {
            return find(type, "renderButton", PoseStack.class, int.class, int.class, float.class);
        }
    };

    private static final ClassValue<Method> Y_IMAGE = new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> type) {
            return find(type, "getYImage", boolean.class);
        }
    };

    /** A method a mod class (below AbstractWidget) declares, made accessible; null if none does or it cannot be opened. */
    private static Method find(Class<?> type, String name, Class<?>... params) {
        for (Class<?> c = type; c != null && c != AbstractWidget.class && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("net.minecraft.")) break;
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                // next class up
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static volatile Field alphaField;

    private static float alpha(AbstractWidget w) {
        try {
            Field f = alphaField;
            if (f == null) {
                f = AbstractWidget.class.getDeclaredField("alpha");
                f.setAccessible(true);
                alphaField = f;
            }
            return f.getFloat(w);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1.0F;
        }
    }

    /**
     * {@code renderWidget} of a 1.19.2 class that extends {@code AbstractWidget} directly and draws with neither {@code render} nor {@code renderButton}:
     * 1.19.2's {@code AbstractWidget.renderButton} drew the button background (state from the class's {@code getYImage}), then its {@code renderBg},
     * then the centered message. The 1.19.2 widgets texture is the 1.21.1 button sprites.
     */
    public static void renderWidget(Object self, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!(self instanceof AbstractWidget w)) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack ps = Gui1192.pose(graphics);
        // a mod superclass's own drawing (its render/renderButton, bridged when that class is translated) wins over the default
        Method own = RENDER_BUTTON.get(w.getClass());
        if (own != null) {
            try {
                own.invoke(w, ps, mouseX, mouseY, partialTick);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e.getCause() != null ? e.getCause() : e);
            }
            return;
        }
        float alpha = alpha(w);
        int yImage = !w.active ? 0 : w.isHoveredOrFocused() ? 2 : 1;
        Method yi = Y_IMAGE.get(w.getClass());
        if (yi != null) {
            try {
                yImage = (int) yi.invoke(w, w.isHoveredOrFocused());
            } catch (ReflectiveOperationException | RuntimeException e) {
                // keep the default state
            }
        }
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        graphics.blitSprite(BUTTON.get(yImage != 0, yImage == 2), w.getX(), w.getY(), w.getWidth(), w.getHeight());
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        Method bg = RENDER_BG.get(w.getClass());
        if (bg != null) {
            try {
                bg.invoke(w, ps, mc, mouseX, mouseY);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e.getCause() != null ? e.getCause() : e);
            }
        }
        int color = w.active ? 0xFFFFFF : 0xA0A0A0;
        graphics.drawCenteredString(mc.font, w.getMessage(), w.getX() + w.getWidth() / 2, w.getY() + (w.getHeight() - 8) / 2,
                color | Mth.ceil(alpha * 255.0F) << 24);
    }

    /**
     * {@code IItemDecorator.render(graphics, font, stack, x, y)} of a Forge 43 decorator, whose {@code render(font, stack, x, y, blitOffset)} drew through
     * the render system's model-view matrix: the graphics' pose (the container offset 1.21.1 keeps there) is applied to it around the call.
     */
    public static boolean decorate(Object self, GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        if (!(self instanceof LegacyItemDecorator1192 d)) return false;
        Gui1192.pose(graphics);
        var mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            mv.mul(graphics.pose().last().pose());
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            return d.render(font, stack, x, y, 200.0F);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    // ------------------------------------------------------------------ commands and connecting

    /** {@code player.commandSigned(command, preview)}: a command the client sends itself (signed by the 1.21.1 connection as needed). */
    public static void commandSigned(LocalPlayer player, String command, net.minecraft.network.chat.Component preview) {
        player.connection.sendCommand(command);
    }

    /** {@code player.commandUnsigned(command)}: sent if it needs no signature; whether it was. */
    public static boolean commandUnsigned(LocalPlayer player, String command) {
        return player.connection.sendUnsignedCommand(command);
    }

    /** {@code ConnectScreen.startConnecting(parent, mc, address, data)} (1.20 added the quick play flag). */
    public static void startConnecting(Screen parent, Minecraft mc, ServerAddress address, ServerData data) {
        ConnectionCompat.startConnecting(parent, mc, address, data, false);
    }

    // --- ATM8 client gaps: drawInBatch with the see-through and the bidirectional flag (1.18.2's helper; the other old shapes are Calls1182 rows)
    public static int drawInBatch(net.minecraft.client.gui.Font font, String text, float x, float y, int color, boolean shadow, org.joml.Matrix4f matrix, net.minecraft.client.renderer.MultiBufferSource buffers,
            boolean seeThrough, int background, int light, boolean bidi) {
        return org.kylepitcock.legacyconnector.v1_18_2.migrate.Calls1182.drawInBatch(font, text, x, y, color, shadow, matrix, buffers, seeThrough, background, light, bidi);
    }

    // --- END ATM8 client gaps
}
