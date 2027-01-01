package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnWorld1122;

/**
 * The game's mobs saved as 1.12.2 wrote them: in a file of that game, and by one that a mod made in a World of its own (a building's file). Made from either,
 * everything of them is there again, under the names of today.
 */
class OldFormMobs1122Test {
    private static final String OWNER = "6c1f3c52-6d0c-4f0e-9a51-0d6f5c9d2a11";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Made from the tag itself, and from what its copy in a mod's own world saved. */
    private static List<Entity> both(String tag) throws Exception {
        var old = new NBTTagCompound(TagParser.parseTag(tag));
        var world = new World(BlocksLevel.of(Map.of()).withWorldData().withServer()) {};
        var copy = EntityList.createEntityFromNBT(old, new OwnWorld1122.Building());
        assertNotNull(copy, "a mod's own world has it too");
        assertNull(copy.mcc$entity);
        var saved = new NBTTagCompound();
        assertTrue(copy.writeToNBTOptional(saved));
        var made = List.of(EntityList.createEntityFromNBT(old, world), EntityList.createEntityFromNBT(saved, world));
        for (Entity e : made) assertNotNull(e.mcc$entity);
        return made;
    }

    @Test
    void aDonkeyHasItsChestAndOwner() throws Exception {
        for (String id : new String[] {"donkey", "mule"}) {
            for (Entity e : both("{id:\"minecraft:" + id + "\",Tame:1b,Temper:40,OwnerUUID:\"" + OWNER + "\",ChestedHorse:1b,SaddleItem:{id:\"minecraft:saddle\",Count:1b,Damage:0s},"
                    + "Items:[{Slot:2b,id:\"minecraft:diamond\",Count:5b,Damage:0s},{Slot:16b,id:\"minecraft:stick\",Count:7b,Damage:0s}]}")) {
                var modern = assertInstanceOf(AbstractChestedHorse.class, e.mcc$entity);
                assertEquals(id, modern.getType().toShortString());
                assertTrue(modern.isTamed());
                assertEquals(40, modern.getTemper());
                assertNotNull(modern.getOwnerUUID(), "its owner");
                assertEquals(OWNER, modern.getOwnerUUID().toString());
                assertTrue(modern.isSaddled());
                assertTrue(modern.hasChest());
                assertSame(Items.DIAMOND, modern.getInventory().getItem(1).getItem());
                assertEquals(5, modern.getInventory().getItem(1).getCount());
                assertEquals(7, modern.getInventory().getItem(15).getCount());
            }
        }
    }

    @Test
    void aHorseHasItsArmourLooksAndOwner() throws Exception {
        for (Entity e : both("{id:\"minecraft:horse\",Tame:1b,Variant:515,OwnerUUID:\"" + OWNER + "\",ArmorItem:{id:\"minecraft:iron_horse_armor\",Count:1b,Damage:0s}}")) {
            var modern = assertInstanceOf(Horse.class, e.mcc$entity);
            assertEquals(OWNER, String.valueOf(modern.getOwnerUUID()));
            assertSame(Items.IRON_HORSE_ARMOR, modern.getBodyArmorItem().getItem());
            assertEquals(515, ((legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse) e).getHorseVariant());
        }
    }

    @Test
    void aWolfKnowsItsOwner() throws Exception {
        for (Entity e : both("{id:\"minecraft:wolf\",OwnerUUID:\"" + OWNER + "\",Sitting:1b,CollarColor:11b,Angry:0b}")) {
            var modern = assertInstanceOf(Wolf.class, e.mcc$entity);
            assertEquals(OWNER, String.valueOf(modern.getOwnerUUID()));
            assertTrue(modern.isTame());
            assertTrue(modern.isOrderedToSit());
            assertFalse(modern.isAngry());
        }
    }

    @Test
    void theAngryOnes() throws Exception {
        for (Entity e : both("{id:\"minecraft:wolf\",OwnerUUID:\"\",Angry:1b}")) assertTrue(((Wolf) e.mcc$entity).isAngry());
        for (Entity e : both("{id:\"minecraft:zombie_pigman\",Anger:321s}")) assertEquals(321, ((ZombifiedPiglin) e.mcc$entity).getRemainingPersistentAngerTime());
    }

    @Test
    void whatIsCarriedAndWhatFalls() throws Exception {
        for (Entity e : both("{id:\"minecraft:enderman\",carried:\"minecraft:grass\",carriedData:0s}")) assertEquals("Block{minecraft:grass_block}", ((EnderMan) e.mcc$entity).getCarriedBlock() instanceof net.minecraft.world.level.block.state.BlockState held ? held.getBlock().toString() : "nothing");
        for (Entity e : both("{id:\"minecraft:enderman\"}")) assertNull(((EnderMan) e.mcc$entity).getCarriedBlock());
        for (Entity e : both("{id:\"minecraft:falling_block\",Block:\"minecraft:anvil\",Data:4b,Time:3,DropItem:1b}")) {
            var falling = assertInstanceOf(FallingBlockEntity.class, e.mcc$entity);
            assertTrue(falling.getBlockState().getBlock() instanceof AnvilBlock);
            assertTrue(falling.getBlockState().is(Blocks.CHIPPED_ANVIL));
            assertEquals(3, falling.time);
        }
    }

    @Test
    void aVillagersJob() throws Exception {
        for (Entity e : both("{id:\"minecraft:villager\",Profession:1,ProfessionName:\"minecraft:librarian\",Career:1,CareerLevel:1}")) {
            assertEquals(VillagerProfession.LIBRARIAN, ((Villager) e.mcc$entity).getVillagerData().getProfession());
        }
    }

    @Test
    void aFrameAndACart() throws Exception {
        for (Entity e : both("{id:\"minecraft:item_frame\",TileX:4,TileY:70,TileZ:-3,Facing:1b,Item:{id:\"minecraft:diamond\",Count:1b,Damage:0s},ItemRotation:3b}")) {
            assertSame(Items.DIAMOND, assertInstanceOf(ItemFrame.class, e.mcc$entity).getItem().getItem());
        }
        for (Entity e : both("{id:\"minecraft:chest_minecart\",Items:[{Slot:26b,id:\"minecraft:stick\",Count:9b,Damage:0s}]}")) {
            assertEquals(EntityType.CHEST_MINECART, e.mcc$entity.getType());
            assertEquals(9, ((net.minecraft.world.Container) e.mcc$entity).getItem(26).getCount());
        }
    }

    /** Today's save has both names where a mod asked for it: the present one counts. */
    @Test
    void whatWasSavedTodayCounts() throws Exception {
        var tag = new NBTTagCompound(TagParser.parseTag("{id:\"minecraft:zombie_pigman\",Anger:321s,AngerTime:12}"));
        var pigman = EntityList.createEntityFromNBT(tag, new World(BlocksLevel.of(Map.of()).withWorldData().withServer()) {});
        assertEquals(12, ((ZombifiedPiglin) pigman.mcc$entity).getRemainingPersistentAngerTime());
    }

    /** As a soul vial does it: the mob's save with the id of its kind. */
    @Test
    void aCaughtDonkeyHasItsChestAndOwner() throws Exception {
        var world = new World(BlocksLevel.of(Map.of()).withWorldData().withServer()) {};
        for (String kind : new String[] {"donkey", "mule"}) {
            var start = new NBTTagCompound();
            start.setString("id", "minecraft:" + kind);
            var mob = EntityList.createEntityFromNBT(start, world);
            var wild = assertInstanceOf(AbstractChestedHorse.class, mob.mcc$entity);
            wild.setTamed(true);
            wild.setOwnerUUID(java.util.UUID.fromString(OWNER));
            assertTrue(wild.getSlot(499).set(new net.minecraft.world.item.ItemStack(Items.CHEST)));
            assertTrue(wild.getSlot(500).set(new net.minecraft.world.item.ItemStack(Items.DIAMOND, 5)));
            var tag = new NBTTagCompound();
            mob.writeToNBT(tag);
            tag.setString("id", EntityList.getKey(mob).toString());
            var modern = assertInstanceOf(AbstractChestedHorse.class, EntityList.createEntityFromNBT(tag, world).mcc$entity);
            assertEquals(kind, modern.getType().toShortString());
            assertEquals(OWNER, String.valueOf(modern.getOwnerUUID()));
            assertTrue(modern.hasChest());
            assertEquals(5, modern.getSlot(500).get().getCount());
        }
    }

    /** As Schematica saves a building: today's save, made again in the mod's own world and saved from there. */
    @Test
    void aBuildingsDonkeyHasItsChestAndOwner() throws Exception {
        var world = new World(BlocksLevel.of(Map.of()).withWorldData().withServer()) {};
        for (String kind : new String[] {"donkey", "mule"}) {
            var mob = EntityList.createEntityFromNBT(new NBTTagCompound(TagParser.parseTag("{id:\"minecraft:" + kind + "\",Tame:1b,Temper:40,Owner:[I;1,2,3,4],ChestedHorse:1b,"
                    + "SaddleItem:{id:\"minecraft:saddle\",count:1},Items:[{Slot:0b,id:\"minecraft:diamond\",count:5},{Slot:14b,id:\"minecraft:stick\",count:7}]}")), world);
            var saved = new NBTTagCompound();
            assertTrue(mob.writeToNBTOptional(saved));
            var own = EntityList.createEntityFromNBT(saved, new OwnWorld1122.Building());
            assertNull(own.mcc$entity);
            saved = new NBTTagCompound();
            assertTrue(own.writeToNBTOptional(saved));
            var modern = assertInstanceOf(AbstractChestedHorse.class, EntityList.createEntityFromNBT(saved, world).mcc$entity);
            assertEquals(kind, modern.getType().toShortString());
            assertEquals("00000001-0000-0002-0000-000300000004", String.valueOf(modern.getOwnerUUID()));
            assertTrue(modern.isSaddled());
            assertEquals(5, modern.getInventory().getItem(1).getCount());
            assertEquals(7, modern.getInventory().getItem(15).getCount());
        }
    }
}
