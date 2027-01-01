package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Materials, damage sources and creative tab ids of the 1.19.2 stand-ins (no world: the registries are the built-in ones). */
class StandIns1192Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Object field(BlockBehaviour.Properties p, String name) throws ReflectiveOperationException {
        var f = BlockBehaviour.Properties.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(p);
    }

    // ------------------------------------------------------------------ Material

    @Test
    void propertiesOfMaterialCarryWhat120MovedIntoThem() throws ReflectiveOperationException {
        BlockBehaviour.Properties wood = Materials1192.of(LegacyMaterial1192.WOOD);
        assertSame(LegacyMaterial1192.WOOD, Materials1192.recorded(wood));
        assertEquals(true, field(wood, "ignitedByLava"));
        assertEquals(NoteBlockInstrument.BASS, field(wood, "instrument"));
        BlockBehaviour.Properties plant = Materials1192.of(LegacyMaterial1192.REPLACEABLE_PLANT, MapColor.COLOR_RED);
        assertEquals(true, field(plant, "replaceable"));
        assertEquals(true, field(plant, "forceSolidOff"));
        assertEquals(PushReaction.DESTROY, field(plant, "pushReaction"));
        BlockBehaviour.Properties stone = Materials1192.of(LegacyMaterial1192.STONE);
        assertEquals(NoteBlockInstrument.BASEDRUM, field(stone, "instrument"));
        assertEquals(false, field(stone, "forceSolidOff"));
        assertEquals(PushReaction.BLOCK, field(Materials1192.of(LegacyMaterial1192.HEAVY_METAL), "pushReaction"));
    }

    @Test
    void customMaterialBuilderKeepsItsFlags() {
        LegacyMaterial1192 m = new LegacyMaterial1192.Builder(MapColor.COLOR_BLUE).nonSolid().replaceable().flammable().build();
        assertFalse(m.isSolid());
        assertTrue(m.isReplaceable());
        assertTrue(m.isFlammable());
        assertSame(MapColor.COLOR_BLUE, m.getColor());
        assertEquals(PushReaction.NORMAL, m.getPushReaction());
    }

    @Test
    void vanillaBlocksGetTheir1192Material() {
        assertSame(LegacyMaterial1192.AIR, Materials1192.material(Blocks.AIR));
        assertSame(LegacyMaterial1192.STONE, Materials1192.material(Blocks.STONE));
        assertSame(LegacyMaterial1192.WOOD, Materials1192.material(Blocks.OAK_PLANKS));
        assertSame(LegacyMaterial1192.NETHER_WOOD, Materials1192.material(Blocks.CRIMSON_PLANKS));
        assertSame(LegacyMaterial1192.WATER, Materials1192.material(Blocks.WATER));
        assertSame(LegacyMaterial1192.LAVA, Materials1192.material(Blocks.LAVA));
        assertSame(LegacyMaterial1192.LEAVES, Materials1192.material(Blocks.OAK_LEAVES));
        assertSame(LegacyMaterial1192.SAND, Materials1192.material(Blocks.SAND));
        assertSame(LegacyMaterial1192.SAND, Materials1192.material(Blocks.GRAVEL));
        assertSame(LegacyMaterial1192.DIRT, Materials1192.material(Blocks.DIRT));
        assertSame(LegacyMaterial1192.CLAY, Materials1192.material(Blocks.CLAY));
        assertSame(LegacyMaterial1192.GRASS, Materials1192.material(Blocks.GRASS_BLOCK));
        assertSame(LegacyMaterial1192.REPLACEABLE_PLANT, Materials1192.material(Blocks.SHORT_GRASS));
        assertSame(LegacyMaterial1192.PLANT, Materials1192.material(Blocks.POPPY));
        assertSame(LegacyMaterial1192.GLASS, Materials1192.material(Blocks.GLASS));
        assertSame(LegacyMaterial1192.ICE_SOLID, Materials1192.material(Blocks.PACKED_ICE));
        assertSame(LegacyMaterial1192.ICE, Materials1192.material(Blocks.ICE));
        assertSame(LegacyMaterial1192.METAL, Materials1192.material(Blocks.IRON_BLOCK));
        assertSame(LegacyMaterial1192.HEAVY_METAL, Materials1192.material(Blocks.ANVIL));
        assertSame(LegacyMaterial1192.WOOL, Materials1192.material(Blocks.WHITE_WOOL));
        assertSame(LegacyMaterial1192.CLOTH_DECORATION, Materials1192.material(Blocks.WHITE_CARPET));
        assertSame(LegacyMaterial1192.DECORATION, Materials1192.material(Blocks.TORCH));
        assertSame(LegacyMaterial1192.FIRE, Materials1192.material(Blocks.FIRE));
        assertSame(LegacyMaterial1192.PISTON, Materials1192.material(Blocks.PISTON));
        assertSame(LegacyMaterial1192.EXPLOSIVE, Materials1192.material(Blocks.TNT));
        assertSame(LegacyMaterial1192.VEGETABLE, Materials1192.material(Blocks.MELON));
        assertSame(LegacyMaterial1192.STONE, Materials1192.getMaterial(Blocks.STONE_BRICKS.defaultBlockState()));
    }

    // ------------------------------------------------------------------ damage sources

    @Test
    void messageIdsMapToKeys() {
        assertEquals(DamageTypes.IN_FIRE, Damage1192.keyFor("inFire"));
        assertEquals(DamageTypes.FELL_OUT_OF_WORLD, Damage1192.keyFor("outOfWorld"));
        assertEquals(DamageTypes.FALLING_ANVIL, Damage1192.keyFor("anvil"));
        assertEquals(ResourceLocation.fromNamespaceAndPath("legacyconnector", "mymod.laser"), Damage1192.keyFor("myMod.laser").location());
        assertEquals("weird_id_", Damage1192.path("Weird Id!"));
    }

    @Test
    void constantsCarryThe1192Flags() {
        DamageSource fall = Damage1192.FALL();
        assertSame(fall, Damage1192.FALL(), "a constant is one object, as the static field was");
        assertTrue(fall.is(DamageTypes.FALL));
        assertTrue(Damage1192.isFall(fall));
        assertTrue(Damage1192.isBypassArmor(fall));
        assertFalse(Damage1192.isFire(fall));
        assertEquals("fall", fall.getMsgId());
        assertEquals(0.0F, fall.getFoodExhaustion(), "bypassArmor set the exhaustion to 0");
        assertTrue(Damage1192.isFire(Damage1192.IN_FIRE()));
        assertTrue(Damage1192.isBypassInvul(Damage1192.OUT_OF_WORLD()));
        assertTrue(Damage1192.isMagic(Damage1192.MAGIC()));
        assertTrue(Damage1192.isExplosion(Damage1192.explosion((net.minecraft.world.entity.LivingEntity) null)));
        assertTrue(Damage1192.isBypassMagic(Damage1192.STARVE()));
    }

    @Test
    void modSourcesKeepTheirBuilderFlagsAndGenerateData() {
        DamageSource laser = Damage1192.create("laserTest");
        assertSame(laser, Damage1192.bypassArmor(Damage1192.setIsFire(laser)));
        assertTrue(Damage1192.isBypassArmor(laser));
        assertTrue(Damage1192.isFire(laser));
        assertFalse(Damage1192.isProjectile(laser));
        assertEquals("laserTest", Damage1192.msgId(laser));
        assertTrue(laser.is(DamageTypeTags.BYPASSES_ARMOR));

        JsonObject type = Damage1192.typeJson((LegacyDamageSource1192) laser);
        assertEquals("laserTest", type.get("message_id").getAsString());
        assertEquals(0.0F, type.get("exhaustion").getAsFloat());
        assertEquals("burning", type.get("effects").getAsString());

        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        Damage1192.contribute(PackType.SERVER_DATA, out);
        assertTrue(out.containsKey("data/legacyconnector/damage_type/lasertest.json"), out.keySet().toString());
        String tag = new String(out.get("data/minecraft/tags/damage_type/bypasses_armor.json").get(), StandardCharsets.UTF_8);
        assertTrue(JsonParser.parseString(tag).getAsJsonObject().get("values").getAsJsonArray().toString().contains("legacyconnector:lasertest"), tag);
        Map<String, Supplier<byte[]>> client = new TreeMap<>();
        Damage1192.contribute(PackType.CLIENT_RESOURCES, client);
        assertTrue(client.isEmpty());
    }

    @Test
    void builderOnAVanillaFactorySourceCounts() {
        DamageSource s = Damage1192.badRespawnPointExplosion();
        assertFalse(Damage1192.isBypassArmor(s));
        Damage1192.bypassArmor(s);
        assertTrue(Damage1192.isBypassArmor(s), "DamageSource.mobAttack(e).bypassArmor() kept the flag in 1.19.2");
        assertTrue(s.is(DamageTypes.BAD_RESPAWN_POINT));
    }

    // ------------------------------------------------------------------ loot and armor

    @Test
    void lootSpreadKeepsEveryItemAndFitsTheSlots() {
        var items = new it.unimi.dsi.fastutil.objects.ObjectArrayList<net.minecraft.world.item.ItemStack>();
        items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 64));
        items.add(net.minecraft.world.item.ItemStack.EMPTY);
        items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 1));
        Loot1192.spread(items, 6, net.minecraft.util.RandomSource.create(42));
        assertTrue(items.size() <= 6, items.toString());
        assertTrue(items.size() > 2, "the stack of 64 was split over free slots");
        assertEquals(65, items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum());
        assertTrue(items.stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty));
    }

    @Test
    void armorSlotsMapToTypes() {
        assertEquals(net.minecraft.world.item.ArmorItem.Type.HELMET, Entities1192.armorType(net.minecraft.world.entity.EquipmentSlot.HEAD));
        assertEquals(net.minecraft.world.item.ArmorItem.Type.BOOTS, Entities1192.armorType(net.minecraft.world.entity.EquipmentSlot.FEET));
        assertEquals(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, Entities1192.armorType(net.minecraft.world.entity.EquipmentSlot.MAINHAND));
        for (var type : new net.minecraft.world.item.ArmorItem.Type[] {net.minecraft.world.item.ArmorItem.Type.HELMET,
                net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, net.minecraft.world.item.ArmorItem.Type.LEGGINGS, net.minecraft.world.item.ArmorItem.Type.BOOTS}) {
            assertEquals(type, Entities1192.armorType(Entities1192.slot(type)));
        }
    }

    // ------------------------------------------------------------------ creative tabs

    @Test
    void tabIdsAreLowerCaseAndUnique() {
        Set<ResourceLocation> taken = new HashSet<>();
        ResourceLocation a = Tabs1192.tabId("mymod", "My Tab!", taken);
        taken.add(a);
        ResourceLocation b = Tabs1192.tabId("mymod", "My Tab!", taken);
        assertEquals(ResourceLocation.fromNamespaceAndPath("mymod", "my_tab_"), a);
        assertEquals(ResourceLocation.fromNamespaceAndPath("mymod", "my_tab__2"), b);
        assertEquals("legacyconnector", Tabs1192.tabId(null, "x", taken).getNamespace());
        assertEquals("tab", Tabs1192.sanitize(""));
    }

    @Test
    void aBlockItemWithoutItsBlockFillsNothing() throws Exception {
        // the registries are frozen here: an instance without a constructor run, its block field null as a dropped registration leaves it
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var item = (net.minecraft.world.item.BlockItem) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(net.minecraft.world.item.BlockItem.class);
        Tabs1192.setItemCategory(item, LegacyCreativeModeTab1192.TAB_MISC);
        net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> items = net.minecraft.core.NonNullList.create();
        Tabs1192.dispatchFill(item, LegacyCreativeModeTab1192.TAB_MISC, items);
        assertTrue(items.isEmpty());
    }

    @Test
    void itemWithoutTabHasNoCategory() {
        assertNull(Tabs1192.getItemCategory(net.minecraft.world.item.Items.DRAGON_EGG));
    }

    /** The game's items name the tab they had; 1.21.1's tabs have them already, so the old tabs are not filled with them a second time. */
    @Test
    void theGamesItemsNameTheirOldTab() {
        assertSame(LegacyCreativeModeTab1192.TAB_MATERIALS, Tabs1192.getItemCategory(net.minecraft.world.item.Items.STICK));
        assertSame(LegacyCreativeModeTab1192.TAB_FOOD, Tabs1192.getItemCategory1165(net.minecraft.world.item.Items.APPLE));
        assertSame(LegacyCreativeModeTab1192.TAB_REDSTONE, Tabs1192.getItemCategory(net.minecraft.world.item.Items.SLIME_BLOCK));
        assertSame(LegacyCreativeModeTab1192.TAB_DECORATIONS, Tabs1192.getItemCategory1165(net.minecraft.world.item.Items.SLIME_BLOCK));
        assertSame(LegacyCreativeModeTab1192.TAB_DECORATIONS, Tabs1192.getItemCategory1165(net.minecraft.world.item.Items.COMPOSTER));
        assertSame(LegacyCreativeModeTab1192.TAB_MISC, Tabs1192.getItemCategory1152(net.minecraft.world.item.Items.COMPOSTER));
        assertEquals(false, Tabs1192.allowedIn(net.minecraft.world.item.Items.STICK, LegacyCreativeModeTab1192.TAB_MATERIALS));
        for (String name : OldTabs1192.items()) {
            assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace(name)), name);
        }
    }

    /** A mod's question about an item of the game, through the rows of its version, agrees with the tab {@code getItemCategory} names. */
    @Test
    void theOtherTabQuestionsAgree() {
        var stick = net.minecraft.world.item.Items.STICK;
        var materials = LegacyCreativeModeTab1192.TAB_MATERIALS;
        String item = "net/minecraft/world/item/Item", tab = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyCreativeModeTab1192;";
        for (String version : new String[] {"1.19.2", "1.18.2", "1.16.5", "1.15.2"}) {
            java.util.function.BiFunction<net.minecraft.world.item.Item, LegacyCreativeModeTab1192, Integer> listed = (i, t) -> {
                var out = net.minecraft.core.NonNullList.<net.minecraft.world.item.ItemStack>create();
                org.kylebeep.legacyconnector.loader.transform.OneCall1201.virtual(version, item, "fillItemCategory", "(" + tab + "Lnet/minecraft/core/NonNullList;)V", i, t, out);
                return out.size();
            };
            assertEquals(java.util.List.of(materials), org.kylebeep.legacyconnector.loader.transform.OneCall1201.virtual(version, item, "getCreativeTabs", "()Ljava/util/Collection;", stick), version);
            assertEquals(1, listed.apply(stick, materials), version);
            assertEquals(1, listed.apply(stick, LegacyCreativeModeTab1192.TAB_SEARCH), version);
            assertEquals(0, listed.apply(stick, LegacyCreativeModeTab1192.TAB_FOOD), version);
            assertEquals(0, listed.apply(net.minecraft.world.item.Items.DRAGON_EGG, materials), version);
        }
        var composter = net.minecraft.world.item.Items.COMPOSTER;
        assertEquals(true, Tabs1192.allowedInAsked1165(composter, LegacyCreativeModeTab1192.TAB_DECORATIONS));
        assertEquals(true, Tabs1192.allowedInAsked1152(composter, LegacyCreativeModeTab1192.TAB_MISC));
        assertEquals(java.util.List.of(), Tabs1192.getCreativeTabs(stick), "the layer, which fills the tabs, sees none");
    }

    @Test
    void aModMayMoveAGamesItem() {
        var hide = net.minecraft.world.item.Items.RABBIT_HIDE;
        try {
            Tabs1192.setItemCategory(hide, LegacyCreativeModeTab1192.TAB_COMBAT);
            assertSame(LegacyCreativeModeTab1192.TAB_COMBAT, Tabs1192.getItemCategory1165(hide));
            Tabs1192.setItemCategory(hide, null);
            assertNull(Tabs1192.getItemCategory1165(hide));
        } finally {
            Tabs1192.setItemCategory(hide, null);
        }
    }
}
