package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's stairs asked the block they are made of for the icon of each side of the world; in a hand, of each side of the boxes renderBlockAsItem drew. */
class StairsSides1710Test {
    private static final String[] FACES = {"m:bottom", "m:top", "m:north", "m:south", "m:west", "m:east"};

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void everySideOfTheWorldHasItsOwnPicture() {
        for (int meta = 0; meta < 8; meta++) {
            var turn = BlockModelRotation.by((meta & 4) != 0 ? 180 : 0, new int[] {0, 180, 90, 270}[meta & 3]).getRotation(); // the variant's
            String[] model = Assets1710.stairsSides(FACES, meta);
            for (Direction side : Direction.values())
                assertEquals(FACES[turn.rotateTransform(side).get3DDataValue()], model[side.get3DDataValue()], "metadata " + meta + ", the model's " + side);
        }
    }

    /** The hands turn the model a quarter about y (glRotatef(90)), which brings its high eastern half to the north, where the old boxes had it. */
    @Test
    void theItemToo() {
        var turn = new Matrix4f().rotateY((float) Math.toRadians(90));
        String[] model = Assets1710.stairsItemSides(FACES);
        assertEquals(Direction.NORTH, turned(turn, Direction.EAST));
        for (Direction side : Direction.values()) assertEquals(FACES[turned(turn, side).get3DDataValue()], model[side.get3DDataValue()], "the model's " + side);
    }

    private static Direction turned(Matrix4f turn, Direction side) {
        Vector3f to = turn.transformDirection(new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ()));
        return Direction.getNearest(to.x, to.y, to.z);
    }

    @Test
    void theShapeIsTheGamesOwn() throws Exception {
        JsonObject own = Assets1710.stairsModel(FACES, "m:north");
        JsonObject games;
        try (var in = net.minecraft.world.level.block.Block.class.getResourceAsStream("/assets/minecraft/models/block/stairs.json")) {
            games = JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject();
        }
        String ours = own.getAsJsonArray("elements").toString().replaceAll("#(north|south|west|east)", "#side");
        assertEquals(JsonParser.parseString(ours.replace(".0", "")), games.getAsJsonArray("elements"));
        assertEquals("m:west", own.getAsJsonObject("textures").get("west").getAsString());

        JsonObject alike = Assets1710.stairsModel(new String[] {"m:a", "m:b", "m:c", "m:c", "m:c", "m:c"}, "m:c");
        assertFalse(alike.has("elements"), "sides that are alike: the game's model");
        assertTrue(alike.getAsJsonObject("textures").has("side"));
    }

    /** What a renderer of a mod gets that draws a block's item in its own space: renderBlockAsItem's quarter turn, for the types it turned. */
    @Test
    void theQuarterTurnOfABlockAnywhere() {
        assertEquals(90.0F, HeldDisplay1710.turn(typed(0)));
        assertEquals(90.0F, HeldDisplay1710.turn(typed(10)), "the boxes were not turned; the model of today is, by a quarter");
        assertEquals(0.0F, HeldDisplay1710.turn(typed(11)), "a fence");
        assertEquals(0.0F, HeldDisplay1710.turn(typed(13)), "a cactus");
        assertEquals(270.0F, HeldDisplay1710.turn(legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace), "its item faces north today, it was south");
    }

    private static legacyconnector.v1_7_10.net.minecraft.block.Block typed(int type) {
        return new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood) {
            @Override
            public int getRenderType() {
                return type;
            }
        };
    }
}
