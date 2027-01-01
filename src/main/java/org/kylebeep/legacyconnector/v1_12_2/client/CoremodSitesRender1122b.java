package org.kylebeep.legacyconnector.v1_12_2.client;

import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of Minecraft 1.12.2's client rendering, GUI and texture code (part b): GL state switches, skin images, the cape layer, texture and
 * sprite loading, translations, splashes, the GUI scale, container overlays, model parts, block quads, entity shadows and flames. Each site is keyed to the
 * vanilla place. The shim methods of those places call the sites for legacy content; the mixins named {@code *HookRender1122bMixin} call them where the
 * 1.21 game does the same thing for its own content. A site does nothing unless the loader listed a hook for it. Nothing here knows a mod.
 *
 * <p>Some 1.12.2 transformers skip the rest of the method when their hook answers <b>false</b> ({@code ifne} over the {@code return}): the skin area, the
 * cape and the shadow-and-fire places. Their sites go by the first hook's answer ({@link Site#answer}); the other head-cancel places skip on true.
 */
public final class CoremodSitesRender1122b {
    /** Initialises the sites (so the start report sees their keys). */
    public static void touch() {
        Client.touch();
    }

    private CoremodSitesRender1122b() {}

    private static final String MC = "net/minecraft/client/";
    private static final String GSM = MC + "renderer/GlStateManager.";

    private static final Class<?> BLEND_STATE = legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.BlendState.class;
    private static final Class<?> IMAGE_BUFFER = legacyconnector.v1_12_2.net.minecraft.client.renderer.ImageBufferDownload.class;
    private static final Class<?> DOWNLOAD = legacyconnector.v1_12_2.net.minecraft.client.renderer.ThreadDownloadImageData.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> CLIENT_PLAYER = legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer.class;
    private static final Class<?> RESOURCE_LOCATION = legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class;
    private static final Class<?> RESOURCE = legacyconnector.v1_12_2.net.minecraft.client.resources.IResource.class;
    private static final Class<?> GUI_CONTAINER = legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer.class;
    private static final Class<?> MODEL_RENDERER = legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer.class;
    private static final Class<?> WORLD_CLIENT = legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient.class;
    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> BLOCK_ACCESS = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> BUFFER_BUILDER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder.class;
    private static final Class<?> BAKED_QUAD = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad.class;
    private static final Class<?> BOAT = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.class;
    private static final Class<?> SPRITE = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite.class;
    private static final Class<?> TEXTURE_MAP = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.class;

    // ---- GlStateManager: fixed-function switches (shim only: 1.21 has no lighting or alpha-test switch) and the blend, depth and colour state

    /** GlStateManager.enableLighting, first thing. */
    public static final Site LIGHTING_ON = CoremodSites.site("GL lighting switched on", new Class<?>[0], GSM + "func_179145_e()V#head");
    /** GlStateManager.disableLighting, first thing. */
    public static final Site LIGHTING_OFF = CoremodSites.site("GL lighting switched off", new Class<?>[0], GSM + "func_179140_f()V#head");
    /** GlStateManager.enableAlpha, first thing. */
    public static final Site ALPHA_ON = CoremodSites.site("GL alpha test switched on", new Class<?>[0], GSM + "func_179141_d()V#head");
    /** GlStateManager.color(r, g, b, a): the hook answers the alpha. Value: the alpha. */
    public static final Site COLOR_ALPHA = CoremodSites.site("GL colour alpha", new Class<?>[] {float.class}, GSM + "func_179131_c(FFFF)V#head")
            .returns(float.class).plain();
    /** GlStateManager.depthMask: the hook answers the flag. Value: the flag. */
    public static final Site DEPTH_MASK = CoremodSites.site("GL depth mask", new Class<?>[] {boolean.class}, GSM + "func_179132_a(Z)V#after:iload 0")
            .returns(boolean.class).plain();
    /** GlStateManager.disableBlend, first thing: true leaves blending on. */
    public static final Site DISABLE_BLEND = CoremodSites.site("GL blending switched off", new Class<?>[0], GSM + "func_179084_k()V#head")
            .returns(boolean.class);
    /** GlStateManager.blendFunc: true leaves the call out (the hook set its own function). Values: source, destination, the legacy blend state. */
    public static final Site BLEND_FUNC = CoremodSites.site("GL blend function", new Class<?>[] {int.class, int.class, BLEND_STATE},
            GSM + "func_179112_b(II)V#after:getstatic net/minecraft/client/renderer/GlStateManager.field_179157_e Lnet/minecraft/client/renderer/GlStateManager$BlendState;")
            .returns(boolean.class);
    /** GlStateManager.tryBlendFuncSeparate: the same, with the alpha factors. */
    public static final Site BLEND_FUNC_SEPARATE = CoremodSites.site("GL separate blend function",
            new Class<?>[] {int.class, int.class, int.class, int.class, BLEND_STATE},
            GSM + "func_179120_a(IIII)V#after:getstatic net/minecraft/client/renderer/GlStateManager.field_179157_e Lnet/minecraft/client/renderer/GlStateManager$BlendState;")
            .returns(boolean.class);

    // ---- skins

    /** ImageBufferDownload.parseUserSkin, once the 64x64 image is made and before the skin is drawn into it. Values: the buffer, the skin read, the new image. */
    public static final Site SKIN_READ = CoremodSites.site("skin image processed", new Class<?>[] {IMAGE_BUFFER, BufferedImage.class, BufferedImage.class},
            MC + "renderer/ImageBufferDownload.func_78432_a(Ljava/awt/image/BufferedImage;)Ljava/awt/image/BufferedImage;#after:aload 2");
    /** ImageBufferDownload.setAreaOpaque, first thing: false leaves the area alone (the hook made it opaque its own way). Values: buffer, x, y, x2, y2. */
    public static final Site SKIN_OPAQUE = CoremodSites.site("skin area made opaque", new Class<?>[] {IMAGE_BUFFER, int.class, int.class, int.class, int.class},
            MC + "renderer/ImageBufferDownload.func_78433_b(IIII)V#head-cancel").returns(boolean.class);
    /** ThreadDownloadImageData.setBufferedImage, first thing. Values: the texture, the image. */
    public static final Site SKIN_DOWNLOADED = CoremodSites.site("downloaded image set", new Class<?>[] {DOWNLOAD, BufferedImage.class},
            MC + "renderer/ThreadDownloadImageData.func_147641_a(Ljava/awt/image/BufferedImage;)V#after:aload 1");

    // ---- cape layer

    private static final String CAPE = MC + "renderer/entity/layers/LayerCape.func_177141_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFFFFFF)V#";
    /** LayerCape.doRenderLayer, the chest stack it checks for an elytra: the hook answers the stack. Values: the stack, the player. */
    public static final Site CAPE_CHEST = CoremodSites.site("cape layer chest stack", new Class<?>[] {ITEM_STACK, CLIENT_PLAYER},
            CAPE + "after:invokevirtual net/minecraft/client/entity/AbstractClientPlayer.func_184582_a(Lnet/minecraft/inventory/EntityEquipmentSlot;)Lnet/minecraft/item/ItemStack;")
            .returns(ITEM_STACK);
    /** LayerCape.doRenderLayer, after the chest stack: false leaves the cape out. Value: the player. */
    public static final Site CAPE_SHOWN = CoremodSites.site("cape shown", new Class<?>[] {CLIENT_PLAYER}, CAPE + "after:astore 9").returns(boolean.class);

    // ---- the frame

    /**
     * EntityRenderer.renderWorldPass, after a switch of the profiler section: the place name does not say which one. The one known hook stands at
     * "prepareterrain", when the sky is drawn and nothing else is yet, so that is when it is told.
     */
    public static final Site SKY_DRAWN = CoremodSites.site("sky drawn, terrain not yet", new Class<?>[0],
            MC + "renderer/EntityRenderer.func_175068_a(IFJ)V#after:invokevirtual net/minecraft/profiler/Profiler.func_76318_c(Ljava/lang/String;)V")
            .returns(void.class);

    /** {@link #SKY_DRAWN}, once a frame. */
    public static void skyDrawn() {
        if (SKY_DRAWN.listed() && SKY_DRAWN.active()) SKY_DRAWN.fire();
    }

    // ---- textures, sprites, resources

    private static final String TM = MC + "renderer/texture/TextureManager.func_110579_a(Lnet/minecraft/util/ResourceLocation;Lnet/minecraft/client/renderer/texture/ITextureObject;)Z#";
    /** TextureManager.loadTexture, at the end (also when loading failed), the texture still bound. Value: the location. */
    public static final Site TEXTURE_LOADED = CoremodSites.site("texture loaded", new Class<?>[] {RESOURCE_LOCATION},
            TM + "tail", TM + "after:invokespecial net/minecraft/util/ReportedException.<init>(Lnet/minecraft/crash/CrashReport;)V");
    /** TextureAtlasSprite.generateMipmaps, first thing. Value: the sprite. */
    public static final Site SPRITE_MIPMAPS = CoremodSites.site("sprite mipmaps generated", new Class<?>[] {SPRITE},
            MC + "renderer/texture/TextureAtlasSprite.func_147963_d(I)V#head");
    /** TextureMap.registerSprite, once a new sprite is made for a location. Values: the atlas, the sprite. */
    public static final Site SPRITE_REGISTERED = CoremodSites.site("sprite registered", new Class<?>[] {TEXTURE_MAP, SPRITE},
            MC + "renderer/texture/TextureMap.func_174942_a(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;#after:aload 0");
    /** SimpleReloadableResourceManager.getResource, first thing: the hook answers the resource (for locations of its own subclass). Value: the location. */
    public static final Site RESOURCE_LOOKUP = CoremodSites.site("resource looked up", new Class<?>[] {RESOURCE_LOCATION},
            MC + "resources/SimpleReloadableResourceManager.func_110536_a(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/client/resources/IResource;#head")
            .returns(RESOURCE);
    /** Minecraft.refreshResources, the list of default packs before they are loaded: hooks add packs. Value: the list. */
    public static final Site RESOURCE_PACKS = CoremodSites.site("resource packs refreshed", new Class<?>[] {List.class},
            MC + "Minecraft.func_110436_a()V#after:astore 1");
    /** The same list right before the resource manager loads it, behind the player's packs: what hooks add here wins over everything. Value: the list. */
    public static final Site RESOURCE_PACKS_FORCED = CoremodSites.site("resource packs loaded", new Class<?>[] {List.class},
            MC + "Minecraft.func_110436_a()V#after:getfield net/minecraft/client/Minecraft.field_110451_am Lnet/minecraft/client/resources/IReloadableResourceManager;");

    // ---- translations and splashes

    private static final String LOCALE = MC + "resources/Locale.func_135022_a(Lnet/minecraft/client/resources/IResourceManager;Ljava/util/List;)V#";
    /** Locale.loadLocaleDataFiles: hooks add entries to the table. Values: the language codes, the table. */
    public static final Site TRANSLATIONS_LOADED = CoremodSites.site("translations loaded", new Class<?>[] {List.class, Map.class}, LOCALE + "after:aload 0");
    /** Locale.loadLocaleDataFiles, each language before its files: hooks add entries for it. Values: the language code, the table. */
    public static final Site TRANSLATIONS_LANGUAGE = CoremodSites.site("translations of a language", new Class<?>[] {String.class, Map.class},
            LOCALE + "after:aastore");
    /** GuiMainMenu's constructor, the splash list read: hooks add splashes. Value: the list. */
    public static final Site SPLASHES = CoremodSites.site("title screen splashes", new Class<?>[] {List.class}, MC + "gui/GuiMainMenu.<init>()V#after:astore 2");

    // ---- GUI

    /** LoadingScreenRenderer.displayLoadingString, the progress it resets to (-1): the hook answers it. */
    public static final Site LOADING_PROGRESS = CoremodSites.site("loading screen progress reset", new Class<?>[] {int.class},
            MC + "LoadingScreenRenderer.func_73719_c(Ljava/lang/String;)V#const:-1").returns(int.class).plain();
    /** GuiTextField.setFocused, at the end. Value: the focus. */
    public static final Site TEXT_FOCUS = CoremodSites.site("text field focused", new Class<?>[] {boolean.class}, MC + "gui/GuiTextField.func_146195_b(Z)V#tail");
    /** ScaledResolution, whether the unicode font forces an even GUI scale: the hook answers it. Value: the flag. */
    public static final Site GUI_SCALE_UNICODE = CoremodSites.site("GUI scale unicode rule", new Class<?>[] {boolean.class},
            MC + "gui/ScaledResolution.<init>(Lnet/minecraft/client/Minecraft;)V#after:istore 2").returns(boolean.class).plain();
    /** GuiContainer.drawScreen, after the slots, before the foreground layer. Value: the screen. */
    public static final Site SLOT_OVERLAYS = CoremodSites.site("container slots drawn", new Class<?>[] {GUI_CONTAINER},
            MC + "gui/inventory/GuiContainer.func_73863_a(IIF)V#after:iload 2");
    /** InventoryEffectRenderer.drawActivePotionEffects, how far left of the GUI the effects start (124): the hook answers it. */
    public static final Site EFFECT_OFFSET = CoremodSites.site("effect list offset", new Class<?>[] {int.class},
            MC + "renderer/InventoryEffectRenderer.func_147044_g()V#const:124").returns(int.class).plain();

    // ---- models, entities, blocks

    /** ModelRenderer.render and renderWithRotation (which draws through render here), first thing. Value: the part. */
    public static final Site MODEL_PART = CoremodSites.site("model part rendered", new Class<?>[] {MODEL_RENDERER},
            MC + "model/ModelRenderer.func_78785_a(F)V#after:aload 0", MC + "model/ModelRenderer.func_78791_b(F)V#after:aload 0");
    /** PlayerControllerMP.onStoppedUsingItem, after the held item is synced: true leaves the rest out. */
    public static final Site STOP_USING = CoremodSites.site("item use stopped (client)", new Class<?>[0],
            MC + "multiplayer/PlayerControllerMP.func_78766_c(Lnet/minecraft/entity/player/EntityPlayer;)V#cancel-after:invokespecial net/minecraft/client/multiplayer/PlayerControllerMP.func_78750_j()V")
            .returns(boolean.class);
    /** WorldClient.addEntityToWorld, first thing: true leaves the entity out. Values: the world, the network id, the entity. */
    public static final Site ADD_ENTITY = CoremodSites.site("entity added to the client world", new Class<?>[] {WORLD_CLIENT, int.class, ENTITY},
            MC + "multiplayer/WorldClient.func_73027_a(ILnet/minecraft/entity/Entity;)V#cancel-after:iload 1").returns(boolean.class);
    /** BlockModelRenderer.renderQuadsFlat, each quad once its data, light and tint are in. Values: world, state, position, buffer, quad, light. */
    public static final Site QUAD_FLAT = CoremodSites.site("flat block quad", new Class<?>[] {BLOCK_ACCESS, STATE, BLOCK_POS, BUFFER_BUILDER, BAKED_QUAD, int.class},
            MC + "renderer/BlockModelRenderer.func_187496_a(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;IZLnet/minecraft/client/renderer/BufferBuilder;Ljava/util/List;Ljava/util/BitSet;)V#after:dload 14");
    /** BufferBuilder.getDistanceSq: the hook answers the distance of a quad. Values: the buffer data, camera x, y, z, the vertex size in ints, the offset. */
    public static final Site QUAD_DISTANCE = CoremodSites.site("quad sort distance", new Class<?>[] {FloatBuffer.class, float.class, float.class, float.class, int.class, int.class},
            MC + "renderer/BufferBuilder.func_181665_a(Ljava/nio/FloatBuffer;FFFII)F#tail").returns(float.class).plain();
    /** Render.doRenderShadowAndFire, first thing: false leaves the shadow and the flames out. Value: the entity. */
    public static final Site SHADOW_AND_FIRE = CoremodSites.site("entity shadow and flames", new Class<?>[] {ENTITY},
            MC + "renderer/entity/Render.func_76979_b(Lnet/minecraft/entity/Entity;DDDFF)V#head-cancel").returns(boolean.class);
    /** RenderBoat.renderMultipass, after the model's second pass. Values: the boat, the partial tick. */
    public static final Site BOAT_PASS = CoremodSites.site("boat second pass", new Class<?>[] {BOAT, float.class},
            MC + "renderer/entity/RenderBoat.func_188300_b(Lnet/minecraft/entity/item/EntityBoat;DDDFF)V#after:invokeinterface net/minecraft/client/model/IMultipassModel.func_187054_b(Lnet/minecraft/entity/Entity;FFFFFF)V");
    /** ItemRenderer.updateEquippedItem, the attack strength the hand's height follows: the hook answers it. Value: the strength. */
    public static final Site HAND_ATTACK_STRENGTH = CoremodSites.site("first person attack strength", new Class<?>[] {float.class},
            MC + "renderer/ItemRenderer.func_78441_a()V#after:fstore 4").returns(float.class).plain();
    /** TileEntityItemStackRenderer.renderByItem(stack), first thing. Value: the stack. */
    public static final Site ITEM_RENDER_STACK = CoremodSites.site("built-in item model drawn", new Class<?>[] {ITEM_STACK},
            MC + "renderer/tileentity/TileEntityItemStackRenderer.func_179022_a(Lnet/minecraft/item/ItemStack;)V#head");

    // ---- helpers for the shim and the mixins

    /** The GL sites' hooks draw with legacy GL, which reaches the modern state calls again: those inner calls are not hooked (1.12 hooks called raw GL). */
    private static boolean inGlHook;

    private static void failed(String what, Throwable t) {
        RenderErrors1122.report("running a coremod hook (" + what + ")", t);
    }

    /** A head hook without values. */
    public static void fire(Site site) {
        if (!site.active()) return;
        try {
            site.fire();
        } catch (RuntimeException | LinkageError e) {
            failed("site", e);
        }
    }

    /** A void hook with values. */
    public static void fire(Site site, Object... values) {
        if (!site.active()) return;
        try {
            site.fire(values);
        } catch (RuntimeException | LinkageError e) {
            failed("site", e);
        }
    }

    /** A number constant (or value) the hook answers in place of {@code value}. */
    public static int intValue(Site site, int value) {
        if (!site.active()) return value;
        try {
            return site.replace(null, value) instanceof Number n ? n.intValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    public static float floatValue(Site site, float value) {
        if (!site.active()) return value;
        try {
            return site.replace(null, value) instanceof Number n ? n.floatValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    /** BufferBuilder.getDistanceSq at its end: the hook's distance in place of the one computed. */
    public static float quadDistance(float value, FloatBuffer buffer, float x, float y, float z, int integerSize, int offset) {
        if (!QUAD_DISTANCE.active()) return value;
        try {
            return QUAD_DISTANCE.replace(null, buffer, x, y, z, integerSize, offset) instanceof Number n ? n.floatValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    /** A value the hooks pass through ({@code (Z)Z}, {@code (F)F}). */
    public static boolean passBoolean(Site site, boolean value) {
        if (!site.active()) return value;
        try {
            return site.modify(0, value) instanceof Boolean b ? b : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    public static float passFloat(Site site, float value) {
        if (!site.active()) return value;
        try {
            return site.modify(0, value) instanceof Number n ? n.floatValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    /** A head-cancel place whose hooks skip the method on true. */
    public static boolean cancels(Site site, Object... values) {
        if (!site.active()) return false;
        try {
            return site.cancels(values);
        } catch (RuntimeException | LinkageError e) {
            failed("site", e);
            return false;
        }
    }

    /** A place whose transformer goes on only when the hook answers true ({@code ifne}/{@code ifeq} over the rest): false when the hook said "leave it out". */
    public static boolean goesOn(Site site, Object... values) {
        if (!site.active()) return true;
        try {
            Object[] a = site.answer(values);
            return a == null || !Boolean.FALSE.equals(a[0]);
        } catch (RuntimeException | LinkageError e) {
            failed("site", e);
            return true;
        }
    }

    /**
     * {@link #BOAT_PASS} for a boat the game draws: 1.21's renderer does both of 1.12.2's passes in one go, and its matrix after the water patch is the one
     * 1.12.2's second pass had there. The hook draws on a copy of it.
     */
    public static void boatDrawn(net.minecraft.world.entity.vehicle.Boat boat, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        if (!BOAT_PASS.active()) return;
        pose.pushPose();
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(boat);
            prepareTiles(legacy.getEntityWorld(), partialTick);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
            fire(BOAT_PASS, legacy, partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed("boat", e);
        } finally {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            pose.popPose();
        }
    }

    /** No old renderer may have prepared the tile dispatcher yet: a hook that draws a tile reads the world and the viewer from it. */
    private static void prepareTiles(legacyconnector.v1_12_2.net.minecraft.world.World world, float partialTick) {
        var tiles = legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;
        if (tiles.world != null) return;
        try {
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            tiles.prepare(world, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$instance(), null,
                    mc == null ? null : mc.getRenderViewEntity(), null, partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed("tile dispatcher", e); // the hook may draw no tile
        }
    }

    // GL state: the shim's GlStateManager and 1.21's GlStateManager/RenderSystem (both reach here once per call)

    public static float colorAlpha(float alpha) {
        if (!COLOR_ALPHA.active()) return alpha;
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return passFloat(COLOR_ALPHA, alpha); // a chunk-building thread: no GL, no guard
        if (inGlHook) return alpha;
        inGlHook = true;
        try {
            return passFloat(COLOR_ALPHA, alpha);
        } finally {
            inGlHook = false;
        }
    }

    public static boolean depthMask(boolean flag) {
        if (inGlHook || !DEPTH_MASK.active()) return flag;
        inGlHook = true;
        try {
            return passBoolean(DEPTH_MASK, flag);
        } finally {
            inGlHook = false;
        }
    }

    /** True when a hook keeps blending on. */
    public static boolean disableBlendCancelled() {
        if (inGlHook || !DISABLE_BLEND.active()) return false;
        inGlHook = true;
        try {
            return cancels(DISABLE_BLEND);
        } finally {
            inGlHook = false;
        }
    }

    /** True when a hook set the function itself (the call is left out). */
    public static boolean blendFuncCancelled(int src, int dst) {
        if (inGlHook || !BLEND_FUNC.active()) return false;
        inGlHook = true;
        try {
            return cancels(BLEND_FUNC, src, dst, legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendState);
        } finally {
            inGlHook = false;
        }
    }

    public static boolean blendFuncSeparateCancelled(int src, int dst, int srcAlpha, int dstAlpha) {
        if (inGlHook || !BLEND_FUNC_SEPARATE.active()) return false;
        inGlHook = true;
        try {
            return cancels(BLEND_FUNC_SEPARATE, src, dst, srcAlpha, dstAlpha, legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendState);
        } finally {
            inGlHook = false;
        }
    }

    /** The shim GlStateManager's lighting and alpha switches (on the render thread only: a chunk-building thread has no GL). */
    public static void glSwitch(Site site) {
        if (inGlHook || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        inGlHook = true;
        try {
            fire(site);
        } finally {
            inGlHook = false;
        }
    }

    // cape

    /** The chest stack the cape layer checks for an elytra, after the hooks (modern in and out). */
    public static net.minecraft.world.item.ItemStack capeChest(net.minecraft.world.item.ItemStack chest, Object legacyPlayer) {
        if (!CAPE_CHEST.active() || !CLIENT_PLAYER.isInstance(legacyPlayer)) return chest;
        try {
            Object answer = CAPE_CHEST.replace(null, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(chest), legacyPlayer);
            return answer instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack
                    ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack) : chest;
        } catch (RuntimeException | LinkageError e) {
            failed("cape chest", e);
            return chest;
        }
    }

    /** False when a hook leaves the cape out. */
    public static boolean capeShown(Object legacyPlayer) {
        if (!CLIENT_PLAYER.isInstance(legacyPlayer)) return true;
        return goesOn(CAPE_SHOWN, legacyPlayer);
    }

    // translations

    /** One language of 1.21's {@code ClientLanguage.loadFrom}, before its files: the hooks' entries first, the files override them as in 1.12. */
    public static Map<String, String> languageEntries(String language, Map<String, String> loaded) {
        if (!TRANSLATIONS_LANGUAGE.active()) return loaded;
        Map<String, String> table = new java.util.HashMap<>();
        fire(TRANSLATIONS_LANGUAGE, language, table);
        if (table.isEmpty()) return loaded;
        if (loaded != null) table.putAll(loaded);
        return table;
    }

    // entities

    /** Whether the shadow and the flames of an entity are drawn (1.21's dispatcher asks twice per entity: the answer is kept for the second). */
    private static java.lang.ref.WeakReference<net.minecraft.world.entity.Entity> shadowFireEntity = new java.lang.ref.WeakReference<>(null);
    private static boolean shadowFireAnswer;

    /** {@code reuse}: the dispatcher's second question for the same entity (the shadow after the flames) takes the kept answer. */
    public static boolean shadowAndFire(net.minecraft.world.entity.Entity entity, boolean reuse) {
        if (!SHADOW_AND_FIRE.active() || entity == null) return true;
        if (reuse && entity == shadowFireEntity.get()) return shadowFireAnswer;
        boolean answer;
        try {
            answer = goesOn(SHADOW_AND_FIRE, org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            failed("shadow and flames", e);
            answer = true;
        }
        shadowFireEntity = new java.lang.ref.WeakReference<>(entity);
        shadowFireAnswer = answer;
        return answer;
    }

    /** 1.21's {@code ClientLevel.addEntity} (the shim's addEntityToWorld goes through it): true leaves the entity out. */
    public static boolean addEntityCancelled(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity) {
        if (!ADD_ENTITY.active() || entity == null) return false;
        try {
            Object world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
            if (!WORLD_CLIENT.isInstance(world)) return false;
            return cancels(ADD_ENTITY, world, entity.getId(), org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            failed("entity added", e);
            return false;
        }
    }

    /** Client-only conversions (skin images): a nested class, so the sites above load without the client's classes. */
    public static final class Client {
        static void touch() {
        }

        private Client() {}

        /**
         * 1.21's {@code HttpTexture.processLegacySkin} through the 1.12 skin processing (which runs the skin sites): null when the image is not a skin size
         * (1.21 then handles it), else the processed 64x64 skin (the input is closed, as 1.21 does).
         */
        public static com.mojang.blaze3d.platform.NativeImage processSkin(com.mojang.blaze3d.platform.NativeImage image) {
            int width = image.getWidth(), height = image.getHeight();
            if (width != 64 || (height != 32 && height != 64)) return null;
            try {
                BufferedImage in = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) in.setRGB(x, y, swapRedBlue(image.getPixelRGBA(x, y)));
                BufferedImage out = new legacyconnector.v1_12_2.net.minecraft.client.renderer.ImageBufferDownload().parseUserSkin(in);
                if (out == null || out.getWidth() != 64 || out.getHeight() != 64) return null;
                var result = new com.mojang.blaze3d.platform.NativeImage(64, 64, true);
                for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) result.setPixelRGBA(x, y, swapRedBlue(out.getRGB(x, y)));
                image.close();
                return result;
            } catch (RuntimeException | LinkageError e) {
                failed("skin", e);
                return null;
            }
        }

        /** ARGB to ABGR and back (alpha and green stay). */
        private static int swapRedBlue(int colour) {
            return colour & 0xFF00FF00 | (colour & 0xFF) << 16 | colour >> 16 & 0xFF;
        }

        /** Whether any skin site is listed (1.21's skins then go through the 1.12 processing). */
        public static boolean skinHooked() {
            return SKIN_READ.listed() || SKIN_OPAQUE.listed();
        }
    }
}
