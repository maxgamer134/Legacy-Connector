package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockButton;
import legacyconnector.v1_7_10.net.minecraft.block.BlockCake;
import legacyconnector.v1_7_10.net.minecraft.block.BlockCarpet;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDaylightDetector;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPortal;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSnow;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTrapDoor;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.Assets1710;

/**
 * Mods' blocks that only inherit their shape from the game's class (NC-1: a trapdoor was drawn shut in every state). The boxes are those of the 1.7.10
 * classes: BlockTrapDoor.func_150117_b, BlockButton.func_150043_b, BlockBasePressurePlate.func_150063_b, BlockCake and BlockSnow.func_150154_b.
 */
class StateShapes1710Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    private static final class Trapdoor extends BlockTrapDoor {
        Trapdoor() {
            super(Material.wood);
        }
    }

    private static final class Button extends BlockButton {
        Button() {
            super(true);
        }
    }

    private static final class Plate extends BlockPressurePlate {
        Plate() {
            super("plate", Material.wood, BlockPressurePlate.Sensitivity.everything);
        }
    }

    private static final class Cake extends BlockCake {
    }

    private static final class Snow extends BlockSnow {
    }

    private static final class Carpet extends BlockCarpet {
    }

    private static final class Detector extends BlockDaylightDetector {
    }

    private static final class Portal extends BlockPortal {
    }

    /** A mod's class with a rule of its own is asked at every place, as before. */
    private static final class OwnRule extends BlockTrapDoor {
        OwnRule() {
            super(Material.wood);
        }

        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            setBlockBounds(0, 0, 0, 1, 0.5F, 1);
        }
    }

    private static final class Plain extends Block {
        Plain() {
            super(Material.rock);
        }
    }

    private static final double T = 3; // 3/16

    /** The element of the model a metadata shows, as the game reads it: blockstate file, variant, model file. */
    private static JsonObject shown(Block block, int meta) throws Exception {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var write = Assets1710.class.getDeclaredMethod("writeBlockModels", Block.class, ResourceLocation.class, boolean.class, Map.class);
        write.setAccessible(true);
        write.invoke(null, block, ResourceLocation.parse("shapes:thing"), false, out);
        JsonObject state = json(out, "assets/shapes/blockstates/thing.json");
        String model = state.getAsJsonObject("variants").getAsJsonObject("meta=" + meta).get("model").getAsString();
        return json(out, "assets/shapes/models/" + model.substring("shapes:".length()) + ".json");
    }

    private static JsonObject json(Map<String, Supplier<byte[]>> out, String path) {
        assertTrue(out.containsKey(path), path + " in " + out.keySet());
        return JsonParser.parseString(new String(out.get(path).get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static void box(Block block, int meta, double... box) throws Exception {
        JsonObject model = shown(block, meta);
        String what = block.getClass().getSimpleName() + " " + meta;
        assertTrue(model.has("elements"), what + " is a full cube");
        JsonObject element = model.getAsJsonArray("elements").get(0).getAsJsonObject();
        double[] shown = new double[6];
        for (int i = 0; i < 3; i++) {
            shown[i] = element.getAsJsonArray("from").get(i).getAsDouble();
            shown[i + 3] = element.getAsJsonArray("to").get(i).getAsDouble();
        }
        assertArrayEquals(box, shown, 1e-4, what);
    }

    @Test
    void aTrapdoorIsShownShutAndOpenInBothHalvesOnAllSides() throws Exception {
        Block b = new Trapdoor();
        for (int side = 0; side < 4; side++) {
            box(b, side, 0, 0, 0, 16, T, 16);
            box(b, side | 8, 0, 16 - T, 0, 16, 16, 16);
        }
        for (int half : new int[] {0, 8}) {
            box(b, 4 | half, 0, 0, 16 - T, 16, 16, 16);
            box(b, 5 | half, 0, 0, 0, 16, 16, T);
            box(b, 6 | half, 16 - T, 0, 0, 16, 16, 16);
            box(b, 7 | half, 0, 0, 0, T, 16, 16);
        }
    }

    @Test
    void aButtonIsOnItsWallAndGoesInWhenPressed() throws Exception {
        Block b = new Button();
        for (int pressed : new int[] {0, 8}) {
            double deep = pressed == 0 ? 2 : 1;
            box(b, 1 | pressed, 0, 6, 5, deep, 10, 11);
            box(b, 2 | pressed, 16 - deep, 6, 5, 16, 10, 11);
            box(b, 3 | pressed, 5, 6, 0, 11, 10, deep);
            box(b, 4 | pressed, 5, 6, 16 - deep, 11, 10, 16);
        }
    }

    @Test
    void platesSnowAndCakeFollowTheirMetadata() throws Exception {
        Block plate = new Plate(), snow = new Snow(), cake = new Cake();
        box(plate, 0, 1, 0, 1, 15, 1, 15);
        box(plate, 1, 1, 0, 1, 15, 0.5, 15);
        for (int layers = 0; layers < 7; layers++) box(snow, layers, 0, 0, 0, 16, 2 * (layers + 1), 16);
        for (int bites = 0; bites < 6; bites++) box(cake, bites, 1 + 2 * bites, 0, 1, 15, 8, 15);
        box(new Carpet(), 3, 0, 0, 0, 16, 1, 16);
        box(new Detector(), 5, 0, 0, 0, 16, 6, 16);
    }

    @Test
    void theModelsLeaveTheBlockItsBounds() throws Exception {
        Block b = new Trapdoor();
        shown(b, 4);
        assertEquals(0, b.getBlockBoundsMinZ());
        assertEquals(1, b.getBlockBoundsMaxY());
    }

    /** RenderBlocks.renderFaceXPos: the edge of a trapdoor open to the south has the texels 13 to 16, its bottom those of its place seen from above. */
    @Test
    void aSideShowsTheTexelsOfItsOwnPlace() throws Exception {
        JsonObject faces = shown(new Trapdoor(), 4).getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        texels(faces, "east", 13, 0, 16, 16);
        texels(faces, "west", 13, 0, 16, 16);
        texels(faces, "up", 0, 13, 16, 16);
        texels(faces, "down", 0, 16, 16, 13);
        texels(faces, "north", 0, 0, 16, 16);
    }

    private static void texels(JsonObject faces, String side, double... want) {
        JsonArray uv = faces.getAsJsonObject(side).getAsJsonArray("uv");
        assertNotNull(uv, side + " names no texels");
        double[] got = new double[4];
        for (int i = 0; i < 4; i++) got[i] = uv.get(i).getAsDouble();
        assertArrayEquals(want, got, 1e-4, side);
    }

    @Test
    void onlyWhatLooksAroundIsDrawnByPlace() {
        for (Block b : new Block[] {new Trapdoor(), new Button(), new Plate(), new Snow(), new Cake(), new Carpet(), new Detector(), new Plain()}) {
            assertNull(VanillaBlockRenderers.forBlock(b, 0), b.getClass().getSimpleName() + " has a model per state");
        }
        assertNotNull(VanillaBlockRenderers.forBlock(new Portal(), 0), "a portal looks at the portals beside it");
        assertNotNull(VanillaBlockRenderers.forBlock(new OwnRule(), 0));
    }

    /** BlockTrapDoor.func_149683_g: the plate of the item is in the middle of its place. */
    @Test
    void theItemOfATrapdoorIsAPlateInTheMiddle() {
        Block b = new Trapdoor();
        b.setBlockBoundsForItemRender();
        assertEquals(0.40625, b.getBlockBoundsMinY(), 1e-6);
        assertEquals(0.59375, b.getBlockBoundsMaxY(), 1e-6);
    }
}
