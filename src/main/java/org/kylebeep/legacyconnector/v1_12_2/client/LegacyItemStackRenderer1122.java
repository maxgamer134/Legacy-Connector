package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Draws the 1.12.2 items whose model is built in ({@code IBakedModel.isBuiltInRenderer}), as 1.12's RenderItem did: through the item's
 * {@code TileEntityItemStackRenderer} (Item.setTileEntityItemStackRenderer), else through the tile entity renderer bound to the class
 * the mod gave {@code ForgeHooksClient.registerTESRItemStack}, drawing no tile entity at the origin (a fresh one for fast renderers).
 */
public final class LegacyItemStackRenderer1122 extends BlockEntityWithoutLevelRenderer {
    private static final java.util.Map<Class<?>, TileEntity> TILES = new java.util.HashMap<>();

    public LegacyItemStackRenderer1122() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    /**
     * CodeChickenLib's {@code IItemRenderer}: a baked model a mod registered for its item (ModelRegistryHelper.register) that draws the item itself
     * in {@code renderItem(stack, transformType)} (Thermal Expansion's Strongbox, cell frames, ...). 1.12's CCRenderItem called it where the
     * model said it was built in; the modern renderer gets here instead and finds the model again.
     */
    private boolean drawItemRenderer(net.minecraft.world.item.ItemStack stack, ItemStack view, ItemDisplayContext context) throws ReflectiveOperationException {
        var model = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        if (!(model instanceof Models1122.ModernView mv)) return false;
        Object legacyModel = mv.mcc$legacy();
        java.lang.reflect.Method m = itemRendererMethod(legacyModel.getClass());
        if (m == null) return false;
        m.invoke(legacyModel, view, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.mcc$of(context));
        return true;
    }

    /** 1.12's setupGuiTransform: lighting on for a gui3d model, off for others. A model that is only {@code builtin/entity} was gui3d. */
    private static boolean gui3d(net.minecraft.world.item.ItemStack stack) {
        var model = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        return !(model instanceof Models1122.ModernView) || model.isGui3d();
    }

    private static final java.util.Map<Class<?>, java.util.Optional<java.lang.reflect.Method>> ITEM_RENDERERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The {@code renderItem(ItemStack, TransformType)} of a class implementing an interface called IItemRenderer, or null. */
    private static java.lang.reflect.Method itemRendererMethod(Class<?> cls) {
        return ITEM_RENDERERS.computeIfAbsent(cls, c -> {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                for (Class<?> i : allInterfaces(k)) {
                    if (!i.getSimpleName().equals("IItemRenderer")) continue;
                    for (var m : i.getMethods()) {
                        if (m.getName().equals("renderItem") && m.getParameterCount() == 2 && m.getParameterTypes()[0] == ItemStack.class) {
                            try {
                                var impl = c.getMethod(m.getName(), m.getParameterTypes());
                                impl.setAccessible(true);
                                return java.util.Optional.of(impl);
                            } catch (NoSuchMethodException | RuntimeException e) {
                                return java.util.Optional.empty();
                            }
                        }
                    }
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }

    private static java.util.List<Class<?>> allInterfaces(Class<?> c) {
        java.util.List<Class<?>> out = new java.util.ArrayList<>();
        java.util.ArrayDeque<Class<?>> todo = new java.util.ArrayDeque<>(java.util.Arrays.asList(c.getInterfaces()));
        while (!todo.isEmpty()) {
            Class<?> i = todo.poll();
            out.add(i);
            todo.addAll(java.util.Arrays.asList(i.getInterfaces()));
        }
        return out;
    }

    @Override
    public void renderByItem(net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        ItemStack view = Stacks1122.fromModern(stack);
        if (view == null || view.isEmpty()) return;
        boolean lit = context != ItemDisplayContext.GUI || gui3d(stack);
        int outer = RenderContext.saveCull();
        RenderContext.beginWorld(pose, buffers, light, overlay);
        Object slot = context == ItemDisplayContext.GUI ? RenderContext.beginSlotItem(lit) : null;
        try {
            Tessellator.mcc$reset();
            startState(context, (outer & 1) != 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
            var item = view.getItem();
            // 1.12's RenderItem bound the block atlas before every item model, so renderers that never bind a texture draw on it; without this
            // they drew on whatever was bound last (Thermal Dynamics' covers in slots sampled a strongbox's purple texture)
            TextureManager.mcc$instance().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            if (drawItemRenderer(stack, view, context)) return;
            // 1.12 asked the item for the stack's metadata when it looked the model up, just before drawing it; mods use that call to hand
            // the stack to their renderer (Lycanites' parts keep it in a static there)
            item.getMetadata(view);
            // the item's own renderer, else the global one: mods replace TileEntityItemStackRenderer.instance with a wrapper that draws their
            // items and forwards the rest to the renderer it replaced (several mods chain that way), down to the base renderer, which draws the
            // tile entity of ForgeHooksClient.registerTESRItemStack (drawRegisteredTile), as Forge's own base renderer did
            TileEntityItemStackRenderer teisr = item.getTileEntityItemStackRenderer();
            if (teisr == null) teisr = TileEntityItemStackRenderer.instance;
            if (teisr != null) teisr.renderByItem(view); // 1.12 called the one-argument form (it forwards to the two-argument one): Mekanism overrides only that, so its generators, energy cubes and jetpacks drew nothing
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            RenderContext.failed();
            RenderErrors1122.report("drawing a built-in item model", e);
        } finally {
            Tessellator.mcc$reset();
            if (context == ItemDisplayContext.GUI) RenderContext.endSlotItem(slot);
            RenderContext.restoreCull(outer); // drawn inside a tile entity's renderer: what that draws next is culled as before
            RenderContext.end();
        }
    }

    /**
     * The state 1.12's RenderItem.renderItemModel left to every item model it drew, built-in ones included. Alpha blending (SRC_ALPHA,
     * ONE_MINUS_SRC_ALPHA, alpha func 0.1): item renderers rely on it for translucent layers (glass drawn from a texture with alpha 26/255:
     * without it the pass draws opaque). GL_CULL_FACE: see {@link #culls}; without it a pane was blended twice, once for each of its faces.
     */
    static void startState(ItemDisplayContext context, boolean outerCull) {
        RenderContext.setCull(culls(context, outerCull));
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableBlend();
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendFunc(770, 771);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.alphaFunc(516, 0.1F);
    }

    /**
     * Whether 1.12.2 had GL_CULL_FACE on when it drew an item: always, but for what a living entity holds or wears ({@code RenderLivingBase.doRender}
     * switched it off around the entity and its layers). NONE is legacy code drawing an item itself: the caller's state.
     */
    static boolean culls(ItemDisplayContext context, boolean outer) {
        return switch (context) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD -> false;
            case NONE -> outer;
            default -> true;
        };
    }

    /** The tile entity renderer of the class the mod gave ForgeHooksClient.registerTESRItemStack for this item and metadata, if any. */
    public static void drawRegisteredTile(ItemStack view) {
        if (view == null || view.isEmpty()) return;
        var before = RenderContext.mark(); // a mod's own item renderer may have called this in the middle of its drawing
        try {
            Class<?> cls = legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.mcc$tesrItem(view.getItem(), view.mcc$rawDamage());
            if (cls == null) return;
            TileEntityRendererDispatcher dispatcher = TileEntityRendererDispatcher.instance;
            if (dispatcher.renderEngine == null) dispatcher.renderEngine = TextureManager.mcc$instance();
            @SuppressWarnings("unchecked")
            var renderer = dispatcher.<TileEntity>getRenderer((Class<? extends TileEntity>) cls);
            if (renderer == null) return;
            if (!renderer.hasFastRenderer()) {
                // Forge passed no tile entity here: renderers test for null to tell the item from a placed block, and one that got a
                // tile without a world threw (Botania's avatar and bellows)
                renderer.render(null, 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
                return;
            }
            TileEntity te;
            synchronized (TILES) {
                te = TILES.get(cls);
                if (te == null) {
                    var ctor = cls.getDeclaredConstructor();
                    ctor.setAccessible(true);
                    te = (TileEntity) ctor.newInstance();
                    TILES.put(cls, te);
                }
            }
            dispatcher.render(te, 0.0D, 0.0D, 0.0D, 0.0F, -1, 1.0F);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            RenderContext.back(before);
            RenderErrors1122.report("drawing a registered item tile entity", e);
        }
    }
}
