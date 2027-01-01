package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import net.minecraft.world.item.ItemDisplayContext;
import org.apache.commons.lang3.tuple.Pair;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Item models a 1.8 mod builds in code, held where 1.8.9 (with Forge 11.15.1.2318) held them. The expected places are worked out from its drawing code. */
class CodeModels18Test {
    private static final String STONE = "{\"rotation\":[10,-45,170],\"translation\":[0,1.5,-2.75],\"scale\":[0.375,0.375,0.375]}";

    private static void near(float x, float y, float z, Vector3f v, String what) {
        assertEquals(x, v.x, 0.002F, what + " x " + v);
        assertEquals(y, v.y, 0.002F, what + " y " + v);
        assertEquals(z, v.z, 0.002F, what + " z " + v);
    }

    private static Vector3f corner(Matrix4f m, float s) {
        return m.transformPosition(new Vector3f(s, s, s));
    }

    private static float[] three(JsonObject o, String key, float otherwise) {
        if (!o.has(key)) return new float[] {otherwise, otherwise, otherwise};
        var a = o.getAsJsonArray(key);
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** 1.8's own matrix of a transform: move, turn about y, x, z, scale. */
    private static Matrix4f old(JsonObject o) {
        float[] t = three(o, "translation", 0), r = three(o, "rotation", 0), s = three(o, "scale", 1);
        return new Matrix4f().translate(t[0] / 16, t[1] / 16, t[2] / 16).rotateY((float) Math.toRadians(r[1])).rotateX((float) Math.toRadians(r[0]))
                .rotateZ((float) Math.toRadians(r[2])).scale(s[0], s[1], s[2]);
    }

    private static ItemTransformVec3f numbers(JsonObject o) {
        float[] t = three(o, "translation", 0), r = three(o, "rotation", 0), s = three(o, "scale", 1);
        return new ItemTransformVec3f(vec(r[0], r[1], r[2]), vec(t[0] / 16, t[1] / 16, t[2] / 16), vec(s[0], s[1], s[2]));
    }

    private static legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f vec(float x, float y, float z) {
        return new legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f(x, y, z);
    }

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test void theVectorHoldsTheTurnsAboutXYAndZ() {
        var turn = new Matrix4f().rotate(quat(TRSRTransformation.quatFromYXZDegrees(new javax.vecmath.Vector3f(10, -45, 170))));
        near(-.718F, .171F, -.675F, turn.transformPosition(new Vector3f(1, 0, 0)), "x axis");
        near(-.002F, -.970F, -.244F, turn.transformPosition(new Vector3f(0, 1, 0)), "y axis");
        var radians = new Matrix4f().rotate(quat(TRSRTransformation.quatFromYXZ(new javax.vecmath.Vector3f((float) Math.toRadians(10), (float) Math.toRadians(-45),
                (float) Math.toRadians(170)))));
        near(-.718F, .171F, -.675F, radians.transformPosition(new Vector3f(1, 0, 0)), "x axis, radians");
    }

    private static org.joml.Quaternionf quat(javax.vecmath.Quat4f q) {
        return new org.joml.Quaternionf(q.x, q.y, q.z, q.w);
    }

    @Test void aModelWithoutATransformIsHeldAsIn18() {
        Matrix4f first = CodeModels18.modern(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, null, true, false);
        near(-.283F, -.200F, 0, corner(first, -.5F), "first person");
        near(.283F, .200F, 0, corner(first, .5F), "first person");
        Matrix4f third = CodeModels18.modern(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, null, true, false);
        near(.500F, .3125F, .6875F, corner(third, -.5F), "third person");
        near(-.500F, -.6875F, -.3125F, corner(third, .5F), "third person");
    }

    /** The transforms of model files are checked against Mojang's own conversion (Display18Test); one given in code has to end in the same place. */
    @Test void codeAndFileGiveTheSamePlace() throws Exception {
        Class<?> assets = Class.forName("org.kylebeep.legacyconnector.v1_12_2.Assets1122");
        Class<?> kinds = Class.forName("org.kylebeep.legacyconnector.v1_12_2.Assets1122$Kind18");
        var convert = assets.getDeclaredMethod("context18", String.class, JsonObject.class, kinds);
        convert.setAccessible(true);
        Object[][] contexts = {{"thirdperson", ItemDisplayContext.THIRD_PERSON_RIGHT_HAND}, {"firstperson", ItemDisplayContext.FIRST_PERSON_RIGHT_HAND},
                {"gui", ItemDisplayContext.GUI}, {"ground", ItemDisplayContext.GROUND}, {"fixed", ItemDisplayContext.FIXED}, {"head", ItemDisplayContext.HEAD}};
        for (Object kind : kinds.getEnumConstants()) for (Object[] context : contexts) for (String t : new String[] {"{}", STONE}) {
            JsonObject o = json(t), c = (JsonObject) convert.invoke(null, context[0], o, kind);
            float[] move = three(c, "translation", 0), r = three(c, "rotation", 0), s = three(c, "scale", 1);
            boolean flat = kind.toString().equals("FLAT");
            // the file's dropped item carries the part of the lift its smaller ground scale loses
            float lift = context[0].equals("ground") ? (flat ? 2 : 3) * three(o, "scale", 1)[1] / 16 : 0;
            Matrix4f file = new Matrix4f().translate(move[0] / 16, move[1] / 16 - lift, move[2] / 16)
                    .rotateXYZ((float) Math.toRadians(r[0]), (float) Math.toRadians(r[1]), (float) Math.toRadians(r[2])).scale(s[0], s[1], s[2]);
            Matrix4f code = CodeModels18.modern((ItemDisplayContext) context[1], o.isEmpty() ? null : old(o), !flat, kind.toString().equals("ENTITY"));
            String what = kind + " " + context[0] + " " + t;
            for (float[] p : new float[][] {{-.5F, -.5F, -.5F}, {.5F, -.5F, -.5F}, {-.5F, .5F, -.5F}, {-.5F, -.5F, .5F}}) {
                Vector3f e = file.transformPosition(new Vector3f(p));
                near(e.x, e.y, e.z, code.transformPosition(new Vector3f(p)), what);
            }
            // drawn by a 1.8 mod itself: RenderItem doubled a flat item, ItemRenderer a solid one, and every model was halved
            boolean entity = kind.toString().equals("ENTITY");
            Matrix4f inFile = new Matrix4f().translation(0, lift, 0).mul(file);
            for (boolean hands : new boolean[] {false, true}) {
                Matrix4f was = new Matrix4f().scaling(flat || hands ? 2 : 1).mul(old(o)).scale(0.5F);
                if (entity) was.rotateY((float) Math.PI);
                Matrix4f ofFile = ItemDraws18.step((ItemDisplayContext) context[1], !flat, entity, hands, s[1]).mul(inFile);
                Matrix4f ofCode = ItemDraws18.step((ItemDisplayContext) context[1], !flat, entity, hands, 0).mul(code);
                for (float[] p : new float[][] {{-.5F, -.5F, -.5F}, {.5F, -.5F, -.5F}, {-.5F, .5F, -.5F}}) {
                    Vector3f e = was.transformPosition(new Vector3f(p));
                    near(e.x, e.y, e.z, ofFile.transformPosition(new Vector3f(p)), "a mod's own draw, model file, " + what);
                    near(e.x, e.y, e.z, ofCode.transformPosition(new Vector3f(p)), "a mod's own draw, model in code, " + what);
                }
            }
        }
    }

    private static class Plain implements IBakedModel {
        ItemCameraTransforms.TransformType asked;

        @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) { return List.of(); }
        @Override public boolean isAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean isBuiltInRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleTexture() { return null; }
        @Override public ItemOverrideList getOverrides() { return null; }
    }

    private static Matrix4f drawn(IBakedModel model, ItemDisplayContext context, boolean left, boolean of18) {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        new Models1122.ModernView(model).applyTransform(context, pose, left, of18);
        return pose.last().pose();
    }

    @Test void theLeftHandMirrorsTheOneHand18Knew() {
        Plain model = new Plain() {
            @Override public Pair<? extends IBakedModel, javax.vecmath.Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
                asked = type;
                return Pair.of(this, null);
            }
        };
        near(-.283F, -.200F, 0, corner(drawn(model, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, true), -.5F), "right hand");
        // the mirrored transform of the mirrored corner
        near(.283F, -.200F, 0, drawn(model, ItemDisplayContext.FIRST_PERSON_LEFT_HAND, true, true).transformPosition(new Vector3f(.5F, -.5F, -.5F)), "left hand");
        assertEquals(ItemCameraTransforms.TransformType.FIRST_PERSON_RIGHT_HAND, model.asked);
        near(-.5F, -.5F, -.5F, corner(drawn(model, ItemDisplayContext.FIRST_PERSON_LEFT_HAND, true, false), -.5F), "a model of 1.12");
        assertEquals(ItemCameraTransforms.TransformType.FIRST_PERSON_LEFT_HAND, model.asked);
    }

    private static Plain with(ItemTransformVec3f third) {
        ItemTransformVec3f none = ItemTransformVec3f.DEFAULT;
        ItemCameraTransforms all = new ItemCameraTransforms(third, third, none, none, none, none, none, none);
        return new Plain() {
            @Override public ItemCameraTransforms getItemCameraTransforms() { return all; }
        };
    }

    /** A mod that reads its model file itself and hands its transforms out as a map: the file was rewritten when it was read. */
    @Test void theNumbersOfAFileAreNotRewrittenAgain() {
        var file = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock.deserialize(
                "{\"elements\":[],\"display\":{\"firstperson_righthand\":{\"rotation\":[0,45,0],\"translation\":[1,3,0],\"scale\":[0.68,0.68,0.68]}}}");
        var map = legacyconnector.v1_12_2.net.minecraftforge.client.model.PerspectiveMapWrapper.getTransforms(file.getAllTransforms());
        Plain model = new Plain() {
            @Override public Pair<? extends IBakedModel, javax.vecmath.Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
                return legacyconnector.v1_12_2.net.minecraftforge.client.model.PerspectiveMapWrapper.handlePerspective(this, map, type);
            }
        };
        Matrix4f m = drawn(model, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, true);
        assertEquals(.68F, m.transformDirection(new Vector3f(1, 0, 0)).length(), 0.002F);
        near(1 / 16F, 3 / 16F, 0, m.transformPosition(new Vector3f()), "the middle");
    }

    @Test void theGamesNumbersAreNotRewrittenAgain() {
        var game = new net.minecraft.client.renderer.block.model.ItemTransform(new Vector3f(75, 45, 0), new Vector3f(0, 2.5F / 16, 0), new Vector3f(.375F, .375F, .375F));
        Matrix4f plain = drawn(with(ItemTransformVec3f.mcc$of(game)), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, false);
        Vector3f e = corner(plain, .5F);
        near(e.x, e.y, e.z, corner(drawn(with(ItemTransformVec3f.mcc$of(game)), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, true), .5F), "the game's numbers");
        // numbers of the mod's own right after are rewritten: stone's, which 1.8 gave in the order y, x, z
        CodeModels18.ask();
        Matrix4f own = new TRSRTransformation(CodeModels18.transform(numbers(json(STONE)), true).getMatrix()).mcc$joml();
        Vector3f o = corner(old(json(STONE)), .5F);
        near(o.x, o.y, o.z, corner(own, .5F), "the mod's numbers");
        assertEquals(false, CodeModels18.gaveGames());
    }
}
