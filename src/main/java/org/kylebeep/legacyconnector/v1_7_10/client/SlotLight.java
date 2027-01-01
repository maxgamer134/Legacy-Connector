package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.core.glsl.GameLights;

/**
 * The light of an inventory slot for legacy items. Up to 1.14.4 a slot had one pair of lights ({@code RenderHelper.enableGUIStandardItemLighting}) and
 * flat icons were drawn with lighting off; since 1.15 the shader always lights, from other directions. A surface facing the viewer gets 51 % where the old
 * lights gave 84 %, and a surface drawn with lighting off got the 40 % ambient light alone. Of a block at the usual slot angle one side is darker too
 * (40 % for 43.5 %), and with Beta's lights, which stood elsewhere, both (40 and 65 % for 85 and 74 %).
 *
 * <p>Vertices therefore get, instead of their own normal, one that takes exactly the old brightness from the lights the slot is drawn with. That is per
 * vertex, so it does not depend on when, or batched with what, the item is flushed.</p>
 */
public final class SlotLight {
    private static final float AMBIENT = 0.4F, DIFFUSE = 0.6F; // light.glsl, and RenderHelper's two lights
    private static final Vector3f LEVEL0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize(), LEVEL1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private static final Matrix4f OLD_GUI = new Matrix4f().rotateY((float) Math.toRadians(-30.0)).rotateX((float) Math.toRadians(165.0));

    /** Two lights of an old game, in the space normals are in when they reach the shader. */
    record Lights(Vector3f a, Vector3f b, Vector3f overflowing, Vector3f litBy) {
        Lights(Vector3f a, Vector3f b) {
            this(a, b, null, null);
        }

        /** RenderHelper's two lights, set while {@code m} was the model-view matrix. */
        static Lights under(Matrix4f m) {
            return new Lights(m.transformDirection(new Vector3f(LEVEL0)).normalize(), m.transformDirection(new Vector3f(LEVEL1)).normalize());
        }

        /** {@code enableGUIStandardItemLighting}: the same, turned first. */
        static Lights underGui(Matrix4f m) {
            return under(new Matrix4f(m).mul(OLD_GUI));
        }

        /** The brightness of a surface with this normal of any length; without one (GL's normal is the viewer's then) it is not dimmed. */
        float brightness(float x, float y, float z) {
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            if (!(len > 1.0E-6F)) return 1.0F;
            if (overflowing != null && overflowing.dot(x, y, z) > 0.999F * len) return SlotLight.brightness(a, b, litBy.x, litBy.y, litBy.z);
            return SlotLight.brightness(a, b, x / len, y / len, z / len);
        }

        /** The brightness of a surface with a normal in this direction and of this length: GL lit a short one less, one without length by the ambient light only. */
        float brightness(float x, float y, float z, float length) {
            float len = (float) Math.sqrt(x * x + y * y + z * z);
            if (!(len > 1.0E-6F) || !(length > 1.0E-6F)) return AMBIENT;
            float f = length / len;
            return SlotLight.brightness(a, b, x * f, y * f, z * f);
        }
    }

    /** The lights of slots from 1.0 to 1.14.4, and Beta 1.7.3's (GuiContainer and GuiIngame: {@code glRotatef(120, 1, 0, 0)} before RenderHelper's). */
    static final Lights OLD = Lights.underGui(new Matrix4f());
    static final Lights BETA = Lights.under(new Matrix4f().rotateX((float) Math.toRadians(120.0)));
    /** The y angle of the slot display AssetsB173 gives Beta blocks. */
    private static final float BETA_ANGLE = 315.0F;
    /**
     * {@link #BETA} for the baked model of a block at Beta's slot angle: its side 5 was lit by the normal the tessellator made of (1, 0, 0), whose packed
     * byte overflowed to -128 (a mod's own renderer goes through that tessellator and has it already).
     */
    static final Lights BETA_MODEL = betaModel();

    private static Lights betaModel() {
        Matrix4f pose = new Matrix4f().scaling(1.0F, -1.0F, 1.0F).rotateXYZ((float) Math.toRadians(30.0), (float) Math.toRadians(BETA_ANGLE), 0.0F);
        return new Lights(BETA.a, BETA.b, pose.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)), pose.transformDirection(new Vector3f(-128.0F, -1.0F, -1.0F).normalize()));
    }

    /** {@code Lighting.setupForFlatItems} and {@code setupFor3DItems}. */
    static final SlotLight FLAT = turned(new Matrix4f().rotationY((float) (-Math.PI / 8)).rotateX((float) (Math.PI * 3.0 / 4.0)));
    static final SlotLight BLOCK = turned(new Matrix4f().scaling(1.0F, -1.0F, 1.0F).rotateYXZ(1.0821041F, 3.2375858F, 0.0F)
            .rotateYXZ((float) (-Math.PI / 8), (float) (Math.PI * 3.0 / 4.0), 0.0F));

    /** Halfway between the two lights (full light), and at right angles to both (ambient light only). */
    private final Vector3f bright, side;
    /** The cosine between {@link #bright} and either light. */
    private final float cos;

    private SlotLight(Vector3f bright, Vector3f side, float cos) {
        this.bright = bright;
        this.side = side;
        this.cos = cos;
    }

    private static SlotLight turned(Matrix4f m) {
        return of(m.transformDirection(new Vector3f(LEVEL0)), m.transformDirection(new Vector3f(LEVEL1)));
    }

    /** Null when no direction is fully lit by the two lights together. */
    static SlotLight of(Vector3f light0, Vector3f light1) {
        Vector3f sum = new Vector3f(light0).add(light1);
        if (sum.lengthSquared() < 1.0E-6F) return null;
        sum.normalize();
        float cos = sum.dot(light0);
        if (AMBIENT + 2 * DIFFUSE * cos < 1.0F) return null;
        Vector3f side = new Vector3f(light0).cross(light1);
        if (side.lengthSquared() < 1.0E-6F) side = new Vector3f(sum).orthogonalize(sum);
        return new SlotLight(sum, side.normalize(), cos);
    }

    /** The world's lights as RenderHelper set them: where the shader has them in the world, except in a dimension with light from below. */
    static final Lights WORLD = new Lights(LEVEL0, LEVEL1);

    /** The lights the shader has in the world now, also those of a dimension lit from below too (one light opposite the other). */
    static SlotLight inWorld() {
        SlotLight now = current();
        if (now != null) return now;
        Vector3f[] shader = RenderSystem.shaderLightDirections;
        if (shader == null || shader.length < 2 || shader[0] == null || shader[1] == null || new Vector3f(shader[0]).add(shader[1]).lengthSquared() > 1.0E-6F) return null;
        Vector3f a = new Vector3f(shader[0]).normalize();
        return new SlotLight(a, new Vector3f(a).orthogonalize(a), 0.5F); // one of the two lights a surface at a time
    }

    /** The brightness 1.7.10 to 1.14.4 gave a surface in a slot, for its normal in the slot's space (y down, z to the viewer). */
    static float legacyBrightness(float x, float y, float z) {
        return OLD.brightness(x, y, z);
    }

    static float brightness(Vector3f light0, Vector3f light1, float x, float y, float z) {
        return Math.min(1.0F, AMBIENT + DIFFUSE * (Math.max(0.0F, light0.dot(x, y, z)) + Math.max(0.0F, light1.dot(x, y, z))));
    }

    /** Sets the normal that takes this brightness (0.4 to 1). */
    void put(VertexConsumer vertex, float brightness) {
        float c = brightness >= 0.999F ? 1.0F : Math.clamp((brightness - AMBIENT) / (2 * DIFFUSE * cos), 0.0F, 1.0F);
        float s = (float) Math.sqrt(1.0F - c * c);
        vertex.setNormal(bright.x * c + side.x * s, bright.y * c + side.y * s, bright.z * c + side.z * s);
    }

    /** A surface drawn with GL lighting off. */
    void unlit(VertexConsumer vertex) {
        put(vertex, 1.0F);
    }

    /** A surface drawn with GL lighting on, by its normal in the slot's space. */
    void lit(VertexConsumer vertex, float x, float y, float z) {
        lit(vertex, OLD, x, y, z);
    }

    void lit(VertexConsumer vertex, Lights old, float x, float y, float z) {
        put(vertex, old.brightness(x, y, z));
    }

    // ------------------------------------------------------------------ the item being drawn

    /** What {@link #enter} replaced. */
    public record Scope(SlotLight slot, SlotLight model, boolean modelLit, boolean nested, Lights lights) {}

    /** The lights of the slot item being drawn, and set while its baked model's quads need the old light (render thread). */
    private static SlotLight slot, model;
    private static boolean modelLit;
    /** The model is drawn by a legacy renderer in the middle of a slot: under the lights that renderer has now. */
    private static boolean nested;
    /** The old lights the item was lit by in its own game. */
    private static Lights lights = OLD;
    /** The shader itself has the old lights ({@link #withOldShaderLights}): normals stay as they are. */
    private static boolean shaderOld;

    private static Scope scope() {
        return new Scope(slot, model, modelLit, nested, lights);
    }

    /** An item model starts drawing in a slot; {@link #exit} ends it. */
    public static Scope enter(ItemStack stack, BakedModel baked) {
        Scope before = scope();
        if (shaderOld) return before;
        SlotLight outer = RenderContext.slotLight();
        if (outer != null) {
            // drawn by a legacy item renderer that is itself drawing a slot: the slot's lights stay
            model = baked.isCustomRenderer() ? null : outer;
            modelLit = baked.isGui3d();
            nested = true;
            return before;
        }
        if (perspective(RenderSystem.getProjectionMatrix())) {
            // a slot icon on a block's face in the world: under the world's lights (or what its renderer set), not a slot's
            slot = model = null;
            nested = false;
            return before;
        }
        boolean block = baked.usesBlockLight();
        // chosen by the model like the game does, not read from the shader: a mod that batches items sets the lights later
        slot = block ? BLOCK : FLAT;
        model = null;
        nested = false;
        Lights old = oldLights(stack.getItem());
        lights = old == null ? OLD : old;
        if (old != null && !baked.isCustomRenderer()) {
            Vector3f r = baked.getTransforms().getTransform(ItemDisplayContext.GUI).rotation;
            if (old == BETA && block && r.y == BETA_ANGLE) lights = BETA_MODEL;
            modelLit = baked.isGui3d();
            boolean ownModel = baked instanceof org.kylebeep.legacyconnector.v1_12_2.client.Models1122.ModernView;
            if (!keepsNormals(block, modelLit, ownModel, r.x, r.y)) model = slot;
        }
        return before;
    }

    /** The world's projection, not a screen's or the hotbar's. */
    public static boolean perspective(Matrix4f projection) {
        return projection != null && Math.abs(projection.m33()) < 1.0E-3F && Math.abs(projection.m23()) > 0.5F;
    }

    /** An item model starts drawing outside the slot pose (a display context of its own) inside a legacy item renderer that draws a slot. */
    public static Scope enterNested(BakedModel baked) {
        Scope before = scope();
        SlotLight outer = shaderOld ? null : RenderContext.slotLight();
        if (outer != null) {
            model = baked.isCustomRenderer() ? null : outer;
            modelLit = RenderContext.isLightingEnabled();
            nested = true;
        }
        return before;
    }

    public static void exit(Scope before) {
        slot = before.slot;
        model = before.model;
        modelLit = before.modelLit;
        nested = before.nested;
        lights = before.lights;
    }

    /**
     * Whether the modern slot already gives a model the old light: a flat icon (not gui3d: drawn with lighting off, 100 %) facing the lights for flat
     * items. Not a flat icon the modern slot lights as a block: a model whose parent is {@code builtin/generated} itself, as many mods of 1.8 to 1.14.4
     * have it, does not get the {@code gui_light} 1.15 gave item/generated.
     */
    static boolean keepsNormals(boolean blockLight, boolean gui3d, boolean ownModel, float turnX, float turnY) {
        return !blockLight && !gui3d && !ownModel && turnX == 0.0F && turnY == 0.0F;
    }

    /** The buffer a baked model's quads go to. */
    public static VertexConsumer quads(VertexConsumer buffer) {
        if (shaderOld || !RenderSystem.isOnRenderThread()) return buffer;
        // the old game switched GL lighting for every icon itself (on for a block, off for a flat one): what a screen left on before does not dim it
        if (model == null && slot != null && !nested) return buffer;
        return model == null ? RenderContext.legacyLit(buffer) : new SlotNormalConsumer(buffer, model, modelLit, nested ? RenderContext.oldLights() : lights);
    }

    /** The old lights of the item being drawn (1.0 to 1.14.4's outside of items). */
    static Lights itemLights() {
        return lights;
    }

    private static Vector3f seen0, seen1;
    private static SlotLight seen;

    /** Whether every normal gets the same from both. */
    static boolean same(SlotLight a, SlotLight b) {
        return a == b || a != null && b != null && a.cos == b.cos && a.bright.equals(b.bright) && a.side.equals(b.side);
    }

    /** The lights of the slot being drawn; read from the shader when the item did not come through the game's item renderer. */
    static SlotLight current() {
        if (slot != null) return slot;
        Vector3f[] now = RenderSystem.shaderLightDirections;
        if (now == null || now.length < 2 || now[0] == null || now[1] == null) return null;
        if (!now[0].equals(seen0) || !now[1].equals(seen1)) {
            seen0 = new Vector3f(now[0]);
            seen1 = new Vector3f(now[1]);
            seen = of(seen0, seen1);
        }
        return seen;
    }

    /**
     * Draws a slot item with the shader's lights where the old game had them. For renderers whose geometry does not pass this layer's vertex emission
     * (1.13.2 and 1.14.4: the mod's own buffers under its matrices); what was batched before and what they batch is drawn with its own lights.
     */
    public static void withOldShaderLights(Runnable flush, Runnable draw) {
        Vector3f[] now = RenderSystem.shaderLightDirections;
        if (shaderOld || !RenderSystem.isOnRenderThread() || now == null || now[0] == null || now[1] == null) {
            draw.run();
            return;
        }
        Vector3f before0 = new Vector3f(now[0]), before1 = new Vector3f(now[1]);
        flush.run();
        RenderSystem.setShaderLights(new Vector3f(OLD.a), new Vector3f(OLD.b));
        // for normals that reach the shader before the model-view matrix: the same directions in eye space
        Matrix4f eye = new Matrix4f();
        GameLights.light(GameLights.GL_LIGHT0, GameLights.GL_POSITION, new float[] {OLD.a.x, OLD.a.y, OLD.a.z, 0.0F}, eye);
        GameLights.light(GameLights.GL_LIGHT0 + 1, GameLights.GL_POSITION, new float[] {OLD.b.x, OLD.b.y, OLD.b.z, 0.0F}, eye);
        shaderOld = true;
        try {
            draw.run();
            flush.run();
        } finally {
            shaderOld = false;
            RenderSystem.setShaderLights(before0, before1); // also takes GameLights back to the game's
        }
    }

    private static final java.util.Map<Item, java.util.Optional<Lights>> OLD_LIGHT = new java.util.concurrent.ConcurrentHashMap<>();

    /** The slot lights of the version the item's mod is for (all hosted ones up to 1.14.4), or null: today's. */
    private static Lights oldLights(Item item) {
        return OLD_LIGHT.computeIfAbsent(item, i -> {
            String mod = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getNamespace();
            LegacyVersion v = InPlaceMods.versionOfNamespace(mod).orElse(null);
            if (v == null) return java.util.Optional.empty();
            if (v == LegacyVersion.VB1_7_3) return java.util.Optional.of(BETA);
            if (v != LegacyVersion.V1_20_1) return java.util.Optional.of(OLD);
            String source = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(mod);
            return source.equals("1.14.4") || source.equals("1.13.2") ? java.util.Optional.of(OLD) : java.util.Optional.empty();
        }).orElse(null);
    }
}
