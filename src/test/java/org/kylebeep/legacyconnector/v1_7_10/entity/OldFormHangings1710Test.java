package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/** Frames and paintings of a saved building hang where they hung: from a file of the old game, and from a copy a mod made in a world of its own. */
class OldFormHangings1710Test {
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void fresh() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        org.kylebeep.legacyconnector.Allocated.set(level, BlocksLevel.class, "registries", org.kylebeep.legacyconnector.PicturesForTests.world(Map.of()));
        world = World.mcc$wrap(level);
    }

    private HangingEntity made(NBTTagCompound tag) {
        var made = EntityList.createEntityFromNBT(tag, world);
        assertNotNull(made);
        return assertInstanceOf(HangingEntity.class, made.mcc$entity);
    }

    private static NBTTagCompound tag(String s) throws Exception {
        return new NBTTagCompound(TagParser.parseTag(s));
    }

    /** What its own world's one saves of it. */
    private static NBTTagCompound copied(NBTTagCompound tag) {
        var own = EntityList.createEntityFromNBT(tag, new OwnWorld1710.Building());
        assertNotNull(own);
        assertNull(own.mcc$entity);
        var saved = new NBTTagCompound();
        assertTrue(own.writeToNBTOptional(saved));
        return saved;
    }

    private static String where(HangingEntity e) {
        return e.getDirection() + " " + e.getPos().toShortString() + (e instanceof ItemFrame f ? " " + f.getItem().getCount() + "x" + f.getItem().is(Items.DIAMOND) + " " + f.getRotation() : "");
    }

    /** A wall at 4 70 -3, and something on each of its four sides. */
    private void hang(String id, java.util.function.BiFunction<Direction, BlockPos, String> old) throws Exception {
        var wall = new BlockPos(4, 70, -3);
        List<String> expected = new ArrayList<>(), fromOld = new ArrayList<>(), oldCopied = new ArrayList<>(), todayCopied = new ArrayList<>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = wall.relative(side);
            boolean frame = id.endsWith("item_frame");
            String place = ",TileX:" + at.getX() + ",TileY:" + at.getY() + ",TileZ:" + at.getZ() + ",Pos:[" + (at.getX() + 0.5) + "," + (at.getY() + 0.5) + "," + (at.getZ() + 0.5) + "]";
            String today = "{id:\"minecraft:" + id + "\"" + place + (frame ? ",Facing:" + side.get3DDataValue() + "b,Item:{id:\"minecraft:diamond\",count:1},ItemRotation:3b,Invisible:0b,Fixed:0b}"
                    : ",facing:" + side.get2DDataValue() + "b,variant:\"minecraft:kebab\"}");
            expected.add(side + " " + at.toShortString() + (frame ? " 1xtrue 3" : ""));
            String was = old.apply(side, wall);
            fromOld.add(where(made(tag(was))));
            oldCopied.add(where(made(copied(tag(was)))));
            Entity view = EntityList.createEntityFromNBT(tag(today), world);
            assertEquals(expected.get(expected.size() - 1), where((HangingEntity) view.mcc$entity), "the game's own reading");
            var saved = new NBTTagCompound();
            view.writeToNBT(saved);
            saved.setString("id", EntityList.getEntityString(view));
            todayCopied.add(where(made(copied(saved))));
            view.readFromNBT(saved);
            assertEquals(expected.get(expected.size() - 1), where((HangingEntity) view.mcc$entity), "its own save read again");
        }
        // a quarter of 1.7.10 is two of today's eighths
        var ofOld = expected.stream().map(s -> s.endsWith("xtrue 3") ? s.substring(0, s.length() - 1) + 6 : s).toList();
        assertAll(() -> assertEquals(ofOld, fromOld, "from a file of the old game"), () -> assertEquals(ofOld, oldCopied, "from a copy of that"),
                () -> assertEquals(expected, todayCopied, "from a copy of one that hangs here"));
    }

    /** 1.7.10 wrote the block it hangs on, and the side in two ways. */
    private static String old(String id, String more, Direction side, BlockPos wall) {
        int dir = side.get2DDataValue();
        return "{id:\"" + id + "\",TileX:" + wall.getX() + ",TileY:" + wall.getY() + ",TileZ:" + wall.getZ() + ",Direction:" + dir + "b,Dir:" + (dir == 0 ? 2 : dir == 2 ? 0 : dir) + "b" + more + "}";
    }

    /** A glowing one is a frame there, and glows again. */
    @Test
    void glowingFrames() throws Exception {
        var view = EntityList.createEntityFromNBT(tag("{id:\"minecraft:glow_item_frame\",TileX:4,TileY:70,TileZ:-3,Pos:[4.5d,70.5d,-2.5d],Facing:5b,"
                + "Item:{id:\"minecraft:diamond\",count:1},ItemRotation:3b,Invisible:0b,Fixed:0b}"), world);
        var saved = new NBTTagCompound();
        view.writeToNBT(saved);
        saved.setString("id", EntityList.getEntityString(view));
        var back = made(copied(saved));
        assertEquals(net.minecraft.world.entity.EntityType.GLOW_ITEM_FRAME, back.getType());
        assertEquals("east 4, 70, -3 1xtrue 3", where(back));
    }

    @Test
    void frames() throws Exception {
        hang("item_frame", (side, wall) -> old("ItemFrame", ",Item:{id:264s,Count:1b,Damage:0s},ItemRotation:3b,ItemDropChance:1f", side, wall));
    }

    /** 1.6 and older saved every minecart under one id, and what it is as its type. */
    @Test
    void minecartsOfOneId() throws Exception {
        var kinds = List.of(net.minecraft.world.entity.EntityType.MINECART, net.minecraft.world.entity.EntityType.CHEST_MINECART, net.minecraft.world.entity.EntityType.FURNACE_MINECART);
        for (int type = 0; type < 3; type++) {
            var tag = tag("{id:\"Minecart\",Type:" + type + ",Pos:[4.5d,70.5d,-2.5d]" + (type == 1 ? ",Items:[{Slot:2b,id:264s,Count:5b,Damage:0s}]" : "") + "}");
            var made = EntityList.createEntityFromNBT(tag, world);
            assertNotNull(made);
            assertEquals(kinds.get(type), made.mcc$entity.getType());
            assertFalse(tag.hasKey("Type"));
            if (type == 1) assertEquals("5 minecraft:diamond", ((net.minecraft.world.Container) made.mcc$entity).getItem(2).toString());
        }
    }

    /** Neither old version had one there: the mod's own world sees it facing south, and it comes back as it was. */
    @Test
    void framesOnTheFloorAndTheCeiling() throws Exception {
        for (Direction side : Direction.Plane.VERTICAL) {
            var view = EntityList.createEntityFromNBT(tag("{id:\"minecraft:item_frame\",TileX:4,TileY:70,TileZ:-3,Pos:[4.5d,70.5d,-2.5d],Facing:" + side.get3DDataValue()
                    + "b,Item:{id:\"minecraft:diamond\",count:1},ItemRotation:5b,Invisible:0b,Fixed:0b}"), world);
            var saved = new NBTTagCompound();
            view.writeToNBT(saved);
            saved.setString("id", EntityList.getEntityString(view));
            assertEquals(side + " 4, 70, -3 1xtrue 5", where(made(copied(copied(saved)))));
        }
    }

    /** One the old version had under another name, and one it had not. */
    @Test
    void picturesStay() throws Exception {
        for (String picture : new String[] {"minecraft:skull_and_roses", "minecraft:aztec2", "minecraft:meditative"}) {
            var view = EntityList.createEntityFromNBT(tag("{id:\"minecraft:painting\",TileX:4,TileY:70,TileZ:-3,Pos:[4.5d,70.5d,-2.5d],facing:1b,variant:\"" + picture + "\"}"), world);
            assertEquals(picture, picture(view));
            var saved = new NBTTagCompound();
            view.writeToNBT(saved);
            view.readFromNBT(saved);
            assertEquals(picture, picture(view), "its own save read again");
            saved.setString("id", EntityList.getEntityString(view));
            assertEquals(picture, picture(EntityList.createEntityFromNBT(copied(saved), world)), "from a copy");
        }
    }

    private static String picture(Entity view) {
        return assertInstanceOf(net.minecraft.world.entity.decoration.Painting.class, view.mcc$entity).getVariant().getRegisteredName();
    }

    @Test
    void paintings() throws Exception {
        hang("painting", (side, wall) -> old("Painting", ",Motive:\"Kebab\"", side, wall));
    }
}
