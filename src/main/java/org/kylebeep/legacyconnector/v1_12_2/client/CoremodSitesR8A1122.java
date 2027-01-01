package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Places of Minecraft 1.12.2's client rendering where coremods put hooks that needed a piece of the 1.21 game made first (round 8, part A): the item
 * glint colour (a tinted glint, {@link TintedGlint1122}), block cracks ({@code BlockRendererDispatcher.renderBlockDamage}, now a real shim method, and
 * 1.21's crack pass), the fluid branch of {@code BlockRendererDispatcher.renderBlock} (now in the shim), the camera transform of the world pass
 * (nausea and view bobbing hooks, at 1.21's view matrix), the crosshair pick ray and the third person camera offset. The shim methods call the sites for
 * legacy content (marked {@code coremod hook site (no-op unless listed)}); the mixins named {@code *Hook1122r8AMixin} call them for the game's own
 * drawing. Every site is keyed to the vanilla place and is a no-op while no hook is listed for it. Nothing here knows a mod.
 */
public final class CoremodSitesR8A1122 {
    private CoremodSitesR8A1122() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods");
    private static final String MC = "net/minecraft/";

    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> BLOCK_ACCESS = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class;
    private static final Class<?> BUFFER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder.class;
    private static final Class<?> SPRITE = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite.class;
    private static final Class<?> FLUID_RENDERER = legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockFluidRenderer.class;
    private static final Class<?> ENTITY_RENDERER = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.class;
    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;

    // ------------------------------------------------------------------ item glint colour

    private static final String EFFECT = MC + "client/renderer/RenderItem.func_191966_a(Lnet/minecraft/client/renderer/block/model/IBakedModel;)V";

    /** The colour 1.12.2's RenderItem.renderEffect drew the item glint in (both passes). */
    public static final int GLINT_DEFAULT = -8372020;

    /**
     * RenderItem.renderEffect, the glint colour of both passes: the hooks answer the colour (they know the stack from the item model hooks that ran
     * before). 1.21's item glint (ItemRenderer's foil buffers) and the shim's renderEffect draw a tinted glint in it. Values: the colour.
     */
    public static final Site GLINT_TINT = CoremodSites.site("item glint colour (1.12.2)", new Class<?>[] {int.class},
            EFFECT + "#const:-8372020", EFFECT + "#const:-8372020@2").returns(int.class).plain();

    // ------------------------------------------------------------------ block cracks and fluid meshing

    private static final String BRD = MC + "client/renderer/BlockRendererDispatcher.";
    private static final String RENDER_BLOCK = BRD + "func_175018_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/BufferBuilder;)Z";

    /** BlockRendererDispatcher.renderBlockDamage, start: true from a hook means it drew (or hides) the cracks. Values: state, position, stage sprite, world. */
    public static final Site BLOCK_DAMAGE = CoremodSites.site("block cracks drawn by a hook (1.12.2)", new Class<?>[] {STATE, BLOCK_POS, SPRITE, BLOCK_ACCESS},
            BRD + "func_175020_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;Lnet/minecraft/world/IBlockAccess;)V#head-cancel").returns(boolean.class);
    /**
     * BlockRendererDispatcher.renderBlock, end of the fluid branch (its second return; the exact key, the model branch's end is
     * {@code CoremodSitesRender1122.BLOCK_MESH_MODEL}). Values: fluid renderer, world, state, position, buffer.
     */
    public static final Site FLUID_MESHED = CoremodSites.site("block fluid meshed (end, 1.12.2)", new Class<?>[] {FLUID_RENDERER, BLOCK_ACCESS, STATE, BLOCK_POS, BUFFER},
            "=" + RENDER_BLOCK + "#tail@2");

    // ------------------------------------------------------------------ camera

    private static final String ER = MC + "client/renderer/EntityRenderer.";

    /**
     * EntityRenderer.renderWorldPass, after the camera transform: the hooks turn the view with GL calls (nausea wobble, extra view bobbing). 1.21 builds
     * that transform into the view matrix GameRenderer.renderLevel multiplies into the projection (where its own hurt and bob tilts and the nausea
     * warp go), so the hooks change that matrix. Values: the world renderer, the partial tick.
     */
    public static final Site NAUSEA = CoremodSites.site("world pass camera transform (1.12.2)", new Class<?>[] {ENTITY_RENDERER, float.class},
            ER + "func_175068_a(IFJ)V#after:aload 0");
    /**
     * EntityRenderer.orientCamera, last thing: the hooks turn the finished camera with GL calls (a view rolled with the player's own gravity). Applied
     * to the same 1.21 view matrix as {@link #NAUSEA}, before it. Values: the partial tick.
     */
    public static final Site CAMERA_END = CoremodSites.site("camera orientation (end, 1.12.2)", new Class<?>[] {float.class}, ER + "func_78467_g(F)V#tail");
    /**
     * EntityRenderer.getMouseOver, the end of the entity pick ray (Vec3d.addVector): the hook answers the ray's start and end (a Map.Entry) for the
     * entity search. Values: the reach.
     */
    public static final Site PICK_RAY = CoremodSites.site("crosshair entity pick ray (1.12.2)", new Class<?>[] {double.class},
            ER + "func_78473_a(F)V#replace:func_72441_c(DDD)Lnet/minecraft/util/math/Vec3d;").returns(java.util.Map.Entry.class).plain();
    /**
     * EntityRenderer.orientCamera, the third person pull-back (GlStateManager.translate(0, 0, -distance)): the hook moves the camera itself with GL
     * translations. Values: x, y, z of the translation, the view yaw, the view pitch (+180 seen from the front).
     */
    public static final Site CAMERA_TRANSLATE = CoremodSites.site("third person camera offset (1.12.2)",
            new Class<?>[] {float.class, float.class, float.class, float.class, float.class}, ER + "func_78467_g(F)V#replace:func_179109_b(FFF)V").plain();

    /**
     * EntityRenderer.orientCamera, the eye height the camera stands at (entity.getEyeHeight()): the hooks answer it. 1.21's Camera.tick moves its eye
     * height toward the entity's, which is where the answer goes. Values: the entity, the eye height.
     */
    public static final Site CAMERA_EYE_HEIGHT = CoremodSites.site("camera eye height (1.12.2)", new Class<?>[] {ENTITY, float.class},
            ER + "func_78467_g(F)V#replace:func_70047_e()F").returns(float.class).plain();

    /** {@link #CAMERA_EYE_HEIGHT}: the hooks' answer, or the entity's eye height. */
    public static float cameraEyeHeight(net.minecraft.world.entity.Entity entity, float height) {
        if (!CAMERA_EYE_HEIGHT.active()) return height;
        try {
            Object legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity);
            return legacy != null && CAMERA_EYE_HEIGHT.modify(1, legacy, height) instanceof Float f && Float.isFinite(f) ? f : height;
        } catch (RuntimeException | LinkageError e) {
            failed("camera eye height", e);
            return height;
        }
    }

    /**
     * ItemRenderer.renderItemInFirstPerson, the empty hand test (1.12 drew an empty hand only for the main hand): the hooks answer whether the arm is
     * drawn. 1.21: ItemInHandRenderer.renderArmWithItem, the same test. Values: whether it is the main hand, the main hand's stack.
     */
    public static final Site EMPTY_HAND = CoremodSites.site("first person empty hand drawn (1.12.2)", new Class<?>[] {boolean.class, ITEM_STACK},
            MC + "client/renderer/ItemRenderer.func_187457_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFLnet/minecraft/util/EnumHand;FLnet/minecraft/item/ItemStack;F)V"
                    + "#after:iload 8").returns(boolean.class);

    /** {@link #EMPTY_HAND}: the hooks' answer, or vanilla's (main hand only). */
    public static boolean emptyHandDrawn(boolean mainHand, net.minecraft.world.item.ItemStack mainStack) {
        if (!EMPTY_HAND.active()) return mainHand;
        try {
            return EMPTY_HAND.modify(0, mainHand, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(mainStack)) instanceof Boolean b ? b : mainHand;
        } catch (RuntimeException | LinkageError e) {
            failed("first person empty hand", e);
            return mainHand;
        }
    }

    private static final String REEQUIP_METHOD =
            "net/minecraftforge/client/ForgeHooksClient.shouldCauseReequipAnimation(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;I)Z";

    /**
     * ForgeHooksClient.shouldCauseReequipAnimation, where a coremod answers in the method's place: whether a hand is lowered for a new stack. The other
     * half of {@link #EMPTY_HAND}: a coremod that has the empty off hand drawn keeps it lowered, out of the view, by answering true here (#928).
     * Values: the answer so far, the stack shown, the stack held, the slot (-1: the off hand).
     */
    public static final Site HAND_REEQUIP = CoremodSites.site("held item re-equip (1.12.2)",
            new Class<?>[] {boolean.class, ITEM_STACK, ITEM_STACK, int.class},
            REEQUIP_METHOD + "#replace:func_77973_b()Lnet/minecraft/item/Item;", REEQUIP_METHOD + "#head").returns(boolean.class);

    /**
     * {@link #HAND_REEQUIP}: the hooks' answer, or the game's. Asked for empty hands, vanilla's items and legacy items, which the hooks' own fallback
     * answers as 1.12.2 did; an item of a modern mod keeps the game's answer.
     */
    public static boolean reequips(net.minecraft.world.item.ItemStack shown, net.minecraft.world.item.ItemStack held, int slot, boolean answer) {
        if (!HAND_REEQUIP.active() || !oldGameKnows(shown) || !oldGameKnows(held)) return answer;
        try {
            return HAND_REEQUIP.modify(0, answer, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(shown),
                    org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(held), slot) instanceof Boolean b ? b : answer;
        } catch (RuntimeException | LinkageError e) {
            failed("held item re-equip", e);
            return answer;
        }
    }

    static boolean oldGameKnows(net.minecraft.world.item.ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof org.kylebeep.legacyconnector.util.HeldStackSwap.Hosted
                || "minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    /** GuiSleepMP.wakeFromSleep, last thing (the leave-bed request was sent): the hooks run. No values. */
    public static final Site SLEEP_CANCELLED = CoremodSites.site("leave bed button (1.12.2)", new Class<?>[0], MC + "client/gui/GuiSleepMP.func_146418_g()V#tail");

    /** InBedChatScreen.sendWakeUp, after the request: the leave-bed hooks. */
    public static void sleepCancelled() {
        if (!SLEEP_CANCELLED.active()) return;
        try {
            SLEEP_CANCELLED.fire();
        } catch (RuntimeException | LinkageError e) {
            failed("leave bed button", e);
        }
    }

    /** Loads the class, so its sites are registered. */
    public static void touch() {
        GLINT_TINT.listed();
    }

    /**
     * Mod bus wiring (client, while the mod is constructed: the game's buffer source is made later): the tinted glint types become fixed buffers and
     * their shader is loaded, only when a glint colour hook is listed.
     */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        if (!GLINT_TINT.listed()) return;
        modBus.addListener(TintedGlint1122::registerBuffers);
        modBus.addListener(TintedGlint1122::registerShader);
    }

    private static int failures;

    private static void failed(String what, Throwable t) {
        if (failures++ < 5) LOG.warn("A coremod hook site failed ({})", what, t);
    }

    // ================================================================== glint colour

    /** The glint colour the hooks answer for what is being drawn ({@link #GLINT_DEFAULT} without one). */
    public static int glintColor() {
        if (!GLINT_TINT.listed() || !GLINT_TINT.active()) return GLINT_DEFAULT;
        try {
            return GLINT_TINT.modify(0, GLINT_DEFAULT) instanceof Integer color ? color : GLINT_DEFAULT;
        } catch (RuntimeException | LinkageError e) {
            failed("item glint colour", e);
            return GLINT_DEFAULT;
        }
    }

    /** Whether a glint colour is 1.12.2's own (drawn as vanilla's glint: 1.21's texture has that colour baked in). */
    public static boolean vanillaGlint(int color) {
        return (color & 0xFFFFFF) == (GLINT_DEFAULT & 0xFFFFFF);
    }

    // ================================================================== block cracks

    /**
     * LevelRenderer's crack pass, before the block's cracks are drawn: true when a hook drew them itself or hides them. The hooks get the legacy state,
     * position, the stage's sprite and world, and a world context at the world origin (1.12.2's crack buffer was translated by the camera, so hooks write
     * absolute coordinates).
     */
    public static boolean blockDamageTaken(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.BlockAndTintGetter level, int stage, PoseStack pose) {
        if (!BLOCK_DAMAGE.active() || stage < 0 || stage > 9 || !(level instanceof net.minecraft.world.level.Level world)) return false;
        try {
            var legacyState = StatesBridge1122.toLegacy(state);
            if (legacyState == null) return false;
            var icons = legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal.mcc$get$destroyBlockIcons(
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal.mcc$instance());
            var sprite = icons == null || stage >= icons.length ? null : icons[stage];
            PoseStack origin = new PoseStack();
            origin.last().pose().set(pose.last().pose());
            origin.last().normal().set(pose.last().normal());
            origin.translate(-pos.getX(), -pos.getY(), -pos.getZ());
            RenderContext.beginWorld(origin, net.minecraft.client.Minecraft.getInstance().renderBuffers().crumblingBufferSource(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            try {
                return BLOCK_DAMAGE.cancels(legacyState, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), sprite, WorldBridge1122.wrap(world));
            } catch (RuntimeException | LinkageError failure) {
                RenderContext.failed();
                throw failure;
            } finally {
                RenderContext.end();
            }
        } catch (RuntimeException | LinkageError e) {
            failed("block cracks", e);
            return false;
        }
    }

    // ================================================================== camera

    /**
     * GameRenderer.renderLevel, the view transform (hurt tilt and view bobbing) before it joins the projection: the world pass hooks change it with GL
     * calls, as they changed 1.12.2's camera matrix. The world renderer's update count is the game renderer's tick count. Returns the changed transform,
     * or null when no hook ran.
     */
    public static Matrix4f worldPassTransform(Matrix4fc view, float partialTicks, int ticks) {
        if (!NAUSEA.active() && !CAMERA_END.active()) return null;
        try {
            var renderer = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.mcc$instance();
            renderer.rendererUpdateCount = ticks;
            PoseStack pose = new PoseStack();
            pose.last().pose().set(view);
            RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            try {
                if (CAMERA_END.active()) CAMERA_END.fire(partialTicks);
                if (NAUSEA.active()) NAUSEA.fire(renderer, partialTicks);
            } catch (RuntimeException | LinkageError failure) {
                RenderContext.failed();
                throw failure;
            } finally {
                RenderContext.end();
            }
            Matrix4f changed = new Matrix4f(pose.last().pose());
            return changed.isFinite() ? changed : null;
        } catch (RuntimeException | LinkageError e) {
            failed("world pass camera transform", e);
            return null;
        }
    }

    /** The start of the entity pick ray a hook answered with the end (GameRenderer.pick, render thread only), until the entity search takes it. */
    private static net.minecraft.world.phys.Vec3 pickStart;

    /** GameRenderer.pick, the end of the entity pick ray: the end a hook answers (remembering its start), or vanilla's. */
    public static net.minecraft.world.phys.Vec3 pickEnd(net.minecraft.world.phys.Vec3 end, double reach) {
        pickStart = null;
        if (!PICK_RAY.active()) return end;
        try {
            Object[] answer = PICK_RAY.answer(reach);
            if (answer == null || !(answer[0] instanceof java.util.Map.Entry<?, ?> ray)) return end;
            if (!(ray.getKey() instanceof legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from)
                    || !(ray.getValue() instanceof legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to)) return end;
            pickStart = from.mcc$modern();
            return to.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            failed("crosshair pick ray", e);
            return end;
        }
    }

    /** GameRenderer.pick, the start of the entity search: the start a hook answered with the ray's end, or vanilla's (the eye). */
    public static net.minecraft.world.phys.Vec3 pickStart(net.minecraft.world.phys.Vec3 start) {
        var answered = pickStart;
        pickStart = null;
        return answered != null ? answered : start;
    }

    /**
     * Camera.setup, the third person pull-back {@code move(zoom, dy, dx)}: the camera offset hooks stand in for 1.12.2's GL translation of the view by
     * {@code (-dx, -dy, zoom)}; the translation they made becomes the move ({@code zoom, dy, dx}), or null when no hook ran.
     */
    public static float[] cameraMove(net.minecraft.world.entity.Entity entity, float partialTicks, boolean mirrored, float zoom, float dy, float dx) {
        if (entity == null || !CAMERA_TRANSLATE.active()) return null;
        try {
            float yaw = entity.getViewYRot(partialTicks);
            float pitch = entity.getViewXRot(partialTicks) + (mirrored ? 180.0F : 0.0F);
            PoseStack pose = new PoseStack();
            RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            boolean ran;
            try {
                ran = CAMERA_TRANSLATE.stands(-dx, -dy, zoom, yaw, pitch);
            } catch (RuntimeException | LinkageError failure) {
                RenderContext.failed();
                throw failure;
            } finally {
                RenderContext.end();
            }
            if (!ran) return null;
            Vector3f t = pose.last().pose().getTranslation(new Vector3f());
            if (!Float.isFinite(t.x()) || !Float.isFinite(t.y()) || !Float.isFinite(t.z())) return null;
            // a GL translation t of the view moves the camera by -t in view space; Camera.move(zoom, dy, dx) moves it by (dx, dy, -zoom)
            return new float[] {t.z(), -t.y(), -t.x()};
        } catch (RuntimeException | LinkageError e) {
            failed("third person camera offset", e);
            return null;
        }
    }

    /**
     * ItemRenderer.renderOverlays, before the water overlay: hooks draw their own screen overlays (a liquid the player is in). 1.21:
     * ScreenEffectRenderer.renderScreenEffect, in its frame (the hand projection, the overlay quad at z -0.5 as in 1.12.2). Value: partial tick.
     */
    public static final Site SCREEN_OVERLAYS = CoremodSites.site("screen overlays (1.12.2)", new Class<?>[] {float.class},
            MC + "client/renderer/ItemRenderer.func_78447_b(F)V#after:fload 1").returns(void.class);

    private static int overlayFailures;

    /** {@link #SCREEN_OVERLAYS}. */
    public static void screenOverlays(com.mojang.blaze3d.vertex.PoseStack pose) {
        if (!SCREEN_OVERLAYS.active() || overlayFailures > 5) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            SCREEN_OVERLAYS.fire(mc.getTimer().getGameTimeDeltaPartialTick(false));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.failed();
            if (overlayFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (screen overlays)", e);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            buffers.endBatch();
        }
    }
}
