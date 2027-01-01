package org.kylebeep.legacyconnector.v1_19_2.migrate;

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
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ConnectionCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round7ClientCompat;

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
        return LegacyAtlasSprite1192.mainImage(sprite);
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

    /** {@code atlasSet.getSprite(material)}: the sprite of the material's atlas (what 1.19.2's set looked up; {@code Material.sprite()} does the same), the bake's own while models bake. */
    public static TextureAtlasSprite getSprite(AtlasSet ignored, Material material) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.sprite(material);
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

    /** {@code model.hasAmbientOcclusion = value} of 1.16-1.19.2 (a mod setting its own model's flag, the field made writable by its access transformer). */
    public static void setHasAmbientOcclusionField(BlockModel model, boolean value) {
        ((org.kylebeep.legacyconnector.mixin.BlockModelAmbientOcclusionAccess) model).legacyconnector$setHasAmbientOcclusion(value);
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
        LegacyCreativeModeTab1192 tab = Tabs1192.legacyOf(selected);
        return tab == null ? -1 : tab.getId();
    }

    private static final Map<String, Method> TAB_METHODS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A method of the creative screen that takes a tab; private or protected there as in 1.19.2 (a mixin's shadow, an accessor). */
    static Method tabMethod(String name, Class<?>... params) {
        return TAB_METHODS.computeIfAbsent(name, n -> {
            try {
                Method m = CreativeModeInventoryScreen.class.getDeclaredMethod(n, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static Object callTab(Method m, CreativeModeInventoryScreen screen, Object... args) {
        try {
            return m.invoke(screen, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code CreativeModeInventoryScreen.selectTab(tab)} with a 1.19.2 tab. */
    public static void selectTab(CreativeModeInventoryScreen screen, LegacyCreativeModeTab1192 tab) {
        CreativeModeTab modern = Tabs1192.modernOf(tab);
        if (modern != null) callTab(tabMethod("selectTab", CreativeModeTab.class), screen, modern);
    }

    /** {@code checkTabClicked(tab, x, y)} with a 1.19.2 tab. */
    public static boolean checkTabClicked(CreativeModeInventoryScreen screen, LegacyCreativeModeTab1192 tab, double x, double y) {
        CreativeModeTab modern = Tabs1192.modernOf(tab);
        return modern != null && (Boolean) callTab(tabMethod("checkTabClicked", CreativeModeTab.class, double.class, double.class), screen, modern, x, y);
    }

    /** {@code checkTabHovering(pose, tab, x, y)} with a 1.19.2 tab. */
    public static boolean checkTabHovering(CreativeModeInventoryScreen screen, PoseStack pose, LegacyCreativeModeTab1192 tab, int x, int y) {
        CreativeModeTab modern = Tabs1192.modernOf(tab);
        return modern != null && (Boolean) callTab(tabMethod("checkTabHovering", GuiGraphics.class, CreativeModeTab.class, int.class, int.class),
                screen, Gui1192.graphics(pose), modern, x, y);
    }

    /**
     * What a hook of {@code renderTabButton} is given for today's tab. In 1.19.2 {@code renderBg} bound the tabs image right before each call, and a hook
     * that draws the button itself ({@code blit(pose, x, y, u, v, 28, 32)}) draws from it; today every draw names its own sprite and nothing is bound.
     */
    public static LegacyCreativeModeTab1192 tabToDraw(CreativeModeTab modern) {
        LegacyCreativeModeTab1192 tab = Tabs1192.legacyOf(modern);
        if (tab != null) com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, tab.getTabsImage());
        return tab;
    }

    /** {@code renderTabButton(pose, tab)} with a 1.19.2 tab. */
    public static void renderTabButton(CreativeModeInventoryScreen screen, PoseStack pose, LegacyCreativeModeTab1192 tab) {
        CreativeModeTab modern = Tabs1192.modernOf(tab);
        if (modern != null) callTab(tabMethod("renderTabButton", GuiGraphics.class, CreativeModeTab.class), screen, Gui1192.graphics(pose), modern);
    }

    /** {@code CreativeModeInventoryScreen.selectedTab} (a static int index in 1.19.2): the same answer as {@link #getSelectedTab}. */
    public static int selectedTabIndex() {
        return getSelectedTab(null);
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

    /**
     * 1.19.2's virtual {@code widget.renderBg(pose, minecraft, mouseX, mouseY)} on a widget class that does not declare it: the receiver's own
     * override (a subclass of the calling class), else the empty hook of 1.19.2's {@code AbstractWidget}.
     */
    public static void renderBg(AbstractWidget widget, PoseStack pose, Minecraft minecraft, int mouseX, int mouseY) {
        Method bg = RENDER_BG.get(widget.getClass());
        if (bg == null) return;
        try {
            bg.invoke(widget, pose, minecraft, mouseX, mouseY);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof RuntimeException r) throw r;
            if (c instanceof Error err) throw err;
            throw new RuntimeException(c);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private static volatile Field realmsServerList;

    /**
     * 1.19.2's field {@code RealmsMainScreen.realmsServers} (read through access transformers, e.g. for the name of the realm being joined): the servers
     * of the screen's server list, which holds them in 1.21.1; empty when the list cannot be read.
     */
    public static java.util.List<com.mojang.realmsclient.dto.RealmsServer> realmsServers(com.mojang.realmsclient.RealmsMainScreen screen) {
        try {
            Field f = realmsServerList;
            if (f == null) {
                for (Field c : com.mojang.realmsclient.RealmsMainScreen.class.getDeclaredFields()) {
                    if (c.getType() == com.mojang.realmsclient.gui.RealmsServerList.class) {
                        c.setAccessible(true);
                        realmsServerList = f = c;
                        break;
                    }
                }
            }
            if (f != null && f.get(screen) instanceof com.mojang.realmsclient.gui.RealmsServerList list) {
                java.util.List<com.mojang.realmsclient.dto.RealmsServer> out = new java.util.ArrayList<>();
                list.forEach(out::add);
                return out;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // an empty list, as a screen that has not loaded its servers yet
        }
        return new java.util.ArrayList<>();
    }

    /**
     * 1.19.2's {@code MultiLineEditBox.renderHighlight(pose, x1, y1, x2, y2)} (private, opened by mods' access transformers; an editor subclass draws its
     * own selection with it): the selection quad inverted over the text, blue, with the OR_REVERSE colour logic op, as 1.19.2 drew it. 1.21.1's method
     * takes GuiGraphics and is private.
     */
    public static void renderHighlight(net.minecraft.client.gui.components.MultiLineEditBox box, PoseStack pose, int x1, int y1, int x2, int y2) {
        Matrix4f m = pose.last().pose();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(0.0F, 0.0F, 1.0F, 1.0F);
        com.mojang.blaze3d.systems.RenderSystem.enableColorLogicOp();
        com.mojang.blaze3d.systems.RenderSystem.logicOp(com.mojang.blaze3d.platform.GlStateManager.LogicOp.OR_REVERSE);
        com.mojang.blaze3d.vertex.BufferBuilder b = com.mojang.blaze3d.vertex.Tesselator.getInstance()
                .begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
        b.addVertex(m, x1, y2, 0.0F);
        b.addVertex(m, x2, y2, 0.0F);
        b.addVertex(m, x2, y1, 0.0F);
        b.addVertex(m, x1, y1, 0.0F);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.buildOrThrow());
        com.mojang.blaze3d.systems.RenderSystem.disableColorLogicOp();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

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
        // a mod superclass's own drawing (its render/renderButton, bridged when that class is translated) wins over the default
        Method own = RENDER_BUTTON.get(w.getClass());
        if (own != null) {
            try {
                own.invoke(w, Gui1192.pose(graphics), mouseX, mouseY, partialTick);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e.getCause() != null ? e.getCause() : e);
            }
            return;
        }
        drawDefault(w, graphics, mouseX, mouseY, partialTick);
    }

    /** The body itself, which a class's own {@code render} or {@code renderButton} calls as its super method. */
    public static void drawDefault(Object self, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!(self instanceof AbstractWidget w)) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack ps = Gui1192.pose(graphics);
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
        int color = w.getFGColor(); // Forge's patch of this line (1.16.5 to 1.19.2): the widget's own colour, else white or grey
        graphics.drawCenteredString(mc.font, w.getMessage(), w.getX() + w.getWidth() / 2, w.getY() + (w.getHeight() - 8) / 2,
                color | Mth.ceil(alpha * 255.0F) << 24);
    }

    /**
     * {@code IItemDecorator.render(graphics, font, stack, x, y)} of a Forge 43 decorator, whose {@code render(font, stack, x, y, blitOffset)} drew through
     * the render system's model-view matrix: the graphics' pose (the container offset 1.21.1 keeps there) is applied to it around the call.
     */
    /**
     * A 1.19.2 item decorator written as a lambda or method reference (its class is made at run time, so no bridge method can be added): the adapter
     * passes this as the old {@code blitOffset}. It applies the graphics' pose to the model view, as {@link #decorate} does for a decorator class;
     * {@link #endLambdaDecoration} restores it after the call.
     */
    public static float beginLambdaDecoration(GuiGraphics graphics) {
        Gui1192.pose(graphics);
        var mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(graphics.pose().last().pose());
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        return 200.0F;
    }

    /** The result of a lambda decorator: the model view {@link #beginLambdaDecoration} changed goes back first. */
    public static boolean endLambdaDecoration(boolean drawn) {
        com.mojang.blaze3d.systems.RenderSystem.getModelViewStack().popMatrix();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        return drawn;
    }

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
        player.connection.sendCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(command));
    }

    /** {@code player.commandUnsigned(command)}: sent if it needs no signature; whether it was. */
    public static boolean commandUnsigned(LocalPlayer player, String command) {
        return player.connection.sendUnsignedCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(command));
    }

    /** {@code ConnectScreen.startConnecting(parent, mc, address, data)} (1.20 added the quick play flag). */
    public static void startConnecting(Screen parent, Minecraft mc, ServerAddress address, ServerData data) {
        ConnectionCompat.startConnecting(parent, mc, address, data, false);
    }

    // --- ATM8 client gaps: drawInBatch with the see-through and the bidirectional flag (1.18.2's helper; the other old shapes are Calls1182 rows)
    public static int drawInBatch(net.minecraft.client.gui.Font font, String text, float x, float y, int color, boolean shadow, org.joml.Matrix4f matrix, net.minecraft.client.renderer.MultiBufferSource buffers,
            boolean seeThrough, int background, int light, boolean bidi) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.Calls1182.drawInBatch(font, text, x, y, color, shadow, matrix, buffers, seeThrough, background, light, bidi);
    }

    // --- END ATM8 client gaps

    /**
     * {@code TextureAtlas.getSprite(name)} up to 1.19.2: an atlas that was not stitched yet answered null (its sprite map was empty), mods looked sprites up
     * in {@code TextureStitchEvent.Pre} and kept them until {@code Post} refreshed them (Blood Magic's rune and altar sprites). 1.19.3 throws "Tried to
     * lookup sprite, but atlas is not initialized" there; this answers null in that case and the sprite (or the missing sprite) otherwise.
     */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite getSprite(net.minecraft.client.renderer.texture.TextureAtlas atlas,
            net.minecraft.resources.ResourceLocation name) {
        // while models bake, the bake's own sprite: the atlas's is installed after the bake (null on the first load, the last pack's on a reload)
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.current() != null) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.atlasSprite(atlas, name);
        }
        try {
            return atlas.getSprite(name);
        } catch (IllegalStateException notStitched) {
            return null;
        }
    }

    /**
     * {@code animatedTexture.close()} (1.17-1.19.2 freed the frame interpolation image there): 1.21.1's animation owns no image of its own (its
     * ticker's buffers go with the ticker, the frames with {@code SpriteContents.close()}), so there is nothing to free. An animation of a mod's own does.
     */
    public static void closeAnimation(Object animation) {
        if (animation instanceof LegacyAnimatedTexture1192 legacy) legacy.close();
    }

    /** {@code LocalPlayer.sprintTime} up to 1.19.2: the ticks since the player last started or stopped sprinting. */
    public static int sprintTime(net.minecraft.client.player.LocalPlayer player) {
        return ((org.kylebeep.legacyconnector.v1_19_2.client.SprintTime1192) player).legacyconnector$getSprintTime();
    }

    public static void setSprintTime(net.minecraft.client.player.LocalPlayer player, int ticks) {
        ((org.kylebeep.legacyconnector.v1_19_2.client.SprintTime1192) player).legacyconnector$setSprintTime(ticks);
    }

    /** {@code ItemCombinerScreen.renderErrorIcon} (1.19.4): a 1.19.2 screen drew the crossed arrow in its own {@code renderBg}. */
    public static void renderErrorIcon(Object screen, GuiGraphics graphics, int x, int y) {}

    /** {@code HumanoidMobRenderer.getTextureLocation}: the player texture 1.19.2's class answered for a renderer without one of its own. */
    public static ResourceLocation humanoidTexture(Object renderer, net.minecraft.world.entity.Entity entity) {
        return ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    }
}
