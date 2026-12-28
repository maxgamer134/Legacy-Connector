package org.kylebeep.legacyconnector.compat.backport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.core.flags.Flags;

/** Mobs and stacks saved with the copies of a back-port mod, opened with the copies off. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BackportEntitiesTest {
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void game() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @BeforeEach
    void open() throws Exception {
        Flags.BACKPORT_COPIES.set("etfuturum");
        BackportWorlds.opened(tag("{names:{'1.7.10':{block:[{K:'etfuturum:concrete'},{K:'etfuturum:beehive'},{K:'etfuturum:banner'}],item:["
                + "{K:'etfuturum:tipped_arrow'},{K:'etfuturum:tipped_arrow_8194',N:'etfuturum:tipped_arrow',M:8194},{K:'etfuturum:lingering_potion'},"
                + "{K:'etfuturum:banner'},{K:'etfuturum:orange_banner',N:'etfuturum:banner',M:1},{K:'etfuturum:beehive'},{K:'etfuturum:netherite_sword'},"
                + "{K:'etfuturum:lime_concrete',N:'etfuturum:concrete',M:5},{K:'etfuturum:end_crystal'},{K:'etfuturum:shulker_box'}]}}}"));
    }

    @AfterEach
    void close() {
        Flags.BACKPORT_COPIES.clear();
        BackportWorlds.opened(new CompoundTag());
    }

    private static CompoundTag tag(String text) throws Exception {
        return TagParser.parseCompoundFully(text);
    }

    private static CompoundTag walked(String text) throws Exception {
        CompoundTag t = tag(text);
        BackportItems.walk(t, registries);
        return t;
    }

    private static net.minecraft.world.item.ItemStack stack(String text) throws Exception {
        return org.kylebeep.legacyconnector.core.OldStacks.parse(registries, walked(text)).orElseThrow();
    }

    @Test
    void everyEntityHasATypeOfTheGame() {
        // the names the mod registers (CommonProxy.registerEntities); its fireproof item stays registered, the seat is part of the game's boat
        for (String name : List.of("rabbit", "wooden_armorstand", "endermite", "tipped_arrow", "husk", "stray", "lingering_potion", "lingering_effect", "villager_zombie",
                "end_crystal", "ender_dragon", "snow_golem", "brown_mooshroom", "new_boat", "chest_boat", "shulker", "shulker_candy", "boosting_firework_rocket", "bee", "fox")) {
            String to = BackportEntities.id("etfuturum:" + name);
            assertTrue(to.startsWith("minecraft:") && BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(to)), name + " -> " + to);
        }
        assertEquals("minecraft:cow", BackportEntities.id("minecraft:cow"));
        assertEquals("etfuturum:fireproof_item", BackportEntities.id("etfuturum:fireproof_item"));
    }

    @Test
    void aFoxKeepsItsColourAndWhomItTrusts() throws Exception {
        CompoundTag fox = walked("{id:'etfuturum:fox',Air:300s,Health:9f,Type:'snow',Sleeping:1b,Sitting:0b,Crouching:0b,FollowOwner:1b,Trusted:['00000000-0000-0001-0000-000000000002','']}");
        assertEquals("minecraft:fox snow true", fox.getStringOr("id", "") + " " + fox.getStringOr("Type", "") + " " + fox.getBooleanOr("Sleeping", false));
        ListTag trusted = org.kylebeep.legacyconnector.core.OldNbt.list(fox, "Trusted", Tag.TAG_INT_ARRAY);
        assertEquals(1, trusted.size());
        assertEquals(new UUID(1, 2), org.kylebeep.legacyconnector.core.OldNbt.uuid(trusted.get(0)));
    }

    @Test
    void aMobKeepsItsDataUnderTheGamesNames() throws Exception {
        CompoundTag bee = walked("{id:'etfuturum:bee',Air:300s,Health:7f,HivePos:{X:1,Y:70,Z:-3},FlowerPos:{X:4,Y:71,Z:5},Anger:200,HurtBy:'00000000-0000-0001-0000-000000000002',HasNectar:1b,"
                + "attributes:[{id:'minecraft:generic.max_health',base:10d},{id:'minecraft:generic.flying_speed',base:0.4d}]}");
        assertEquals("minecraft:bee", bee.getStringOr("id", ""));
        assertEquals(new BlockPos(1, 70, -3), NbtUtils.readBlockPos(bee, "hive_pos").orElseThrow());
        assertEquals(new BlockPos(4, 71, 5), NbtUtils.readBlockPos(bee, "flower_pos").orElseThrow());
        assertEquals(200, bee.getIntOr("AngerTime", 0));
        assertEquals(new UUID(1, 2), org.kylebeep.legacyconnector.core.OldNbt.uuid(bee, "AngryAt"));
        assertEquals(7F, bee.getFloatOr("Health", 0.0F));
        assertEquals(1, org.kylebeep.legacyconnector.core.OldNbt.list(bee, "attributes", Tag.TAG_COMPOUND).size());

        CompoundTag zombie = walked("{id:'etfuturum:villager_zombie',Air:300s,VillagerType:2}");
        assertEquals("minecraft:cleric", zombie.getCompoundOrEmpty("VillagerData").getStringOr("profession", ""));
        assertEquals("minecraft:none", walked("{id:'etfuturum:villager_zombie',Air:300s,VillagerType:5}").getCompoundOrEmpty("VillagerData").getStringOr("profession", ""));

        CompoundTag cow = walked("{id:'etfuturum:brown_mooshroom',Air:300s,NeoForgeData:{EffectId:16b,EffectDuration:100,Other:1}}");
        assertEquals("brown", cow.getStringOr("Type", ""));
        assertEquals("[{duration:100,id:\"minecraft:night_vision\"}]", cow.get("stew_effects").toString());
        assertEquals("{Other:1}", cow.getCompoundOrEmpty("NeoForgeData").toString());
        assertFalse(walked("{id:'etfuturum:snow_golem',Air:300s,HasPumpkin:0b}").getBooleanOr("Pumpkin", false));
        assertTrue(walked("{id:'etfuturum:snow_golem',Air:300s,HasPumpkin:1b}").getBooleanOr("Pumpkin", false));
        // a spawner names only the type
        assertEquals("{SpawnData:{entity:{id:\"minecraft:husk\"}}}", walked("{SpawnData:{entity:{id:'etfuturum:husk'}}}").toString());
    }

    @Test
    void aBoatKeepsItsChestAndWhoSatInTheSecondSeat() throws Exception {
        CompoundTag boat = walked("{id:'etfuturum:chest_boat',Air:300s,Type:'spruce',Domain:'minecraft',Seat:{id:'x'},Items:[{Slot:3b,id:264s,Count:5b,Damage:0s,'mcc:item':'minecraft:diamond'}]}");
        assertEquals("minecraft:chest_boat", boat.getStringOr("id", ""));
        assertEquals("spruce", boat.getStringOr("Type", ""));
        CompoundTag item = org.kylebeep.legacyconnector.core.OldNbt.list(boat, "Items", Tag.TAG_COMPOUND).getCompoundOrEmpty(0);
        assertEquals(3, item.getByteOr("Slot", (byte) 0));
        assertEquals(5, item.getIntOr("count", 0));
        assertEquals("minecraft:diamond", item.getStringOr("id", ""));
        assertEquals("{Health:4.0f,id:\"minecraft:chicken\"}", walked("{id:'etfuturum:new_boat_seat',Air:300s,Passengers:[{id:'minecraft:chicken',Health:4f}]}").toString());
        CompoundTag riding = walked("{id:'minecraft:pig',Passengers:[{id:'etfuturum:husk',Air:300s}]}");
        assertEquals("minecraft:husk", org.kylebeep.legacyconnector.core.OldNbt.list(riding, "Passengers", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("id", ""));
    }

    @Test
    void whatFliesKeepsItsStackAndItsOwner() throws Exception {
        CompoundTag arrow = walked("{id:'etfuturum:tipped_arrow',Air:300s,pickup:1b,damage:2d,Potion:{id:900s,Count:1b,Damage:8194s,'mcc:legacy':'etfuturum:tipped_arrow'}}");
        assertEquals("minecraft:arrow", arrow.getStringOr("id", ""));
        var shot = org.kylebeep.legacyconnector.core.OldStacks.parse(registries, arrow.getCompoundOrEmpty("item")).orElseThrow();
        assertTrue(shot.is(Items.TIPPED_ARROW));
        assertTrue(shot.get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS));
        CompoundTag thrown = walked("{id:'etfuturum:lingering_potion',Air:300s,Potion:{id:901s,Count:1b,Damage:8193s,'mcc:legacy':'etfuturum:lingering_potion'}}");
        assertTrue(org.kylebeep.legacyconnector.core.OldStacks.parse(registries, thrown.getCompoundOrEmpty("Item")).orElseThrow().is(Items.LINGERING_POTION));
        CompoundTag cloud = walked("{id:'etfuturum:lingering_effect',Air:300s,Ticks:300,colorOverride:255,Potion:{id:901s,Count:1b,Damage:8193s,'mcc:legacy':'etfuturum:lingering_potion'}}");
        assertEquals(1.5F, cloud.getFloatOr("Radius", 0.0F));
        assertEquals(300, cloud.getIntOr("Age", 0));
        assertEquals("minecraft:regeneration", cloud.getCompoundOrEmpty("potion_contents").getStringOr("potion", ""));
        assertEquals(255, cloud.getCompoundOrEmpty("potion_contents").getIntOr("custom_color", 0));
        CompoundTag bullet = walked("{id:'etfuturum:shulker_candy',Air:300s,Steps:4,Owner:{M:1L,L:2L,X:0,Y:0,Z:0}}");
        assertEquals(new UUID(1, 2), org.kylebeep.legacyconnector.core.OldNbt.uuid(bullet, "Owner"));
        assertFalse(org.kylebeep.legacyconnector.core.OldNbt.hasUuid(bullet, "Target"));
    }

    @Test
    void aStackBecomesTheGamesWithItsData() throws Exception {
        assertEquals("{count:3,id:\"minecraft:lime_concrete\"}", walked("{id:'etfuturum:lime_concrete',count:3}").toString());
        assertEquals("{count:3,id:\"minecraft:lime_concrete\"}", walked("{id:'etfuturum:concrete',count:3,components:{'legacyconnector:legacy_meta':5}}").toString());
        // one its mod still registers, inside a box, with an enchantment of the mod's
        CompoundTag box = walked("{id:'minecraft:shulker_box',count:1,components:{'minecraft:container':[{slot:2,item:{id:'etfuturum:netherite_sword',count:1,components:{'minecraft:damage':7,"
                + "'minecraft:enchantments':{levels:{'etfuturum:mending':1,'minecraft:sharpness':5}}}}}]}}");
        assertEquals("{components:{\"minecraft:damage\":7,\"minecraft:enchantments\":{levels:{\"minecraft:mending\":1,\"minecraft:sharpness\":5}}},count:1,id:\"minecraft:netherite_sword\"}",
                ((ListTag) box.getCompoundOrEmpty("components").get("minecraft:container")).getCompoundOrEmpty(0).get("item").toString());

        assertTrue(stack("{id:'etfuturum:tipped_arrow_8194',count:9}").get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS));
        assertNull(stack("{id:'etfuturum:tipped_arrow',count:9}").getComponentsPatch().getPatch(DataComponents.POTION_CONTENTS));
        var own = stack("{id:'etfuturum:lingering_potion',count:1,components:{'minecraft:custom_data':{CustomPotionEffects:[{Id:1b,Amplifier:2b,Duration:90,Ambient:0b}]}}}");
        assertEquals(1, own.get(DataComponents.POTION_CONTENTS).customEffects().size());
        assertEquals(MobEffects.SPEED, own.get(DataComponents.POTION_CONTENTS).customEffects().get(0).getEffect());
        assertEquals(90, own.get(DataComponents.POTION_CONTENTS).customEffects().get(0).getDuration());
        assertFalse(own.has(DataComponents.CUSTOM_DATA));

        CompoundTag banner = walked("{id:'etfuturum:orange_banner',count:1,components:{'minecraft:custom_data':{BlockEntityTag:{Base:14,Patterns:[{Pattern:'cre',Color:15}]}}}}");
        assertEquals("{components:{\"minecraft:banner_patterns\":[{color:\"black\",pattern:\"minecraft:creeper\"}]},count:1,id:\"minecraft:red_banner\"}", banner.toString());
        assertEquals("minecraft:orange_banner", walked("{id:'etfuturum:orange_banner',count:1}").getStringOr("id", ""));

        var hive = stack("{id:'etfuturum:beehive',count:1,components:{'minecraft:custom_data':{BlockEntityTag:{honeyLevel:5,Bees:[{EntityData:{HasNectar:1b},TicksInHive:10,MinOccupationTicks:600}]}}}}");
        assertTrue(hive.is(Items.BEEHIVE));
        assertEquals(1, hive.get(DataComponents.BEES).size());
        assertEquals("5", hive.get(DataComponents.BLOCK_STATE).properties().get("honey_level"));
    }

    @Test
    void whatIsNoCopyStays() throws Exception {
        for (String same : List.of("{count:1,id:\"etfuturum:old_gravel\"}", "{count:1,id:\"othermod:thing\"}", "{Name:\"etfuturum:concrete\",Other:1b}",
                "{id:\"legacyconnector:legacy_tile_1_7_10\",legacy:{Name:\"etfuturum:concrete\"}}", "{id:\"etfuturum:fireproof_item\"}")) assertEquals(same, walked(same).toString());
        assertEquals("{BlockState:{Name:\"minecraft:lime_concrete\"}}", walked("{BlockState:{Name:'etfuturum:concrete',Properties:{meta:'5'}}}").toString());
        assertEquals("{active_effects:[{duration:20,id:\"minecraft:levitation\"}]}", walked("{active_effects:[{id:'etfuturum:levitation',duration:20}]}").toString());
        Flags.BACKPORT_COPIES.set("etfuturum:enableConcrete"); // the pack keeps this one
        assertEquals("{count:3,id:\"etfuturum:lime_concrete\"}", walked("{id:'etfuturum:lime_concrete',count:3}").toString());
    }

    @Test
    void aStackInTheOldFormToo() throws Exception {
        NBTTagCompound old = new NBTTagCompound(tag("{id:900s,Count:12b,Damage:8194s,'mcc:legacy':'etfuturum:tipped_arrow',tag:{display:{Name:'Quick'}}}"));
        var arrows = BackportItems.legacy(old, () -> registries);
        assertEquals(12, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(arrows));
        var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(arrows);
        assertTrue(modern.is(Items.TIPPED_ARROW) && modern.getCount() == 12);
        assertTrue(modern.get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS));
        assertEquals("Quick", modern.getHoverName().getString());
        assertNull(BackportItems.legacy(new NBTTagCompound(tag("{id:264s,Count:1b,Damage:0s,'mcc:legacy':'minecraft:diamond'}")), () -> registries));
    }

    @Test
    void theNamesOfItemsStayInTheWorldsOwnList() throws Exception {
        CompoundTag saved = new CompoundTag();
        BackportWorlds.saved(saved);
        BackportWorlds.opened(saved); // the next start: the mod's own list no longer has them
        assertTrue(stack("{id:'etfuturum:tipped_arrow_8194',count:9}").get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS));
        assertEquals("minecraft:netherite_sword", walked("{id:'etfuturum:netherite_sword',count:1}").getStringOr("id", ""));
    }

    @Test
    void aBoxInAnInventoryKeepsItsContents() throws Exception {
        var box = stack("{id:'etfuturum:shulker_box',count:1,components:{'minecraft:custom_name':'\"Ores\"','minecraft:custom_data':{Color:15b,Items:["
                + "{Slot:0b,id:264s,Count:3b,Damage:0s,'mcc:item':'minecraft:diamond'},{Slot:26b,id:264s,Count:7b,Damage:0s,'mcc:item':'minecraft:diamond'}]}}}");
        assertTrue(box.is(Items.RED_SHULKER_BOX));
        assertEquals("Ores", box.getHoverName().getString());
        var in = net.minecraft.core.NonNullList.withSize(27, net.minecraft.world.item.ItemStack.EMPTY);
        box.get(DataComponents.CONTAINER).copyInto(in);
        assertEquals(3, in.get(0).getCount());
        assertEquals(7, in.get(26).getCount());
        assertFalse(box.has(DataComponents.CUSTOM_DATA));
        String metal = "{id:'etfuturum:shulker_box',count:1,components:{'minecraft:custom_data':{Type:3b,Color:15b}}}";
        assertEquals(tag(metal), walked(metal));
    }

    @Test
    void spawnEggsBecomeTheGames() throws Exception {
        for (var e : Map.of("rabbit", "rabbit", "endermite", "endermite", "husk", "husk", "stray", "stray", "villager_zombie", "zombie_villager", "shulker", "shulker", "bee", "bee").entrySet()) {
            assertEquals("minecraft:" + e.getValue() + "_spawn_egg", walked("{id:'etfuturum:" + e.getKey() + "_spawn_egg',count:3}").getStringOr("id", ""));
        }
        var old = BackportItems.legacy(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(
                tag("{id:383s,Count:5b,Damage:503s,'mcc:item':'etfuturum:bee_spawn_egg','mcc:legacy':'minecraft:spawn_egg'}")), () -> registries).mcc$modern();
        assertTrue(old.is(Items.BEE_SPAWN_EGG) && old.getCount() == 5);
        String own = "{id:'etfuturum:something_spawn_egg',count:1}";
        assertEquals(tag(own), walked(own));
    }

    @Test
    void theModsBoxesRefuseTheGames() {
        java.io.File file = new java.io.File("config/etfuturum/functions.cfg");
        List<String> bans = List.of(BackportSwitches.answer(file, "shulkerBans", new String[] {"Botania:flowerBag"}));
        assertEquals(18, bans.size());
        for (String b : bans.subList(1, 18)) assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.parse(b)), b);
        for (int i = 0; i <= 16; i++) assertEquals(i, BackportSwitches.boxColour(BackportSwitches.box(i)));
        Flags.BACKPORT_COPIES.set("etfuturum:enableshulkerboxes");
        assertEquals(1, BackportSwitches.answer(file, "shulkerBans", new String[] {"Botania:flowerBag"}).length);
    }
}
