package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Places of Minecraft 1.12.2's client rendering code where coremods put hooks: biped model poses, armour glint, item drawing (world, GUI, slot
 * overlays), block meshing, player arms and renderer construction, entity and tile entity rendering, rotations, elytra and capes, the screen background.
 * Each site is keyed to the vanilla place. The 1.12.2 shim methods with real bodies call the sites for legacy content (marked
 * {@code coremod hook site (no-op unless listed)}); the mixins named {@code *Render1122Mixin} call the apply methods here for vanilla's own rendering
 * of modern objects, offering legacy views of them. Every site is a no-op while no hook is listed for it. Nothing here knows a mod.
 */
public final class CoremodSitesRender1122 {
    private CoremodSitesRender1122() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods");
    private static final String MC = "net/minecraft/";

    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> CLIENT_PLAYER = legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer.class;
    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;
    private static final Class<?> MODEL_BIPED = legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> BAKED = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel.class;
    private static final Class<?> TRANSFORM = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.class;
    private static final Class<?> FONT = legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.class;
    private static final Class<?> SLOT = legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class;
    private static final Class<?> HAND_SIDE = legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> BLOCK_ACCESS = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class;
    private static final Class<?> BUFFER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder.class;
    private static final Class<?> BLOCK_DISPATCHER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher.class;
    private static final Class<?> BLOCK_MODEL_RENDERER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelRenderer.class;
    private static final Class<?> RENDER = legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render.class;
    private static final Class<?> RENDER_LIVING = legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase.class;
    private static final Class<?> RENDER_PLAYER = RenderPlayer.class;
    private static final Class<?> RENDER_ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderEntityItem.class;
    private static final Class<?> TILE = legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class;
    private static final Class<?> RESOURCE = legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class;

    // ------------------------------------------------------------------ biped model

    private static final String BIPED = MC + "client/model/ModelBiped.";
    private static final String ANGLES = BIPED + "func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V";

    /** ModelBiped.setRotationAngles, before the pose is computed: the hook resets the model's rotation points. Values: model. */
    public static final Site BIPED_POINTS = CoremodSites.site("biped model pose (rotation points, 1.12.2)", new Class<?>[] {MODEL_BIPED, ENTITY},
            ANGLES + "#after:fmul");
    /**
     * ModelBiped.setRotationAngles, end: the hooks change the pose; also right before and inside its last statement, which copies the head's pose to the
     * headwear (after the last {@code rotateAngleX} it sets, and with the headwear loaded). Values: model, entity, limb swing, amount, age, head yaw, head pitch, scale. */
    public static final Site BIPED_ANGLES = CoremodSites.site("biped model pose (end, 1.12.2)",
            new Class<?>[] {MODEL_BIPED, ENTITY, float.class, float.class, float.class, float.class, float.class, float.class}, ANGLES + "#tail",
            ANGLES + "#after:putfield net/minecraft/client/model/ModelRenderer.field_78795_f F",
            ANGLES + "#after:getfield net/minecraft/client/model/ModelBiped.field_178720_f Lnet/minecraft/client/model/ModelRenderer;");
    /** ModelBiped.render, end. Values as {@link #BIPED_ANGLES}. */
    public static final Site BIPED_RENDER = CoremodSites.site("biped model render (end, 1.12.2)",
            new Class<?>[] {MODEL_BIPED, ENTITY, float.class, float.class, float.class, float.class, float.class, float.class},
            BIPED + "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#tail");

    // ------------------------------------------------------------------ armour layer

    private static final String ARMOR = MC + "client/renderer/entity/layers/LayerArmorBase.";
    private static final String GLINT = ARMOR + "func_188364_a(Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/entity/EntityLivingBase;"
            + "Lnet/minecraft/client/model/ModelBase;FFFFFFF)V";
    private static final String ARMOR_LAYER = ARMOR + "func_188361_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V";

    /** LayerArmorBase.renderEnchantedGlint, start. */
    public static final Site GLINT_START = CoremodSites.site("armour glint (start, 1.12.2)", new Class<?>[0], GLINT + "#head");
    /** LayerArmorBase.renderEnchantedGlint, after each of its colour calls: the hooks set their own colour. */
    public static final Site GLINT_COLOR = CoremodSites.site("armour glint colour (1.12.2)", new Class<?>[0],
            GLINT + "#after:invokestatic net/minecraft/client/renderer/GlStateManager.func_179131_c(FFFF)V",
            GLINT + "#after:invokestatic net/minecraft/client/renderer/GlStateManager.func_179131_c(FFFF)V@2");
    /** LayerArmorBase.renderEnchantedGlint, end. */
    public static final Site GLINT_END = CoremodSites.site("armour glint (end, 1.12.2)", new Class<?>[0], GLINT + "#tail");
    /** LayerArmorBase.renderArmorLayer, start. Values: entity, slot. */
    public static final Site ARMOR_PIECE = CoremodSites.site("armour piece drawn (1.12.2)", new Class<?>[] {LIVING, SLOT}, ARMOR_LAYER + "#after:aload 9");
    /** LayerArmorBase.renderArmorLayer, before the model is drawn. Values: the armour stack. */
    public static final Site ARMOR_PIECE_COLOR = CoremodSites.site("armour piece colour (1.12.2)", new Class<?>[] {ITEM_STACK}, ARMOR_LAYER + "#after:fload 8");

    // ------------------------------------------------------------------ item drawing

    private static final String RI = MC + "client/renderer/RenderItem.";
    private static final String MODEL_DESC = "Lnet/minecraft/client/renderer/block/model/IBakedModel;";
    private static final String TRANSFORM_DESC = "Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;";

    /** RenderItem.renderItem(stack, model), start (before the half block shift). Values: stack, model. */
    public static final Site ITEM_MODEL_DRAWN = CoremodSites.site("item model drawn (1.12.2)", new Class<?>[] {ITEM_STACK, BAKED},
            RI + "func_180454_a(Lnet/minecraft/item/ItemStack;" + MODEL_DESC + ")V#after:aload 1");
    /** RenderItem.renderItem(stack, model), right after the model's quads, in their matrix. Values: stack, model. */
    public static final Site ITEM_QUADS_DRAWN = CoremodSites.site("item quads drawn (1.12.2)", new Class<?>[] {ITEM_STACK, BAKED},
            RI + "func_180454_a(Lnet/minecraft/item/ItemStack;" + MODEL_DESC + ")V#after:invokespecial " + RI + "func_191961_a(" + MODEL_DESC
                    + "Lnet/minecraft/item/ItemStack;)V").returns(void.class);
    /** RenderItem.renderItem(stack, transform): true from a hook draws the item instead. Values: stack, holder (null), transform, left hand. */
    public static final Site ITEM_TAKEN_PLAIN = CoremodSites.site("item drawn by a hook (1.12.2)", new Class<?>[] {ITEM_STACK, LIVING, TRANSFORM, boolean.class},
            RI + "func_181564_a(Lnet/minecraft/item/ItemStack;" + TRANSFORM_DESC + ")V#const:0").returns(boolean.class);
    /** RenderItem.renderItem(stack, holder, transform, leftHanded): true from a hook draws the item instead. Values as {@link #ITEM_TAKEN_PLAIN}. */
    public static final Site ITEM_TAKEN_HELD = CoremodSites.site("held item drawn by a hook (1.12.2)", new Class<?>[] {ITEM_STACK, LIVING, TRANSFORM, boolean.class},
            RI + "func_184392_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EntityLivingBase;" + TRANSFORM_DESC + "Z)V#after:aload 1").returns(boolean.class);
    /** RenderItem.renderItemModelIntoGUI: true from a hook draws the item instead. Values: stack, holder (null), GUI, false. */
    public static final Site ITEM_TAKEN_GUI = CoremodSites.site("GUI item drawn by a hook (1.12.2)", new Class<?>[] {ITEM_STACK, LIVING, TRANSFORM, boolean.class},
            RI + "func_191962_a(Lnet/minecraft/item/ItemStack;II" + MODEL_DESC + ")V#const:0").returns(boolean.class);
    /** RenderItem.renderModel(model, stack): true from a hook draws the model's quads instead. Values: stack, holder (null), GUI, true. */
    public static final Site ITEM_TAKEN_MODEL = CoremodSites.site("item quads drawn by a hook (1.12.2)", new Class<?>[] {ITEM_STACK, LIVING, TRANSFORM, boolean.class},
            RI + "func_191961_a(" + MODEL_DESC + "Lnet/minecraft/item/ItemStack;)V#const:1").returns(boolean.class);
    /** RenderItem.renderItemModelIntoGUI, start. Values: stack, x, y, model. */
    public static final Site GUI_ITEM_MODEL = CoremodSites.site("GUI item model (start, 1.12.2)", new Class<?>[] {ITEM_STACK, int.class, int.class, BAKED},
            RI + "func_191962_a(Lnet/minecraft/item/ItemStack;II" + MODEL_DESC + ")V#head");
    /** RenderItem.renderItemModel, start. Values: stack, model, transform, left hand. */
    public static final Site ITEM_DISPLAY_MODEL = CoremodSites.site("item model under a display transform (1.12.2)",
            new Class<?>[] {ITEM_STACK, BAKED, TRANSFORM, boolean.class},
            RI + "func_184394_a(Lnet/minecraft/item/ItemStack;" + MODEL_DESC + TRANSFORM_DESC + "Z)V#after:aload 1");
    /** RenderItem.renderItemAndEffectIntoGUI, start. Values: holder, stack, x, y. */
    public static final Site GUI_ITEM = CoremodSites.site("GUI item with effect (start, 1.12.2)", new Class<?>[] {LIVING, ITEM_STACK, int.class, int.class},
            RI + "func_184391_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;II)V#after:aload 2");
    /** RenderItem.renderItemOverlayIntoGUI, start. Values: font, stack, x, y, count text. */
    public static final Site SLOT_OVERLAY = CoremodSites.site("slot overlay (start, 1.12.2)", new Class<?>[] {FONT, ITEM_STACK, int.class, int.class, String.class},
            RI + "func_180453_a(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V#after:aload 2");
    /**
     * RenderItem.renderItemOverlayIntoGUI, after the durability bar (its closing GlStateManager.enableDepth; the cooldown shade follows): hooks draw
     * more bars over the slot. Values: font, stack, x, y.
     */
    public static final Site SLOT_AFTER_BAR = CoremodSites.site("slot overlay after the durability bar (1.12.2)", new Class<?>[] {FONT, ITEM_STACK, int.class, int.class},
            RI + "func_180453_a(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V#after:invokestatic "
                    + "net/minecraft/client/renderer/GlStateManager.func_179126_j()V");
    /** RenderItem.renderItemOverlayIntoGUI, the stack count text: a hook draws it instead. Values: font, text, x, y, colour. */
    public static final Site SLOT_COUNT_TEXT = CoremodSites.site("slot count text (1.12.2)", new Class<?>[] {FONT, String.class, float.class, float.class, int.class},
            RI + "func_180453_a(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V#replace:func_175063_a(Ljava/lang/String;FFI)I")
            .returns(int.class);

    // ------------------------------------------------------------------ block meshing

    private static final String RENDER_BLOCK = MC + "client/renderer/BlockRendererDispatcher.func_175018_a(Lnet/minecraft/block/state/IBlockState;"
            + "Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/BufferBuilder;)Z";

    /** BlockRendererDispatcher.renderBlock, start: 0 or 1 from a hook is the result, 2 goes on. Values: dispatcher, state, position, world, buffer. */
    public static final Site BLOCK_MESH_REDIRECT = CoremodSites.site("block meshed (redirect, 1.12.2)",
            new Class<?>[] {BLOCK_DISPATCHER, STATE, BLOCK_POS, BLOCK_ACCESS, BUFFER}, RENDER_BLOCK + "#after:aload 1").returns(int.class);
    /** BlockRendererDispatcher.renderBlock, start: true from a hook means it meshed the block. Values as {@link #BLOCK_MESH_REDIRECT}. */
    public static final Site BLOCK_MESH_SPECIAL = CoremodSites.site("block meshed by a hook (1.12.2)",
            new Class<?>[] {BLOCK_DISPATCHER, STATE, BLOCK_POS, BLOCK_ACCESS, BUFFER}, RENDER_BLOCK + "#after:aload 1").returns(boolean.class);
    /** BlockRendererDispatcher.renderBlock, end of the model branch. Values: model renderer, world, model, state, position, buffer. */
    public static final Site BLOCK_MESH_MODEL = CoremodSites.site("block model meshed (end, 1.12.2)",
            new Class<?>[] {BLOCK_MODEL_RENDERER, BLOCK_ACCESS, BAKED, STATE, BLOCK_POS, BUFFER}, RENDER_BLOCK + "#tail");

    // ------------------------------------------------------------------ player renderer

    private static final String RP = MC + "client/renderer/entity/RenderPlayer.";
    private static final String ARM_POSED = "#after:invokevirtual net/minecraft/client/model/ModelPlayer.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V";
    private static final String LEFT_ARM = RP + "func_177139_c(Lnet/minecraft/client/entity/AbstractClientPlayer;)V";
    private static final String RIGHT_ARM = RP + "func_177138_b(Lnet/minecraft/client/entity/AbstractClientPlayer;)V";

    /** RenderPlayer.renderLeftArm, after the model is posed. Values: renderer, player, side. */
    public static final Site LEFT_ARM_POSED = CoremodSites.site("first person left arm posed (1.12.2)", new Class<?>[] {RENDER_PLAYER, CLIENT_PLAYER, HAND_SIDE},
            LEFT_ARM + ARM_POSED);
    /** RenderPlayer.renderLeftArm, end. Values as {@link #LEFT_ARM_POSED}. */
    public static final Site LEFT_ARM_DRAWN = CoremodSites.site("first person left arm drawn (1.12.2)", new Class<?>[] {RENDER_PLAYER, CLIENT_PLAYER, HAND_SIDE},
            LEFT_ARM + "#tail");
    /** RenderPlayer.renderRightArm, after the model is posed. Values as {@link #LEFT_ARM_POSED}. */
    public static final Site RIGHT_ARM_POSED = CoremodSites.site("first person right arm posed (1.12.2)", new Class<?>[] {RENDER_PLAYER, CLIENT_PLAYER, HAND_SIDE},
            RIGHT_ARM + ARM_POSED);
    /** RenderPlayer.renderRightArm, end. Values as {@link #LEFT_ARM_POSED}. */
    public static final Site RIGHT_ARM_DRAWN = CoremodSites.site("first person right arm drawn (1.12.2)", new Class<?>[] {RENDER_PLAYER, CLIENT_PLAYER, HAND_SIDE},
            RIGHT_ARM + "#tail");
    /** RenderPlayer's constructor, after the model is made: the hook answers the model to use. Values: renderer, model, small arms. */
    public static final Site PLAYER_MODEL = CoremodSites.site("player renderer model (1.12.2)", new Class<?>[] {RENDER_PLAYER, MODEL_BIPED, boolean.class},
            RP + "<init>(Lnet/minecraft/client/renderer/entity/RenderManager;Z)V#after:pop").returns(MODEL_BIPED);
    /** RenderPlayer's constructor, end: the hooks add layers. Values: renderer. */
    public static final Site PLAYER_LAYERS = CoremodSites.site("player renderer layers (1.12.2)", new Class<?>[] {RENDER_PLAYER},
            RP + "<init>(Lnet/minecraft/client/renderer/entity/RenderManager;Z)V#tail");
    /** RenderPlayer.applyRotations, the arc cosine of the elytra roll: the hook answers it. Values: the cosine. */
    public static final Site PLAYER_ROLL_ACOS = CoremodSites.site("player elytra roll (1.12.2)", new Class<?>[] {double.class},
            RP + "func_77043_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V#replace:acos(D)D").returns(double.class).plain();

    // ------------------------------------------------------------------ item entities

    private static final String REI = MC + "client/renderer/entity/RenderEntityItem.";
    private static final String ITEM_ENTITY_RENDER = REI + "func_76986_a(Lnet/minecraft/entity/item/EntityItem;DDDFF)V";

    /** RenderEntityItem.doRender, start: true from a hook drew the item entity. Values: renderer, entity, x, y, z, yaw, partial tick. */
    public static final Site ITEM_ENTITY_TAKEN = CoremodSites.site("item entity drawn by a hook (1.12.2)",
            new Class<?>[] {RENDER_ENTITY_ITEM, ENTITY, double.class, double.class, double.class, float.class, float.class},
            ITEM_ENTITY_RENDER + "#after:aload 1").returns(boolean.class);
    /** RenderEntityItem.doRender, the starting depth offset of a flat stack's copies: the hook answers it. Values: entity. */
    public static final Site ITEM_ENTITY_SPREAD_START = CoremodSites.site("item entity copy spacing (start, 1.12.2)", new Class<?>[] {ENTITY_ITEM},
            ITEM_ENTITY_RENDER + "#const:-0.09375").returns(float.class);
    /** RenderEntityItem.doRender, the depth step between a flat stack's copies: the hook answers it. Values: entity. */
    public static final Site ITEM_ENTITY_SPREAD = CoremodSites.site("item entity copy spacing (1.12.2)", new Class<?>[] {ENTITY_ITEM},
            ITEM_ENTITY_RENDER + "#const:0.09375").returns(float.class);
    /** RenderEntityItem.getModelCount, the stack size it counts: the hook answers it. Values: stack. */
    public static final Site ITEM_ENTITY_COUNT = CoremodSites.site("item entity copy count (1.12.2)", new Class<?>[] {ITEM_STACK},
            CoremodSites.withSwapped(REI + "func_177078_a(Lnet/minecraft/item/ItemStack;)I#replace:func_190916_E()I")).returns(int.class);

    // ------------------------------------------------------------------ living renderer

    private static final String RLB = MC + "client/renderer/entity/RenderLivingBase.";
    private static final String ROTATIONS = RLB + "func_77043_a(Lnet/minecraft/entity/EntityLivingBase;FFF)V";

    /** RenderLivingBase.applyRotations, start. Values: renderer, entity, partial tick. */
    public static final Site ROTATIONS_START = CoremodSites.site("living model rotations (start, 1.12.2)", new Class<?>[] {RENDER_LIVING, LIVING, float.class},
            ROTATIONS + "#head", ROTATIONS + "#after:aload 1");
    /** RenderLivingBase.applyRotations, end. Values as {@link #ROTATIONS_START}. */
    public static final Site ROTATIONS_END = CoremodSites.site("living model rotations (end, 1.12.2)", new Class<?>[] {RENDER_LIVING, LIVING, float.class},
            ROTATIONS + "#tail");
    /** RenderLivingBase.prepareScale, before the renderer's own scale. Values: renderer, entity. */
    public static final Site PREPARE_SCALE = CoremodSites.site("living model scale (1.12.2)", new Class<?>[] {RENDER_LIVING, LIVING},
            RLB + "func_188322_c(Lnet/minecraft/entity/EntityLivingBase;F)F#after:aload 1");

    // ------------------------------------------------------------------ entity and tile entity dispatch

    private static final String RENDER_ENTITY = MC + "client/renderer/entity/RenderManager.func_188391_a(Lnet/minecraft/entity/Entity;DDDFFZ)V";

    /** RenderManager.renderEntity, start. Values: entity. */
    public static final Site ENTITY_DRAW = CoremodSites.site("entity drawn (1.12.2)", new Class<?>[] {ENTITY}, RENDER_ENTITY + "#head");
    /** RenderManager.renderEntity, after the renderer drew the entity. Values: renderer, x, y, z, entity, partial tick. */
    public static final Site ENTITY_DRAWN = CoremodSites.site("entity drawn (after the renderer, 1.12.2)",
            new Class<?>[] {RENDER, double.class, double.class, double.class, ENTITY, float.class},
            RENDER_ENTITY + "#after:invokevirtual net/minecraft/client/renderer/entity/Render.func_76986_a(Lnet/minecraft/entity/Entity;DDDFF)V");
    /** TileEntityRendererDispatcher.render(tile, partialTicks, destroyStage), start. Values: tile entity. */
    public static final Site TILE_DRAW = CoremodSites.site("tile entity drawn (1.12.2)", new Class<?>[] {TILE},
            MC + "client/renderer/tileentity/TileEntityRendererDispatcher.func_180546_a(Lnet/minecraft/tileentity/TileEntity;FI)V#after:aload 1");

    // ------------------------------------------------------------------ elytra, cape, screen background

    private static final String ELYTRA = MC + "client/renderer/entity/layers/LayerElytra.func_177141_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF)V";

    /** LayerElytra.doRenderLayer, start: true from a hook hides the elytra. Values: entity. */
    public static final Site ELYTRA_HIDDEN = CoremodSites.site("elytra hidden (1.12.2)", new Class<?>[] {LIVING}, ELYTRA + "#head-cancel").returns(boolean.class);
    /** LayerElytra.doRenderLayer, the chest stack: the hook answers the stack to draw an elytra for. Values: stack, entity. */
    public static final Site ELYTRA_STACK = CoremodSites.site("elytra stack (1.12.2)", new Class<?>[] {ITEM_STACK, LIVING},
            ELYTRA + "#after:invokevirtual net/minecraft/entity/EntityLivingBase.func_184582_a(Lnet/minecraft/inventory/EntityEquipmentSlot;)Lnet/minecraft/item/ItemStack;")
            .returns(ITEM_STACK);
    /** AbstractClientPlayer.getLocationCape, start: a hook's non-null answer is the cape. Values: player. */
    public static final Site CAPE = CoremodSites.site("player cape texture (1.12.2)", new Class<?>[] {CLIENT_PLAYER},
            MC + "client/entity/AbstractClientPlayer.func_110303_q()Lnet/minecraft/util/ResourceLocation;#after:aload 0").returns(RESOURCE);
    /** GuiScreen.drawWorldBackground, the gradient colours: the hook answers them (false: top, true: bottom). Values: which. */
    public static final Site SCREEN_BACKGROUND = CoremodSites.site("screen background colour (1.12.2)", new Class<?>[] {boolean.class},
            MC + "client/gui/GuiScreen.func_146270_b(I)V#const:-1072689136", MC + "client/gui/GuiScreen.func_146270_b(I)V#const:-1072689136@2").returns(int.class);

    /** Loads the class, so its sites are registered. */
    public static void touch() {
        BIPED_ANGLES.listed();
    }

    private static int failures;

    static void failed(String what, Throwable t) {
        if (failures++ < 5) LOG.warn("A coremod hook site failed ({})", what, t);
    }

    // ================================================================== shared helpers for the modern sites

    /** The legacy player renderer of a modern player's skin model (null before the legacy render manager exists). */
    public static RenderPlayer playerRenderer(AbstractClientPlayer player) {
        try {
            boolean slim = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
            return RenderManager.mcc$instance().getSkinMap().get(slim ? "slim" : "default");
        } catch (RuntimeException | LinkageError e) {
            failed("player renderer", e);
            return null;
        }
    }

    /** The legacy renderer standing for a modern entity's renderer (the player renderers for players), or null. */
    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<?> livingRenderer(net.minecraft.world.entity.LivingEntity entity,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity view) {
        if (entity instanceof AbstractClientPlayer player) return playerRenderer(player);
        try {
            Object r = RenderManager.mcc$instance().getEntityRenderObject(view);
            return r instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<?> living ? living : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static ModelRenderer[] legacyParts(ModelPlayer m) {
        return new ModelRenderer[] {m.bipedHead, m.bipedHeadwear, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg, m.bipedBodyWear,
                m.bipedRightArmwear, m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear};
    }

    private static ModelPart[] modernParts(PlayerModel<?> m) {
        return new ModelPart[] {m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, m.jacket, m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants};
    }

    /** Index of the layer part that follows a base part (hat, jacket, sleeves, trousers), or -1. */
    private static final int[] WEAR_OF = {1, -1, 7, 8, 9, 10, 11, -1, -1, -1, -1, -1};

    /** Copies the modern model's placement and flags to the legacy one (the same as the legacy player layers do). */
    private static void poseLegacy(PlayerModel<?> modern, ModelPlayer legacy) {
        ModelPart[] from = modernParts(modern);
        ModelRenderer[] to = legacyParts(legacy);
        for (int i = 0; i < from.length; i++) {
            if (from[i] == null || to[i] == null) continue;
            to[i].rotationPointX = from[i].x;
            to[i].rotationPointY = from[i].y;
            to[i].rotationPointZ = from[i].z;
            to[i].rotateAngleX = from[i].xRot;
            to[i].rotateAngleY = from[i].yRot;
            to[i].rotateAngleZ = from[i].zRot;
        }
        legacy.isSneak = modern.crouching;
        legacy.isChild = modern.young;
        legacy.isRiding = modern.riding;
        legacy.swingProgress = modern.attackTime;
        legacy.leftArmPose = ClientEvents1122.legacyPose(modern.leftArmPose);
        legacy.rightArmPose = ClientEvents1122.legacyPose(modern.rightArmPose);
    }

    private static float[] snapshot(ModelRenderer[] parts) {
        float[] s = new float[parts.length * 6];
        for (int i = 0; i < parts.length; i++) {
            ModelRenderer p = parts[i];
            if (p == null) continue;
            s[i * 6] = p.rotationPointX;
            s[i * 6 + 1] = p.rotationPointY;
            s[i * 6 + 2] = p.rotationPointZ;
            s[i * 6 + 3] = p.rotateAngleX;
            s[i * 6 + 4] = p.rotateAngleY;
            s[i * 6 + 5] = p.rotateAngleZ;
        }
        return s;
    }

    private static boolean moved(ModelRenderer p, float[] s, int i) {
        return Math.abs(p.rotationPointX - s[i * 6]) > 1.0E-4F || Math.abs(p.rotationPointY - s[i * 6 + 1]) > 1.0E-4F
                || Math.abs(p.rotationPointZ - s[i * 6 + 2]) > 1.0E-4F || Math.abs(p.rotateAngleX - s[i * 6 + 3]) > 1.0E-4F
                || Math.abs(p.rotateAngleY - s[i * 6 + 4]) > 1.0E-4F || Math.abs(p.rotateAngleZ - s[i * 6 + 5]) > 1.0E-4F;
    }

    /**
     * Copies the legacy parts the hooks moved back to the modern model; a moved base part takes its layer part (hat, jacket, sleeve, trouser leg) with it
     * unless a hook moved that one itself, as vanilla's ModelPlayer copied the angles after the biped pose.
     */
    private static void writeBack(ModelRenderer[] legacy, float[] before, ModelPart[] modern) {
        boolean[] done = new boolean[legacy.length];
        for (int i = 0; i < legacy.length; i++) {
            ModelRenderer p = legacy[i];
            if (p == null || modern[i] == null || !moved(p, before, i)) continue;
            modern[i].x = p.rotationPointX;
            modern[i].y = p.rotationPointY;
            modern[i].z = p.rotationPointZ;
            modern[i].xRot = p.rotateAngleX;
            modern[i].yRot = p.rotateAngleY;
            modern[i].zRot = p.rotateAngleZ;
            org.kylebeep.legacyconnector.client.PoseLeftovers.wrote(modern[i]);
            done[i] = true;
        }
        for (int i = 0; i < WEAR_OF.length; i++) {
            int wear = WEAR_OF[i];
            if (wear >= 0 && done[i] && !done[wear] && modern[wear] != null) modern[wear].copyFrom(modern[i]);
        }
    }

    // ================================================================== modern sites: the player model

    private static boolean posing;
    private static float lastSwing, lastAmount, lastAge, lastYaw, lastPitch;

    /**
     * After the modern player model was posed (LivingEntityRenderer.render): the biped pose hooks run on the legacy player model posed like it, and the
     * parts they moved are copied back, so the real player shows the poses 1.12.2 coremods add.
     */
    public static void playerPosed(PlayerModel<?> modern, AbstractClientPlayer player, float swing, float amount, float age, float yaw, float pitch) {
        // a hook that computes the old walking swing again does not know gliding: it gets the amount 1.21.1 damped the swing with
        amount = org.kylebeep.legacyconnector.v1_7_10.client.LegacyPlayerPose.swing(amount, player.getFallFlyingTicks(), (float) player.getDeltaMovement().lengthSqr());
        lastSwing = swing;
        lastAmount = amount;
        lastAge = age;
        lastYaw = yaw;
        lastPitch = pitch;
        boolean points = BIPED_POINTS.listed() && BIPED_POINTS.active();
        boolean angles = BIPED_ANGLES.listed() && BIPED_ANGLES.active();
        if ((!points && !angles && !ANGLES_SWAPPED) || posing) return;
        posing = true;
        try {
            RenderPlayer renderer = playerRenderer(player);
            if (renderer == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) return;
            ModelPlayer legacy = renderer.getMainModel();
            poseLegacy(modern, legacy);
            ModelRenderer[] parts = legacyParts(legacy);
            float[] before = snapshot(parts);
            if (points) BIPED_POINTS.fire(legacy, view);
            if (angles) BIPED_ANGLES.fire(legacy, view, swing, amount, age, yaw, pitch, 0.0625F);
            if (ANGLES_SWAPPED) {
                posedModel = legacy;
                try {
                    legacy.setRotationAngles(swing, amount, age, yaw, pitch, 0.0625F, view);
                } finally {
                    posedModel = null;
                }
            }
            writeBack(parts, before, modernParts(modern));
        } catch (RuntimeException | LinkageError e) {
            failed("player model pose", e);
        } finally {
            posing = false;
        }
    }

    // a coremod that replaced the model's own methods (Render Player API's ModelPlayer): its dispatch runs around the modern pose and the modern draw

    private static final java.util.Set<String> SWAPPED_BIPED = swappedModelMethods();
    /** A coremod swapped {@code setRotationAngles} or {@code render} of the player's model in place (loader {@code CoremodInPlaceSwaps}). */
    public static final boolean ANGLES_SWAPPED = SWAPPED_BIPED.contains("setRotationAngles/7");
    public static final boolean RENDER_SWAPPED = SWAPPED_BIPED.contains("render/7");

    private static java.util.Set<String> swappedModelMethods() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String model : new String[] {"ModelPlayer", "ModelBiped"}) out.addAll(org.kylebeep.legacyconnector.core.swap.ClassSwaps.inPlace("1.12.2", MC + "client/model/" + model));
        return out;
    }

    /** The legacy model whose own pose is the modern one, while a dispatch runs. */
    private static Object posedModel;
    /** The legacy model whose own drawing is the modern body, while a dispatch runs, and that drawing (once). */
    private static Object drawnModel;
    private static Runnable modernBody;
    private static PlayerModel<?> modernModel;

    /** {@code ModelBiped.setRotationAngles}: the model was posed like the modern one, its own animation must not run over it. */
    public static boolean keepsModernPose(Object model) {
        return posedModel != null && posedModel == model;
    }

    public static boolean standsForModernBody(Object model) {
        return drawnModel != null && drawnModel == model;
    }

    /** {@code ModelBiped.render}: draws the modern body in its place, at the GL position the coremod's code left, with the head angles it passed on. */
    public static boolean drawsModernBody(Object model, float yaw, float pitch) {
        if (!standsForModernBody(model)) return false;
        Runnable body = modernBody;
        if (body == null) return true;
        modernBody = null;
        if (yaw != lastYaw || pitch != lastPitch) {
            modernModel.head.yRot += (yaw - lastYaw) * ((float) Math.PI / 180F);
            modernModel.head.xRot += (pitch - lastPitch) * ((float) Math.PI / 180F);
            modernModel.hat.copyFrom(modernModel.head);
        }
        body.run();
        return true;
    }

    /**
     * The modern player's body is drawn: with the model's {@code render} swapped by a coremod, through the legacy model's {@code render}, so what the coremod's
     * mods do there (move and turn the body, draw beside it, leave it out) happens around {@code body}. A move stays for the layers, as it did in 1.12.2.
     */
    public static void playerBody(PlayerModel<?> modern, AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Runnable body) {
        RenderPlayer renderer = drawnModel != null ? null : playerRenderer(player);
        if (renderer == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) {
            body.run();
            return;
        }
        ModelPlayer legacy = renderer.getMainModel();
        boolean failed = false;
        RenderContext.beginWorld(pose, buffers, light, overlay);
        try {
            RenderContext.bindTexture(player.getSkin().texture()); // renderModel bound the skin before drawing
            drawnModel = legacy;
            modernBody = body;
            modernModel = modern;
            legacy.render(view, lastSwing, lastAmount, lastAge, lastYaw, lastPitch, 0.0625F);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("player model render", e);
            failed = modernBody != null;
        } finally {
            drawnModel = null;
            modernBody = null;
            modernModel = null;
            RenderContext.end();
        }
        if (failed) body.run();
    }

    /** After the modern player model was drawn: the biped render hooks, in the model's space. */
    public static void playerModelDrawn(AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!BIPED_RENDER.active()) return;
        RenderPlayer renderer = playerRenderer(player);
        if (renderer == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) return;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            BIPED_RENDER.fire(renderer.getMainModel(), view, lastSwing, lastAmount, lastAge, lastYaw, lastPitch, 0.0625F);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("player model drawn", e);
        } finally {
            RenderContext.end();
        }
    }

    // ================================================================== modern sites: living rotations and scale

    /** LivingEntityRenderer.setupRotations, start or end ({@code end}): the rotation hooks turn the model with GL calls on the render pose. */
    public static void rotations(net.minecraft.world.entity.LivingEntity entity, PoseStack pose, float partialTick, boolean end) {
        Site site = end ? ROTATIONS_END : ROTATIONS_START;
        if (!site.active()) return;
        var view = EntityBridge1122.wrap(entity);
        if (!(view instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return;
        var renderer = livingRenderer(entity, view);
        RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(),
                net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        try {
            site.fire(renderer, living, partialTick);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("living model rotations", e);
        } finally {
            RenderContext.end();
        }
    }

    /** LivingEntityRenderer.render, before the renderer's own scale: the scale hooks change the render pose with GL calls. */
    public static void prepareScale(net.minecraft.world.entity.LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!PREPARE_SCALE.active()) return;
        var view = EntityBridge1122.wrap(entity);
        if (!(view instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return;
        var renderer = livingRenderer(entity, view);
        if (renderer == null) return;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            PREPARE_SCALE.fire(renderer, living);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("living model scale", e);
        } finally {
            RenderContext.end();
        }
    }

    /** PlayerRenderer.setupRotations, the arc cosine of the elytra roll. */
    public static double rollAcos(double cosine) {
        if (!PLAYER_ROLL_ACOS.active()) return Math.acos(cosine);
        try {
            Object[] answer = PLAYER_ROLL_ACOS.answer(cosine);
            return answer != null && answer[0] instanceof Double d ? d : Math.acos(cosine);
        } catch (RuntimeException | LinkageError e) {
            failed("player elytra roll", e);
            return Math.acos(cosine);
        }
    }

    // ================================================================== modern sites: first person arms

    /**
     * PlayerRenderer.renderHand, after the modern model was posed for the arm: the legacy model is posed for the arm as RenderPlayer.renderArm did (the
     * biped hooks run there), then the arm hooks; arm and sleeve angles they changed reach the modern parts.
     */
    public static void armPosed(PlayerModel<?> modern, AbstractClientPlayer player, boolean right) {
        Site site = right ? RIGHT_ARM_POSED : LEFT_ARM_POSED;
        if (!site.active()) return;
        RenderPlayer renderer = playerRenderer(player);
        if (renderer == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) return;
        try {
            ModelPlayer legacy = renderer.getMainModel();
            legacy.swingProgress = 0.0F;
            legacy.isSneak = false;
            legacy.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, view);
            ModelRenderer[] parts = legacyParts(legacy);
            poseLegacy(modern, legacy);
            legacy.swingProgress = 0.0F;
            legacy.isSneak = false;
            float[] before = snapshot(parts);
            site.fire(renderer, view, right ? legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT : legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT);
            writeBack(parts, before, modernParts(modern));
        } catch (RuntimeException | LinkageError e) {
            failed("first person arm posed", e);
        }
    }

    /** PlayerRenderer.renderRightHand / renderLeftHand, after vanilla drew the arm: the arm hooks draw in the arm's space with the skin bound. */
    public static void armDrawn(AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light, boolean right) {
        Site site = right ? RIGHT_ARM_DRAWN : LEFT_ARM_DRAWN;
        if (!site.active()) return;
        RenderPlayer renderer = playerRenderer(player);
        if (renderer == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) return;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        RenderContext.bindTexture(player.getSkin().texture()); // renderArm bound the skin before drawing
        try {
            site.fire(renderer, view, right ? legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT : legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("first person arm drawn", e);
        } finally {
            RenderContext.end();
        }
    }

    // ================================================================== modern sites: elytra and cape

    /** ElytraLayer.render, start: whether a hook hides the elytra of this entity. */
    public static boolean elytraHidden(net.minecraft.world.entity.LivingEntity entity) {
        if (!ELYTRA_HIDDEN.active()) return false;
        try {
            return EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && ELYTRA_HIDDEN.cancels(living);
        } catch (RuntimeException | LinkageError e) {
            failed("elytra hidden", e);
            return false;
        }
    }

    /** ElytraLayer.render, the chest stack: the stack a hook answers instead (the same stack when no hook changed it). */
    public static net.minecraft.world.item.ItemStack elytraStack(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.item.ItemStack stack) {
        if (!ELYTRA_STACK.active()) return stack;
        try {
            if (!(EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return stack;
            var view = Stacks1122.view(stack);
            Object r = ELYTRA_STACK.modify(0, view, living);
            if (r == view || !(r instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack changed)) return stack;
            return Stacks1122.toModernLive(changed);
        } catch (RuntimeException | LinkageError e) {
            failed("elytra stack", e);
            return stack;
        }
    }

    private static boolean capeAsking;

    /** AbstractClientPlayer.getSkin: the skin with the cape a hook answers (the same skin when none does). */
    public static net.minecraft.client.resources.PlayerSkin cape(AbstractClientPlayer player, net.minecraft.client.resources.PlayerSkin skin) {
        if (skin == null || capeAsking || !CAPE.active()) return skin;
        capeAsking = true;
        try {
            if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer view)) return skin;
            Object[] answer = CAPE.answer(view);
            if (answer == null || !(answer[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl)) return skin;
            var texture = rl.mcc$modern();
            if (texture.equals(skin.capeTexture())) return skin;
            return new net.minecraft.client.resources.PlayerSkin(skin.texture(), skin.textureUrl(), texture, skin.elytraTexture(), skin.model(), skin.secure());
        } catch (RuntimeException | LinkageError e) {
            failed("player cape", e);
            return skin;
        } finally {
            capeAsking = false;
        }
    }

    // ================================================================== modern sites: items

    /** The stacks ItemRenderer.renderStatic is drawing with their holders (innermost last): which hook place a draw stands for. */
    private static final java.util.ArrayDeque<Object[]> STATIC_DRAWS = new java.util.ArrayDeque<>();

    /** ItemRenderer.renderStatic (and the shim's renderStatic), start. */
    public static void staticDrawStart(net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.item.ItemStack stack) {
        if (STATIC_DRAWS.size() > 64) STATIC_DRAWS.clear(); // a draw that threw left its entry
        STATIC_DRAWS.addLast(new Object[] {stack, holder});
    }

    /** ItemRenderer.renderStatic (and the shim's renderStatic), end. */
    public static void staticDrawEnd() {
        STATIC_DRAWS.pollLast();
    }

    /** Set while a legacy RenderItem.renderItemIntoGUI draws through the GUI (no effect hooks then, as in 1.12.2). */
    public static boolean plainGuiItem;

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel legacyModel(net.minecraft.client.resources.model.BakedModel model) {
        return model == null ? null : Models1122.legacy(model);
    }

    /**
     * ItemRenderer.render, start: true when a hook drew the item instead. In 1.12.2 the held-item, transform and GUI draws asked the hooks before the
     * display transform; the model draw (no transform) did not; the display-model hook ran for the transform draws.
     */
    public static boolean itemDraw(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemDisplayContext context, boolean leftHand,
            net.minecraft.client.resources.model.BakedModel model, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (context == net.minecraft.world.item.ItemDisplayContext.NONE || stack.isEmpty()) return false;
        boolean gui = context == net.minecraft.world.item.ItemDisplayContext.GUI;
        Object[] top = STATIC_DRAWS.peekLast();
        boolean fromStatic = top != null && top[0] == stack;
        Site taken = gui ? ITEM_TAKEN_GUI : !fromStatic ? null : top[1] != null ? ITEM_TAKEN_HELD : ITEM_TAKEN_PLAIN;
        boolean display = !gui && fromStatic && ITEM_DISPLAY_MODEL.listed() && ITEM_DISPLAY_MODEL.active();
        boolean take = taken != null && taken.listed() && taken.active();
        if (!take && !display) return false;
        RenderContext.beginItem(pose, buffers, light, overlay);
        try {
            var view = Stacks1122.view(stack);
            var transform = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.mcc$of(context);
            if (take) {
                Object holder = gui || top == null || top[1] == null ? null : EntityBridge1122.wrap((net.minecraft.world.entity.Entity) top[1]);
                if (!(holder instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase)) holder = null;
                if (taken.cancels(view, holder, transform, gui ? false : leftHand)) return true;
            }
            if (display) ITEM_DISPLAY_MODEL.fire(view, legacyModel(model), transform, leftHand);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("item drawn", e);
        } finally {
            RenderContext.endItem();
        }
        return false;
    }

    /**
     * ItemRenderer.render, after the half block shift (1.12.2's renderItem(stack, model)): the model hooks, then whether a hook drew the quads instead
     * ({@code RenderItem.renderModel}).
     */
    public static boolean itemModelDraw(net.minecraft.world.item.ItemStack stack, net.minecraft.client.resources.model.BakedModel model, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        boolean drawn = ITEM_MODEL_DRAWN.listed() && ITEM_MODEL_DRAWN.active();
        boolean taken = ITEM_TAKEN_MODEL.listed() && ITEM_TAKEN_MODEL.active() && model != null && !model.isCustomRenderer();
        if ((!drawn && !taken) || stack.isEmpty()) return false;
        RenderContext.beginItem(pose, buffers, light, overlay);
        try {
            var view = Stacks1122.view(stack);
            if (drawn) ITEM_MODEL_DRAWN.fire(view, legacyModel(model));
            if (taken) return ITEM_TAKEN_MODEL.cancels(view, null, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.GUI, true);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("item model drawn", e);
        } finally {
            RenderContext.endItem();
        }
        return false;
    }

    /** ItemRenderer.render, after the quads of a model without a renderer of its own: {@link #ITEM_QUADS_DRAWN}. */
    public static void itemQuadsDrawn(net.minecraft.world.item.ItemStack stack, net.minecraft.client.resources.model.BakedModel model, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        if (!ITEM_QUADS_DRAWN.active() || model == null || model.isCustomRenderer()) return;
        RenderContext.beginItem(pose, buffers, light, overlay);
        try {
            ITEM_QUADS_DRAWN.fire(Stacks1122.view(stack), legacyModel(model));
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("item quads drawn", e);
        } finally {
            RenderContext.endItem();
        }
    }

    /** GuiGraphics.renderItem, start: the GUI item hooks (effect hooks only for 1.12.2's renderItemAndEffectIntoGUI). */
    public static void guiItem(net.minecraft.client.gui.GuiGraphics gui, net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.level.Level level,
            net.minecraft.world.item.ItemStack stack, int x, int y, int seed) {
        boolean effect = !plainGuiItem && GUI_ITEM.listed() && GUI_ITEM.active();
        boolean model = GUI_ITEM_MODEL.listed() && GUI_ITEM_MODEL.active();
        if ((!effect && !model) || stack.isEmpty()) return;
        RenderContext.beginGui(gui);
        try {
            var view = Stacks1122.view(stack);
            if (effect) {
                Object living = holder == null ? null : EntityBridge1122.wrap(holder);
                GUI_ITEM.fire(living instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase ? living : null, view, x, y);
            }
            if (model) {
                var baked = net.minecraft.client.Minecraft.getInstance().getItemRenderer().getModel(stack, level, holder, seed);
                GUI_ITEM_MODEL.fire(view, x, y, legacyModel(baked));
            }
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("GUI item", e);
        } finally {
            RenderContext.end();
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer legacyFont() {
        var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        return mc != null && mc.fontRenderer != null ? mc.fontRenderer : legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE;
    }

    /** GuiGraphics.renderItemDecorations, start: the slot overlay hooks. */
    public static void slotOverlay(net.minecraft.client.gui.GuiGraphics gui, net.minecraft.world.item.ItemStack stack, int x, int y, String text) {
        if (!SLOT_OVERLAY.active() || stack.isEmpty()) return;
        RenderContext.beginGui(gui);
        try {
            SLOT_OVERLAY.fire(legacyFont(), Stacks1122.view(stack), x, y, text);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("slot overlay", e);
        } finally {
            RenderContext.end();
        }
    }

    /** GuiGraphics.renderItemDecorations, after the durability bar and before the cooldown shade: the hooks draw their own bars. */
    public static void slotAfterBar(net.minecraft.client.gui.GuiGraphics gui, net.minecraft.world.item.ItemStack stack, int x, int y) {
        if (!SLOT_AFTER_BAR.active() || stack.isEmpty()) return;
        RenderContext.beginGui(gui);
        try {
            SLOT_AFTER_BAR.fire(legacyFont(), Stacks1122.view(stack), x, y);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("slot overlay after the durability bar", e);
        } finally {
            RenderContext.end();
        }
    }

    /** GuiGraphics.renderItemDecorations, the count text: the width a hook answered after drawing it itself, or null for vanilla's text. */
    public static Integer slotCountText(net.minecraft.client.gui.GuiGraphics gui, String text, int x, int y, int color) {
        if (!SLOT_COUNT_TEXT.active()) return null;
        RenderContext.beginGui(gui);
        try {
            Object[] answer = SLOT_COUNT_TEXT.answer(legacyFont(), text, (float) x, (float) y, color);
            return answer != null && answer[0] instanceof Integer width ? width : null;
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed("slot count text", e);
            return null;
        } finally {
            RenderContext.end();
        }
    }

    // ================================================================== modern sites: item entities

    private static net.minecraft.world.entity.item.ItemEntity drawnItemEntity;

    /** ItemEntityRenderer.render, start: true when a hook drew the item entity instead. Remembers the entity for the spacing hooks. */
    public static boolean itemEntityDraw(net.minecraft.world.entity.item.ItemEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light) {
        drawnItemEntity = entity;
        if (!ITEM_ENTITY_TAKEN.active()) return false;
        try {
            Object renderer = RenderManager.mcc$instance().getEntityClassRenderObject(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class);
            if (!(renderer instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderEntityItem)) return false;
            var view = EntityBridge1122.wrap(entity);
            if (view == null) return false;
            RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
            try {
                // the pose stands at the entity already: the legacy renderer's offset is zero
                return ITEM_ENTITY_TAKEN.cancels(renderer, view, 0.0D, 0.0D, 0.0D, yaw, partialTick);
            } catch (RuntimeException | LinkageError failure) {
                RenderContext.failed();
                throw failure;
            } finally {
                RenderContext.end();
            }
        } catch (RuntimeException | LinkageError e) {
            failed("item entity drawn", e);
            return false;
        }
    }

    /** ItemEntityRenderer.render, end. */
    public static void itemEntityDrawn() {
        drawnItemEntity = null;
    }

    /** ItemEntityRenderer.renderMultipleFromCount, the depth spacing of a flat stack's copies ({@code start}: the first offset). */
    public static float itemEntitySpread(float value, net.minecraft.world.item.ItemStack stack, boolean start) {
        Site site = start ? ITEM_ENTITY_SPREAD_START : ITEM_ENTITY_SPREAD;
        var entity = drawnItemEntity;
        if (entity == null || entity.getItem() != stack || !site.active()) return value;
        try {
            Object[] answer = site.answer(EntityBridge1122.wrap(entity));
            return answer != null && answer[0] instanceof Float f ? f : value;
        } catch (RuntimeException | LinkageError e) {
            failed("item entity spacing", e);
            return value;
        }
    }

    /** ItemEntityRenderer.renderMultipleFromCount, the stack size it counts copies from. */
    public static int itemEntityCount(net.minecraft.world.item.ItemStack stack, int count) {
        if (!ITEM_ENTITY_COUNT.active()) return count;
        try {
            Object[] answer = ITEM_ENTITY_COUNT.answer(Stacks1122.view(stack));
            return answer != null && answer[0] instanceof Integer n ? n : count;
        } catch (RuntimeException | LinkageError e) {
            failed("item entity count", e);
            return count;
        }
    }

    // ================================================================== modern sites: entity and tile entity dispatch

    /** The modern entity the legacy RenderManager.renderEntity announced (its draw reaches the modern dispatcher, which must not announce it again). */
    public static net.minecraft.world.entity.Entity announcedEntity;

    /** EntityRenderDispatcher.render, start. */
    public static void entityDraw(net.minecraft.world.entity.Entity entity) {
        if (entity == announcedEntity || !ENTITY_DRAW.active()) return;
        try {
            var view = EntityBridge1122.wrap(entity);
            if (view != null) ENTITY_DRAW.fire(view);
        } catch (RuntimeException | LinkageError e) {
            failed("entity drawn", e);
        }
    }

    /** BlockEntityRenderDispatcher.render, start: the hooks get the legacy tile entity (the hosted one, or a view of a modern one). */
    public static void tileDraw(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!TILE_DRAW.active()) return;
        try {
            Object tile = be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host ? host.legacy()
                    : be.getLevel() == null ? null
                    : org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(be.getLevel()), be);
            if (tile != null) TILE_DRAW.fire(tile);
        } catch (RuntimeException | LinkageError e) {
            failed("tile entity drawn", e);
        }
    }

    // ================================================================== modern sites: screen background

    /** Screen.renderTransparentBackground, a gradient colour ({@code bottom}: the second one). */
    public static int screenBackground(int value, boolean bottom) {
        if (!SCREEN_BACKGROUND.active()) return value;
        try {
            Object[] answer = SCREEN_BACKGROUND.answer(bottom);
            return answer != null && answer[0] instanceof Integer c ? c : value;
        } catch (RuntimeException | LinkageError e) {
            failed("screen background", e);
            return value;
        }
    }
}
