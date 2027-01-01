package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.vecmath.Vector3f;
import javax.vecmath.Vector4f;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IClip;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2's clips of an armature file, and a json model baked with a state made from one. Expected values from Forge's formulas. */
public class ModelClips1122Test {
    @BeforeAll
    public static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        // the model loader asks for the game object, which asks for the game folder
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    public static String move(String variable, String interpolation, String samples) {
        return "{'variable':'" + variable + "','type':'uniform','interpolation':'" + interpolation + "','samples':[" + samples + "]}";
    }

    public static ModelBlockAnimation armature(boolean loop, String events, String... moves) {
        return ModelBlockAnimation.mcc$read(new StringReader(("{'joints':{'arm':{'1':[1.0]}},'clips':{'c':{'loop':" + loop + ",'joint_clips':{'arm':["
                + String.join(",", moves) + "]},'events':{" + events + "}}}}").replace('\'', '"')));
    }

    private static final IJoint ARM = new ModelBlockAnimation.MBJoint("arm");

    private static TRSRTransformation at(ModelBlockAnimation a, float time) {
        return a.getClips().get("c").apply(ARM).apply(time);
    }

    private static Vector3f put(TRSRTransformation t, double x, double y, double z) {
        Vector4f p = new Vector4f((float) x / 16, (float) y / 16, (float) z / 16, 1);
        t.getMatrix().transform(p);
        return new Vector3f(p.x, p.y, p.z);
    }

    private static void near(double x, double y, double z, Vector3f got) {
        assertTrue(got.epsilonEquals(new Vector3f((float) x, (float) y, (float) z), 1.0E-5F), "wanted " + x + ", " + y + ", " + z + ", was " + got);
    }

    /** A jaw that closes by 75 degrees and lies lower: one sample that does not loop is the nearest at every time. */
    private static ModelBlockAnimation jaw() {
        return armature(false, "", move("axis_z", "nearest", "-1"), move("angle", "linear", "0,75"), move("offset_y", "nearest", "-0.46875"));
    }

    @Test
    void aJointTurnsAboutTheMiddleOfTheBlock() {
        near(0.09375, 0.0625, 0, put(at(jaw(), 0), 1.5, 8.5, 0));
        near(0.125355, 0.191426, 0, put(at(jaw(), 0.25F), 1.5, 8.5, 0));
        near(0.196724, 0.303352, 0, put(at(jaw(), 0.5F), 1.5, 8.5, 0));
        near(0.456655, 0.039872, 0, put(at(jaw(), 0.75F), 7.5, 7.5, 0));
        near(0.09375, 0.0625, 0, put(at(jaw(), 1), 1.5, 8.5, 0)); // a whole turn of the clock is its start, also without loop
    }

    @Test
    void aLoopGoesFromItsLastSampleToItsFirst() {
        var fan = armature(true, "", move("axis_y", "nearest", "1"), move("angle", "linear", "0,120,240"));
        near(0.40625, 0.21875, 0.78125, put(at(fan, 0.25F), 3.5, 3.5, 6.5)); // 90 degrees
        near(0.59375, 0.21875, 0.78125, put(at(fan, 0.5F), 6.5, 3.5, 3.5)); // 180
        near(0.78125, 0.21875, 0.40625, put(at(fan, 0.75F), 6.5, 3.5, 3.5)); // 270
        var up = armature(true, "", move("offset_y", "linear", "0,0.2,0,0.2"));
        near(0, 0.1, 0, put(at(up, 0.125F), 0, 0, 0));
        near(0, 0.1, 0, put(at(up, 0.875F), 0, 0, 0));
    }

    @Test
    void otherJointsStandStillAndAVariableComesOnce() {
        IClip clip = jaw().getClips().get("c");
        assertTrue(clip.apply(new ModelBlockAnimation.MBJoint("leg")).apply(0.3F).isIdentity());
        var twice = armature(false, "", move("angle", "linear", "0,75"), move("angle", "linear", "0,75"));
        assertThrows(IllegalArgumentException.class, () -> at(twice, 0));
    }

    @Test
    void anEventSinceTheLastTimeIsTold() {
        var a = armature(true, "'0.25':'a','0.5':'b'");
        List<String> told = new ArrayList<>();
        for (Event e : a.getClips().get("c").pastEvents(0.2F, 0.6F)) told.add(e.event() + " " + Math.round(e.offset() * 100));
        assertEquals(List.of("b 10"), told, "Forge told the latest one alone here");
        assertFalse(a.getClips().get("c").pastEvents(0.6F, 0.6F).iterator().hasNext());
        assertFalse(a.getClips().get("c").pastEvents(0.55F, 0.6F).iterator().hasNext());
        var once = armature(false, "'0.25':'a','0.5':'b'").getClips().get("c").pastEvents(0.2F, 0.6F).iterator();
        assertEquals("b", once.next().event());
        assertTrue(once.hasNext());
        Event earlier = once.next();
        assertEquals("a", earlier.event());
        assertEquals(0.35F, earlier.offset(), 1.0E-5F);
        assertFalse(once.hasNext());
    }

    @Test
    void aClipThatCannotBeReadLeavesTheOthers() {
        var a = ModelBlockAnimation.mcc$read(new StringReader(("{'joints':{'arm':{'1':[1.0]}},'clips':{'bad':{'joint_clips':{'arm':["
                + move("offsetx", "linear", "0,1") + "]}},'c':{'joint_clips':{'arm':[" + move("offset_x", "nearest", "1") + "]}}}}").replace('\'', '"')));
        assertEquals(java.util.Set.of("c"), a.getClips().keySet());
        near(1, 0, 0, put(at(a, 0), 0, 0, 0));
    }

    /** What a mod makes of a clip. */
    private static IModelState moved(ModelBlockAnimation a, float time, TRSRTransformation whole) {
        return part -> part.isEmpty() ? Optional.of(whole)
                : part.get() instanceof IJoint joint ? Optional.of(a.getClips().get("c").apply(joint).apply(time)) : Optional.empty();
    }

    @Test
    void anElementIsMovedByTheJointsThatMove() {
        var a = ModelBlockAnimation.mcc$read(new StringReader(("{'joints':{'still':{'0':[0.5]},'arm':{'0':[0.5]}},'clips':{'c':{'loop':false,'joint_clips':{'arm':["
                + move("offset_x", "nearest", "1") + "]},'events':{}}}}").replace('\'', '"')));
        near(1, 0, 0, put(a.getPartTransform(moved(a, 0, TRSRTransformation.identity()), null, 0), 0, 0, 0));
        assertNull(a.getPartTransform(moved(a, 0, TRSRTransformation.identity()), null, 1), "an element without a joint");
        assertNull(a.getPartTransform(TRSRTransformation.identity(), null, 0), "a blockstate's rotation");
    }

    private static final String MODEL = "{'textures':{'t':'test:t','particle':'test:t'},'elements':["
            + "{'from':[0,0,0],'to':[16,1,16],'faces':{'down':{'texture':'#t','cullface':'down'}}},"
            + "{'from':[0,8,0],'to':[16,9,16],'faces':{'down':{'texture':'#t','cullface':'down'}}}]}";

    public static TextureAtlasSprite sprite() throws Exception {
        var contents = Allocated.of(net.minecraft.client.renderer.texture.SpriteContents.class);
        var modern = Allocated.of(net.minecraft.client.renderer.texture.TextureAtlasSprite.class);
        Allocated.set(contents, net.minecraft.client.renderer.texture.SpriteContents.class, "width", 16);
        Allocated.set(contents, net.minecraft.client.renderer.texture.SpriteContents.class, "name", net.minecraft.resources.ResourceLocation.parse("test:t"));
        Allocated.set(contents, net.minecraft.client.renderer.texture.SpriteContents.class, "height", 16);
        Allocated.set(modern, net.minecraft.client.renderer.texture.TextureAtlasSprite.class, "contents", contents);
        return new TextureAtlasSprite("test:t") {
            @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite mcc$modern() { return modern; }
        };
    }

    /** Two flat elements, at heights 0 and 0.5; the joint {@code arm} moves the second. */
    public static ModelLoader.VanillaModelWrapper model(ModelBlockAnimation a) throws Exception {
        return new ModelLoader().new VanillaModelWrapper(new ResourceLocation("test:block/m"), ModelBlock.deserialize(new StringReader(MODEL.replace('\'', '"'))), false, a);
    }

    private static IBakedModel bake(ModelBlockAnimation a, IModelState state) throws Exception {
        var model = model(a);
        var sprite = sprite();
        assertNotNull(model.getClip("c").orElse(null));
        assertTrue(model.getClip("d").isEmpty());
        return model.bake(state, DefaultVertexFormats.ITEM, name -> sprite);
    }

    public static List<Float> heights(List<BakedQuad> quads) {
        return quads.stream().map(q -> Math.round(Float.intBitsToFloat(q.getVertexData()[1]) * 1.0E4F) / 1.0E4F).toList();
    }

    @Test
    void onlyTheMovedElementLeavesItsPlaceAndItsSide() throws Exception {
        var a = armature(false, "", move("offset_y", "nearest", "-0.4375"), move("offset_x", "nearest", "0.1"));
        var still = bake(a, TRSRTransformation.identity());
        assertEquals(List.of(0.0F, 0.5F), heights(still.getQuads(null, EnumFacing.DOWN, 0)));
        var moved = bake(a, moved(a, 0, TRSRTransformation.identity()));
        assertEquals(List.of(0.0F), heights(moved.getQuads(null, EnumFacing.DOWN, 0)));
        assertEquals(List.of(0.0625F), heights(moved.getQuads(null, null, 0)), "off the grid: no longer hidden by the block below");
    }

    @Test
    void aTurnedBlockTurnsTheMovedElement() throws Exception {
        var a = armature(false, "", move("offset_y", "nearest", "-1"));
        var moved = bake(a, moved(a, 0, new TRSRTransformation(ModelRotation.X90_Y0)));
        assertEquals(EnumFacing.SOUTH, new TRSRTransformation(ModelRotation.X90_Y0).rotate(EnumFacing.DOWN));
        var sides = moved.getQuads(null, EnumFacing.SOUTH, 0);
        assertEquals(2, sides.size(), "a move by whole blocks keeps the side");
        // down becomes south: a block down before the turn is a block south after it
        assertEquals(1.0F, Float.intBitsToFloat(sides.get(0).getVertexData()[2]), 1.0E-4F);
        assertEquals(1.5F, Float.intBitsToFloat(sides.get(1).getVertexData()[2]), 1.0E-4F);
    }
}
