package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.model.data.ModelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.IsbrhBlockModel;

/** Which cut out faces get the old limit: those with a texel their own version discarded and the plain cutout layer now keeps. */
class FaintCutoutTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void whiteStainedGlassIsFaintAndClearGlassIsNot() {
        assertTrue(FaintCutout.faint(2, 2, (x, y) -> x == 1 ? 0x66FFFFFF : 0xA3FFFFFF), "the oven window of #705: alpha 102 and 163");
        assertFalse(FaintCutout.faint(2, 2, (x, y) -> x == 1 ? 0x00FFFFFF : 0xFFFFFFFF));
        assertFalse(FaintCutout.faint(1, 1, (x, y) -> 0x80FFFFFF), "half and more was drawn");
        assertFalse(FaintCutout.faint(1, 1, (x, y) -> 0x19FFFFFF), "discarded either way");
    }

    @Test void theVersionsThatDiscardedUpToHalf() {
        for (String v : new String[] {"1.7.2", "1.7.10", "1.8.9", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5"}) assertTrue(FaintCutout.halfAlpha(v), v);
        for (String v : new String[] {"", "1.2.5", "1.6.4", "1.17.1", "1.18.2", "1.20.1"}) assertFalse(FaintCutout.halfAlpha(v), v);
    }

    private static BakedQuad quad(int colour) {
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) data[i * 8 + 3] = colour;
        return new BakedQuad(data, 7, Direction.WEST, null, true);
    }

    private static final BakedQuad FRAME = quad(-1), GLASS = quad(0xFF336699);

    private static final FaintCutout.Holes NONE = new FaintCutout.Holes(quad -> quad, quad -> false);
    /** The glass is faint and its sprite has no copy. */
    private static final FaintCutout.Holes NO_COPY = new FaintCutout.Holes(quad -> quad, quad -> quad == GLASS);

    private static List<BakedQuad> quads(RenderType type) {
        BakedModel base = (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class},
                (self, method, args) -> method.getName().equals("getQuads") ? List.of(FRAME, GLASS) : null);
        return new FaintCutout.HalfAlpha(base, NO_COPY).getQuads(null, null, RandomSource.create(1), ModelData.EMPTY, type);
    }

    @Test
    void theModernLimitFallsOnTheOldOne() {
        int alpha = FaintCutout.raised(FRAME).getVertices()[3] >>> 24;
        assertTrue(127 / 255F * (alpha / 255F) < 0.1F, "0.5 was dropped");
        assertTrue(128 / 255F * (alpha / 255F) >= 0.1F, "and what is above it drawn");
    }

    @Test
    void onlyTheGlassOfTheCutOutTypeChanges() {
        var cutOut = quads(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout());
        assertSame(FRAME, cutOut.get(0));
        BakedQuad glass = cutOut.get(1);
        for (int i = 0; i < 4; i++) assertEquals(0x33336699, glass.getVertices()[i * 8 + 3]);
        assertEquals(7, glass.materialInfo().tintIndex());
        assertEquals(Direction.WEST, glass.direction());
        assertEquals(0xFF336699, GLASS.getVertices()[3], "the model's own face is not written to");
        assertEquals(List.of(FRAME, GLASS), quads(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()));
        assertEquals(List.of(FRAME, GLASS), quads(null), "breaking particles and overlays");
    }

    private static List<BakedQuad> faces(RenderType type, boolean mippedMoves, RenderType... own) {
        return FaintCutout.faces(type, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(own), mippedMoves, NO_COPY);
    }

    /** Sodium cuts the mipped layer at a tenth: its faint faces are drawn in the plain layer, whose limit is a tenth everywhere. */
    @Test
    void withSodiumTheMippedLayersGlassMovesToThePlainOne() {
        RenderType mipped = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped(), plain = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        assertEquals(List.of(mipped), FaintCutout.layers(ChunkRenderTypeSet.of(mipped), false).asList());
        assertEquals(Set.of(plain, mipped), Set.copyOf(FaintCutout.layers(ChunkRenderTypeSet.of(mipped), true).asList()));
        assertEquals(List.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()), FaintCutout.layers(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()), true).asList());
        assertEquals(List.of(FRAME), faces(mipped, true, mipped), "never a lowered vertex alpha in this layer: without Sodium its limit is a half");
        List<BakedQuad> moved = faces(plain, true, mipped);
        assertEquals(1, moved.size());
        assertEquals(0x33336699, moved.get(0).getVertices()[3]);
        assertEquals(List.of(FRAME, GLASS), faces(mipped, false, mipped));
        assertEquals(List.of(FRAME, GLASS), faces(null, true, mipped), "items and breaking particles");
    }

    /** The copy has nothing between the two limits, so its face stays in its layer, keeps its vertex alpha and is drawn once. */
    @Test
    void aFaceWithACopyStaysInItsLayer() {
        RenderType mipped = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped(), plain = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        BakedQuad copy = new BakedQuad(GLASS.getVertices().clone(), 7, Direction.WEST, null, true, true);
        FaintCutout.Holes holes = new FaintCutout.Holes(quad -> quad == GLASS ? copy : quad, quad -> quad == GLASS);
        for (boolean sodium : new boolean[] {false, true}) {
            assertEquals(List.of(FRAME, copy), FaintCutout.faces(plain, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(plain), sodium, holes));
        }
        assertEquals(List.of(FRAME, copy), FaintCutout.faces(mipped, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(mipped), true, holes));
        assertEquals(List.of(), FaintCutout.faces(plain, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(mipped), true, holes));
        assertEquals(List.of(FRAME, copy), FaintCutout.faces(mipped, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(mipped, plain), true, holes));
        assertEquals(List.of(FRAME, GLASS), FaintCutout.faces(mipped, t -> List.of(FRAME, GLASS), () -> ChunkRenderTypeSet.of(mipped), false, holes),
                "the game's own limit in this layer is the old one");
        assertEquals(0xFF336699, copy.getVertices()[3]);
    }

    @Test
    void aModelOfBothCutOutLayersKeepsItsFacesWhereTheyAre() {
        RenderType mipped = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped(), plain = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        assertEquals(List.of(FRAME, GLASS), faces(mipped, true, mipped, plain));
        assertSame(FRAME, faces(plain, true, mipped, plain).get(0));
        assertEquals(0x33336699, faces(plain, true, mipped, plain).get(1).getVertices()[3]);
    }

    /** A mod's model that asks another model, or a wrapped one, hands on faces that were raised already. */
    @Test
    void aFaceIsRaisedOnce() {
        BakedQuad once = FaintCutout.raised(GLASS);
        assertSame(once, FaintCutout.raised(once));
    }

    @Test
    void aBlockRenderersFacesAreAskedForLater() {
        BakedModel empty = (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class},
                (self, method, args) -> method.getName().equals("getQuads") ? List.of() : null);
        assertFalse(FaintCutout.shows(empty, null, false, NONE), "no face, nothing faint");
        assertTrue(FaintCutout.shows(new IsbrhBlockModel(empty, null, 0), null, false, NONE), "it has faces only while a chunk is meshed");
    }

    /** Mods of 1.13.2 and newer are in no list of the shims' mods: they are known by the version their jar was written for. */
    @Test
    void inPlaceModsUpToOneSixteenHaveTheOldLimit() {
        Map<String, String> mods = Map.of("a", "1.13.2", "b", "1.14.4", "c", "1.15.2", "d", "1.16.5", "e", "1.17.1", "f", "1.20.1");
        for (String id : List.of("a", "b", "c", "d")) assertTrue(FaintCutout.inPlaceHalfAlpha(id, mods.keySet(), mods::get), mods.get(id));
        for (String id : List.of("e", "f")) assertFalse(FaintCutout.inPlaceHalfAlpha(id, mods.keySet(), mods::get), mods.get(id));
        assertFalse(FaintCutout.inPlaceHalfAlpha("sodium", mods.keySet(), mods::get), "a native mod");
    }

    /** A shim block's layers are known when its model is baked: only those of the cutout layers are looked at. */
    @Test
    void onlyCutOutBlocksAreLookedAt() {
        assertTrue(FaintCutout.cutOut(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()), false));
        assertTrue(FaintCutout.cutOut(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid(), legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()), true));
        assertTrue(FaintCutout.cutOut(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped()), true));
        assertFalse(FaintCutout.cutOut(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped()), false));
        assertFalse(FaintCutout.cutOut(ChunkRenderTypeSet.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid(), legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent()), true));
        for (RenderType type : List.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout(), legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid())) {
            boolean[] asked = {false};
            BakedModel model = (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class}, (self, method, args) -> {
                if (method.getName().equals("getRenderTypes")) return ChunkRenderTypeSet.of(type);
                if (!method.getName().equals("getQuads")) return null;
                asked[0] = true;
                return List.of();
            });
            FaintCutout.shows(model, null, true, NONE);
            assertEquals(type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout(), asked[0], type.toString());
        }
    }
}
