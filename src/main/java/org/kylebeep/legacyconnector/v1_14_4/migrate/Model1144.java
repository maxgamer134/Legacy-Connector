package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.kylebeep.legacyconnector.v1_16_5.client.DisplayLists1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Parts1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * 1.14's code-built model parts ({@code RendererModel}, Mojang {@code ModelPart}): boxes sized in ints, {@code mirror()}, a part named at construction, and a
 * part that drew itself straight into GL with {@code render(scale)} under the model-view the renderer had set up. 1.15 sizes boxes in floats and draws a part
 * into a {@code VertexConsumer} with a {@code PoseStack}. The calls come here (forward/1.14.4/mc-calls.tsv): the boxes go to the 1.16.5 lane's part builder
 * ({@link Parts1165}), and {@link #render} draws the part at once through that lane's fixed-function emulation (bound texture, current colour, model-view).
 */
public final class Model1144 {
    private Model1144() {}

    private static final java.util.Map<ModelPart, String> NAMES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code new ModelPart(model, name)}: 1.14's name only labelled the part. */
    public static ModelPart create(Model model, String name) {
        ModelPart part = Parts1165.create(model);
        if (name != null) NAMES.put(part, name);
        return part;
    }

    /** Post hook of {@code super(model, name)}. */
    public static void adoptNamed(Object part, Object model, Object name) {
        Parts1165.adoptSubclass(part, model);
        if (name != null) NAMES.put((ModelPart) part, (String) name);
    }

    /** {@code part.id}: the name it was made with, or null. */
    public static String id(ModelPart part) {
        return NAMES.get(part);
    }

    public static ModelPart addBox(ModelPart part, float x, float y, float z, int w, int h, int d) {
        return Parts1165.addBox(part, x, y, z, w, h, d);
    }

    public static ModelPart addBox(ModelPart part, float x, float y, float z, int w, int h, int d, boolean mirror) {
        return Parts1165.addBox(part, x, y, z, w, h, d, mirror);
    }

    public static void addBox(ModelPart part, float x, float y, float z, int w, int h, int d, float grow) {
        Parts1165.addBox(part, x, y, z, w, h, d, grow);
    }

    public static void addBox(ModelPart part, float x, float y, float z, int w, int h, int d, float grow, boolean mirror) {
        Parts1165.addBox(part, x, y, z, w, h, d, grow, mirror);
    }

    /** {@code part.compiled}: whether the part's display list was made. A part is drawn from its boxes every time, so there is never one to make. */
    public static boolean compiled(ModelPart part) {
        return true;
    }

    /** {@code part.compiled = false} after changing the boxes (an energy bar that fills): the next draw shows the new boxes anyway. */
    public static void setCompiled(ModelPart part, boolean compiled) {}

    /** {@code part.mirror()}: the boxes added after it are mirrored. */
    public static ModelPart mirror(ModelPart part) {
        Parts1165.setMirror(part, true);
        return part;
    }

    /** 1.14's per-part extra translation ({@code translateX/Y/Z}, in blocks, applied before the part's own pose); 1.15 dropped the fields. */
    private static final java.util.Map<ModelPart, float[]> TRANSLATE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static float[] translate(ModelPart part) {
        return TRANSLATE.computeIfAbsent(part, p -> new float[3]);
    }

    public static float translateX(ModelPart part) {
        float[] t = TRANSLATE.get(part);
        return t == null ? 0.0F : t[0];
    }

    public static float translateY(ModelPart part) {
        float[] t = TRANSLATE.get(part);
        return t == null ? 0.0F : t[1];
    }

    public static float translateZ(ModelPart part) {
        float[] t = TRANSLATE.get(part);
        return t == null ? 0.0F : t[2];
    }

    public static void setTranslateX(ModelPart part, float value) {
        translate(part)[0] = value;
    }

    public static void setTranslateY(ModelPart part, float value) {
        translate(part)[1] = value;
    }

    public static void setTranslateZ(ModelPart part, float value) {
        translate(part)[2] = value;
    }

    /** {@code part.compile(scale)}: 1.14 built a display list; nothing to do. */
    public static void compile(ModelPart part, float scale) {}

    /**
     * {@code part.render(scale)} (also {@code renderRollable}). Inside a 1.15 {@code renderToBuffer} of a 1.14.4 model ({@link #renderToBuffer}) the part goes
     * into that call's buffer, with the call's pose and whatever the mod changed on the GL model-view since (its own {@code translatef}/{@code scalef});
     * elsewhere (a 1.14.4 renderer drawing its model itself, under the texture it bound) it is drawn now in the model-view space the mod set up.
     */
    public static void render(ModelPart part, float scale) {
        if ((Object) part instanceof OldPart own) own.render(scale); // the class is final to the compiler
        else if (part.visible) draw(scale, TRANSLATE.get(part), part::render);
    }

    /** A 1.14.4 part class with its own {@code render(scale)}. */
    public interface OldPart {
        void render(float scale);
    }

    /** Built on first use: this helper's own initialiser loads no game class (HelperStaticInitTest). */
    private static final class Handles {
        static final java.lang.invoke.MethodHandle PART_RENDER;

        static {
            try {
                PART_RENDER = java.lang.invoke.MethodHandles.privateLookupIn(ModelPart.class, java.lang.invoke.MethodHandles.lookup()).findSpecial(ModelPart.class, "render",
                        java.lang.invoke.MethodType.methodType(void.class, PoseStack.class, com.mojang.blaze3d.vertex.VertexConsumer.class, int.class, int.class, int.class),
                        ModelPart.class);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** {@code super.render(scale)} in such a class: the part as the game draws it. */
    public static void superPartRender(ModelPart part, float scale) {
        if (!part.visible) return;
        draw(scale, TRANSLATE.get(part), (pose, out, light, overlay, color) -> {
            try {
                Handles.PART_RENDER.invoke(part, pose, out, light, overlay, color);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        });
    }

    /** The 1.21.1 {@code render(pose, consumer, light, overlay, color)} of such a part, which the game calls on the children of a part it draws. */
    public static void partRender(Object part, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, int light, int overlay, int color) {
        if (part instanceof OldPart own) inPass(pose, consumer, light, overlay, color, () -> own.render(SCALE));
    }

    /**
     * Runs a 1.14.4 method that draws a model, with {@code pose} on the model-view: what it draws itself through GL lands where the game's parts do, which
     * go into {@code consumer}.
     */
    private static void inPass(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, int light, int overlay, int color, Runnable old) {
        if (!(Math.abs(pose.last().pose().determinant()) > 1.0E-18F)) return; // scaled to nothing
        Pass outer = PASS.get();
        org.joml.Matrix4f root = outer != null && outer.renderPass() == Render1144.renderPass() ? outer.root() : Render1144.poseRoot();
        Render1165.pushMatrix();
        try {
            Render1165.multMatrix(new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).invert().mul(root));
            Render1165.multMatrix(pose.last().pose());
            PASS.set(new Pass(pose, consumer, light, overlay, color, new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()), root,
                    Render1144.renderPass()));
            WorldGl1144.run(old);
        } finally {
            Render1165.popMatrix();
            PASS.set(outer);
        }
    }

    /** A 1.14 renderer bound the entity's texture before its model drew; the game's renderers only name it in the render type now. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bindTexture(Object model, net.minecraft.world.entity.Entity entity) {
        if (entity == null) return;
        net.minecraft.client.renderer.entity.EntityRenderer renderer = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        if (!(renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer living) || living.getModel() != model) return;
        net.minecraft.resources.ResourceLocation texture = renderer.getTextureLocation(entity);
        if (texture != null) Render1144.layerBindTexture(renderer, texture);
    }

    /** {@code BookModel.render(time, right page, left page, open, unused, scale)}: 1.14 posed the book and drew it in one call. */
    public static void renderBook(net.minecraft.client.model.BookModel model, float time, float rightPage, float leftPage, float open, float unused, float scale) {
        model.setupAnim(time, rightPage, leftPage, open);
        draw(scale, null, model::renderToBuffer);
    }

    /** What draws into a consumer: a part, or a whole model. */
    private interface Drawn {
        void render(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer out, int light, int overlay, int color);
    }

    private static void draw(float scale, float[] t, Drawn drawn) {
        Pass pass = PASS.get();
        if (pass != null) {
            PoseStack pose = new PoseStack();
            org.joml.Matrix4f delta = new org.joml.Matrix4f(pass.base()).invert().mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            pose.last().pose().set(pass.pose().last().pose()).mul(delta);
            pose.last().normal().set(pass.pose().last().normal()).mul(new org.joml.Matrix3f(delta).invert().transpose());
            if (t != null) pose.translate(t[0], t[1], t[2]);
            float unit = scale * 16.0F;
            if (unit != 1.0F) pose.scale(unit, unit, unit);
            drawn.render(pose, pass.consumer(), pass.light(), pass.overlay(), pass.color());
            return;
        }
        Tesselator tesselator = Tesselator.getInstance();
        CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
        Render1165.begin(builder, 7, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        PoseStack pose = new PoseStack();
        if (t != null) pose.translate(t[0], t[1], t[2]);
        float unit = scale * 16.0F;
        if (unit != 1.0F) pose.scale(unit, unit, unit);
        // children that draw themselves ({@link OldPart}) go into the same buffer
        org.joml.Matrix4f now = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
        PASS.set(new Pass(pose, builder, 0xF000F0, OverlayTexture.NO_OVERLAY, Render1144.layerColor(), now, now, Render1144.renderPass()));
        try {
            drawn.render(pose, builder, 0xF000F0, OverlayTexture.NO_OVERLAY, Render1144.layerColor());
        } finally {
            PASS.remove();
        }
        DisplayLists1165.tesselatorEnd(tesselator);
    }

    /** {@code part.translateTo(scale)}: the part's position and rotation applied to the model-view (to draw something attached to it). */
    public static void translateTo(ModelPart part, float scale) {
        if (part.x != 0.0F || part.y != 0.0F || part.z != 0.0F) Render1165.translatef(part.x * scale, part.y * scale, part.z * scale);
        if (part.zRot != 0.0F) Render1165.rotatef((float) Math.toDegrees(part.zRot), 0.0F, 0.0F, 1.0F);
        if (part.yRot != 0.0F) Render1165.rotatef((float) Math.toDegrees(part.yRot), 0.0F, 1.0F, 0.0F);
        if (part.xRot != 0.0F) Render1165.rotatef((float) Math.toDegrees(part.xRot), 1.0F, 0.0F, 0.0F);
    }

    // ------------------------------------------------------------------ entity models: 1.14 render(entity, 6 floats) and setupAnim(entity, 6 floats)

    /** A 1.14.4 entity model class that overrides {@code render(entity, limbSwing, amount, age, headYaw, headPitch, scale)}. */
    public interface OldModel {
        void render(net.minecraft.world.entity.Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale);
    }

    /** A 1.14.4 entity model class that overrides {@code setupAnim(entity, limbSwing, amount, age, headYaw, headPitch, scale)}. */
    public interface OldSetupAnim {
        void setupAnim(net.minecraft.world.entity.Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale);
    }

    /** {@link OldModel} for a {@code HumanoidModel} subclass (javac's bridge has the erasure {@code LivingEntity}). */
    public interface OldLivingModel {
        void render(net.minecraft.world.entity.LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale);
    }

    /** {@link OldSetupAnim} for a {@code HumanoidModel} subclass. */
    public interface OldLivingSetupAnim {
        void setupAnim(net.minecraft.world.entity.LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale);
    }

    /** The scale 1.14 passed to every model method (one model unit is 1/16 block). */
    public static final float SCALE = 0.0625F;

    private record Anim(net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age, float headYaw, float headPitch) {}

    private record Pass(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, int light, int overlay, int color, org.joml.Matrix4f base,
            org.joml.Matrix4f root, Object renderPass) {}

    private static final ThreadLocal<Pass> PASS = new ThreadLocal<>();
    private static final java.util.Map<Object, Anim> LAST = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(LAST::clear); // a model lives as long as the game and held the last mob it drew, with its level
    }

    /** The 1.15 {@code setupAnim(entity, 5 floats)} of a 1.14.4 model: remembers the arguments for {@link #renderToBuffer}, runs the old method. */
    public static void setupAnim(Object model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age, float headYaw, float headPitch) {
        LAST.put(model, new Anim(entity, limbSwing, amount, age, headYaw, headPitch));
        if (model instanceof OldSetupAnim old) old.setupAnim(entity, limbSwing, amount, age, headYaw, headPitch, SCALE);
        else if (model instanceof OldLivingSetupAnim old && entity instanceof net.minecraft.world.entity.LivingEntity living)
            old.setupAnim(living, limbSwing, amount, age, headYaw, headPitch, SCALE);
    }

    /**
     * The 1.21.1 {@code renderToBuffer(pose, consumer, light, overlay, color)} of a 1.14.4 model: its old {@code render} with the arguments of the last
     * {@code setupAnim}, every part it draws going into {@code consumer} ({@link #render(ModelPart, float)}).
     */
    public static void renderToBuffer(Object model, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, int light, int overlay, int color) {
        OldModel old = model instanceof OldModel plain ? plain : model instanceof OldLivingModel living ? (e, a1, a2, a3, a4, a5, sc) -> living.render(
                e instanceof net.minecraft.world.entity.LivingEntity l ? l : null, a1, a2, a3, a4, a5, sc) : null;
        if (old == null) return;
        Anim anim = LAST.get(model);
        inPass(pose, consumer, light, overlay, color, () -> {
            if (anim == null) {
                old.render(null, 0, 0, 0, 0, 0, SCALE);
                return;
            }
            bindTexture(model, anim.entity());
            old.render(anim.entity(), anim.limbSwing(), anim.amount(), anim.age(), anim.headYaw(), anim.headPitch(), SCALE);
        });
    }

    /** 1.14's {@code scale} argument for a bridged {@code setupAnim} (the argument map's helper takes a new parameter and drops it). */
    public static float scale(float ignored) {
        return SCALE;
    }

    /** {@code super.setupAnim(entity, 6 floats)} of a 1.14.4 model whose parent is Minecraft's: the parent's 1.21.1 {@code setupAnim}. */
    public static void superSetupAnim(Object model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age, float headYaw, float headPitch, float scale) {
        Class<?> caller = callerOf(model);
        try {
            java.lang.invoke.MethodHandle h = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(model, caller.getName().replace('.', '/'), "setupAnim",
                    java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.entity.Entity.class, float.class, float.class, float.class, float.class, float.class));
            if (h != null) h.invoke(entity, limbSwing, amount, age, headYaw, headPitch);
        } catch (AbstractMethodError e) {
            // EntityModel's own setupAnim is abstract in 1.21.1: 1.14's did nothing
        } catch (Throwable t) {
            throw new IllegalStateException("super.setupAnim of " + caller.getName(), t);
        }
    }

    /**
     * {@code super.render(entity, 6 floats)} of a 1.14.4 model whose parent is Minecraft's: the parent's 1.21.1 {@code renderToBuffer}, into the current
     * pass's buffer (with the mod's GL changes since the pass began), or drawn now when there is none.
     */
    public static void superRender(Object model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age, float headYaw, float headPitch, float scale) {
        Class<?> caller = callerOf(model);
        java.lang.invoke.MethodHandle h;
        try {
            h = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(model, caller.getName().replace('.', '/'), "renderToBuffer",
                    java.lang.invoke.MethodType.methodType(void.class, PoseStack.class, com.mojang.blaze3d.vertex.VertexConsumer.class, int.class, int.class, int.class));
        } catch (AbstractMethodError e) {
            return;
        }
        if (h == null) return;
        Pass pass = PASS.get();
        try {
            if (pass != null) {
                PoseStack pose = new PoseStack();
                org.joml.Matrix4f delta = new org.joml.Matrix4f(pass.base()).invert().mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
                pose.last().pose().set(pass.pose().last().pose()).mul(delta);
                pose.last().normal().set(pass.pose().last().normal()).mul(new org.joml.Matrix3f(delta).invert().transpose());
                h.invoke(pose, pass.consumer(), pass.light(), pass.overlay(), pass.color());
                return;
            }
            Tesselator tesselator = Tesselator.getInstance();
            CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
            Render1165.begin(builder, 7, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            h.invoke(new PoseStack(), (com.mojang.blaze3d.vertex.VertexConsumer) builder, 0xF000F0, OverlayTexture.NO_OVERLAY, Render1144.layerColor());
            DisplayLists1165.tesselatorEnd(tesselator);
        } catch (Throwable t) {
            throw new IllegalStateException("super.render of " + caller.getName(), t);
        }
    }

    /** {@code model.setupAnim(entity, 6 floats)} on a model of the game or of unknown type (a layer animating the parent's model). */
    public static void callSetupAnim(net.minecraft.client.model.EntityModel<?> model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age,
            float headYaw, float headPitch, float scale) {
        animate(model, entity, limbSwing, amount, age, headYaw, headPitch);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void animate(net.minecraft.client.model.EntityModel model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age,
            float headYaw, float headPitch) {
        if (entity != null) model.setupAnim(entity, limbSwing, amount, age, headYaw, headPitch);
    }

    /** {@code model.render(entity, 6 floats)} on such a model: a 1.14.4 model's own method; a game model animated and drawn now (1.14's render animated it first). */
    public static void callRender(net.minecraft.client.model.EntityModel<?> model, net.minecraft.world.entity.Entity entity, float limbSwing, float amount, float age,
            float headYaw, float headPitch, float scale) {
        if (model instanceof OldModel old) {
            old.render(entity, limbSwing, amount, age, headYaw, headPitch, scale);
            return;
        }
        if (model instanceof OldLivingModel old && entity instanceof net.minecraft.world.entity.LivingEntity living) {
            old.render(living, limbSwing, amount, age, headYaw, headPitch, scale);
            return;
        }
        animate(model, entity, limbSwing, amount, age, headYaw, headPitch);
        Tesselator tesselator = Tesselator.getInstance();
        CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
        Render1165.begin(builder, 7, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        model.renderToBuffer(new PoseStack(), builder, 0xF000F0, OverlayTexture.NO_OVERLAY, Render1144.layerColor());
        DisplayLists1165.tesselatorEnd(tesselator);
    }

    /** {@code zombie.setupAnim(...)}: the receiver is typed as the call's owner, so a class that holds the call links on a dedicated server. */
    public static void callZombieSetupAnim(net.minecraft.client.model.AbstractZombieModel<?> model, net.minecraft.world.entity.LivingEntity entity, float limbSwing, float amount,
            float age, float yaw, float pitch, float scale) {
        callHumanoidSetupAnim(model, entity, limbSwing, amount, age, yaw, pitch, scale);
    }

    /** {@link #callSetupAnim} for a call on the humanoid model class. */
    public static void callHumanoidSetupAnim(net.minecraft.client.model.HumanoidModel<?> model, net.minecraft.world.entity.LivingEntity entity, float limbSwing, float amount,
            float age, float headYaw, float headPitch, float scale) {
        animate(model, entity, limbSwing, amount, age, headYaw, headPitch);
    }

    /** {@link #callRender} for a call on the humanoid model class. */
    public static void callHumanoidRender(net.minecraft.client.model.HumanoidModel<?> model, net.minecraft.world.entity.LivingEntity entity, float limbSwing, float amount,
            float age, float headYaw, float headPitch, float scale) {
        callRender(model, entity, limbSwing, amount, age, headYaw, headPitch, scale);
    }

    /** {@link #callSetupAnim} for a call on the elytra model class (typed as that class: a dedicated server verifies the caller without loading either). */
    public static void callElytraSetupAnim(net.minecraft.client.model.ElytraModel<?> model, net.minecraft.world.entity.LivingEntity entity, float limbSwing,
            float amount, float age, float headYaw, float headPitch, float scale) {
        animate(model, entity, limbSwing, amount, age, headYaw, headPitch);
    }

    /** {@link #callRender} for a call on the elytra model class (typed as that class: a dedicated server verifies the caller without loading either). */
    public static void callElytraRender(net.minecraft.client.model.ElytraModel<?> model, net.minecraft.world.entity.LivingEntity entity, float limbSwing,
            float amount, float age, float headYaw, float headPitch, float scale) {
        callRender(model, entity, limbSwing, amount, age, headYaw, headPitch, scale);
    }

    /** The class of {@code model}'s chain that extends Minecraft's model class directly (the class whose super call this is, for a direct subclass). */
    private static Class<?> callerOf(Object model) {
        Class<?> caller = model.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        return caller;
    }

    /** {@code new Model()} / {@code super()} of 1.14's {@code Model}: 1.15 takes the render type of a texture; 1.14 entity models drew cutout. */
    public static java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.renderer.RenderType> renderType() {
        return net.minecraft.client.renderer.RenderType::entityCutoutNoCull;
    }

    /** {@code new HumanoidModel()} / {@code super()}: 1.14's no-argument humanoid model is the one grown by 0 (the 1.16.5 lane builds its parts). */
    public static ModelPart humanoidRoot() {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.humanoidRoot(0.0F);
    }

    /** {@code new Cube(part, u, v, x, y, z, w, h, d, grow, mirror)} (Mojang 1.14 names; MCP {@code ModelBox}). */
    public static ModelPart.Cube cube(ModelPart part, int u, int v, float x, float y, float z, int w, int h, int d, float grow, boolean mirror) {
        return Parts1165.cubeOf(part, u, v, x, y, z, w, h, d, grow, mirror);
    }

    /** {@code new Cube(part, u, v, x, y, z, w, h, d, grow)}: mirrored when the part is. */
    public static ModelPart.Cube cube(ModelPart part, int u, int v, float x, float y, float z, int w, int h, int d, float grow) {
        return Parts1165.cubeOf(part, u, v, x, y, z, w, h, d, grow, Parts1165.getMirror(part));
    }

    /** 1.14's {@code HumanoidArmorLayer.hideAllArmor(model)}. */
    public static void hideAllArmor(net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<?, ?, ?> layer, net.minecraft.client.model.HumanoidModel<?> model) {
        model.setAllVisible(false);
    }
}
