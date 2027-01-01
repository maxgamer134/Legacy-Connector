package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemFood;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSword;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenClay;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the classes of Minecraft 1.7.10 and its Forge answered to the same calls. */
class OldAnswers1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Object field(Class<?> owner, Object of, String name) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    @Test
    void aToolTierIsRepairedWithAnyKindOfItsItem() {
        ItemStack planks = Item.ToolMaterial.WOOD.getRepairItemStack();
        assertSame(Item.getItemFromBlock(Blocks.planks), planks.getItem());
        assertEquals(32767, planks.getItemDamage());
        assertSame(planks, Item.ToolMaterial.WOOD.getRepairItemStack(), "one and the same stack");
        ItemSword sword = new ItemSword(Item.ToolMaterial.WOOD);
        assertTrue(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Blocks.planks, 1, 3)));
        assertFalse(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Items.iron_ingot)));
    }

    @Test
    void aModsTierIsRepairedWithTheStackItSet() {
        var tier = EnumHelper.addToolMaterial("ANSWERS1710", 1, 100, 1.0F, 1.0F, 5);
        assertNull(tier.getRepairItemStack());
        ItemStack lapis = new ItemStack(Items.dye, 1, 4);
        tier.setRepairItem(lapis);
        assertSame(lapis, tier.getRepairItemStack());
        ItemSword sword = new ItemSword(tier);
        assertTrue(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Items.dye, 1, 4)));
        assertFalse(sword.getIsRepairable(new ItemStack(sword), new ItemStack(Items.dye, 1, 3)), "another dye");
        assertThrows(RuntimeException.class, () -> tier.setRepairItem(lapis));
        assertThrows(RuntimeException.class, () -> Item.ToolMaterial.IRON.setRepairItem(lapis));
    }

    /** The interface for other mods hands out a stack of the game: "any damage" is none. */
    @Test
    void theModernViewOfATierHasAPlainItem() {
        Item.ToolMaterial.WOOD.getRepairItemStack();
        var wood = org.kylebeep.legacyconnector.api.LegacyToolMaterials.of(org.kylebeep.legacyconnector.api.LegacyVersion.V1_7_10).stream().filter(m -> m.name().equals("WOOD")).findFirst().orElseThrow();
        assertTrue(wood.repairItem().is(net.minecraft.world.item.Items.OAK_PLANKS), wood.repairItem().toString());
    }

    @Test
    void aStackMadeByNameIsOne() {
        ItemStack stack = GameRegistry.makeItemStack("minecraft:dye", 4, 3, null);
        assertEquals(1, stack.mcc$count());
        assertEquals(4, stack.getItemDamage());
    }

    @Test
    void theGamesFoodsKnowTheirEffects() throws Exception {
        food(Items.golden_apple, Potion.regeneration, 5, 1, 1.0F);
        food(Items.chicken, Potion.hunger, 30, 0, 0.3F);
        food(Items.rotten_flesh, Potion.hunger, 30, 0, 0.8F);
        food(Items.spider_eye, Potion.poison, 5, 0, 1.0F);
        food(Items.poisonous_potato, Potion.poison, 5, 0, 0.6F);
        assertEquals(0, field(ItemFood.class, Items.apple, "potionId"));
    }

    private static void food(Item item, Potion potion, int seconds, int amplifier, float chance) throws Exception {
        assertEquals(List.of(potion.id, seconds, amplifier, chance), List.of(field(ItemFood.class, item, "potionId"), field(ItemFood.class, item, "potionDuration"),
                field(ItemFood.class, item, "potionAmplifier"), field(ItemFood.class, item, "potionEffectProbability")), item.getUnlocalizedName());
    }

    @Test
    void aTrappedChestIsOfTypeOne() throws Exception {
        assertEquals(1, Blocks.trapped_chest.getClass().getField("chestType").get(Blocks.trapped_chest));
        assertEquals(0, Blocks.chest.getClass().getField("chestType").get(Blocks.chest));
    }

    @Test
    void theFlySpeedIsAField() throws Exception {
        PlayerCapabilities abilities = new PlayerCapabilities();
        PlayerCapabilities.class.getMethod("mcc$set$flySpeed", PlayerCapabilities.class, float.class).invoke(null, abilities, 0.2F);
        assertEquals(0.2F, abilities.getFlySpeed());
        assertEquals(0.2F, PlayerCapabilities.class.getMethod("mcc$get$flySpeed", PlayerCapabilities.class).invoke(null, abilities));
    }

    @Test
    void aVillageHouseHasItsOwnTrade() {
        assertEquals(1, new StructureVillagePieces.House1().getVillagerType(0));
        assertEquals(3, new StructureVillagePieces.House2().getVillagerType(0));
        assertEquals(2, new StructureVillagePieces.Church().getVillagerType(0));
        assertEquals(4, new StructureVillagePieces.Hall().getVillagerType(0));
        assertEquals(0, new StructureVillagePieces.Hall().getVillagerType(1));
        assertEquals(0, new StructureVillagePieces.House3().getVillagerType(0));
    }

    @Test
    void theClayGeneratorHoldsItsBlock() throws Exception {
        assertSame(Blocks.clay, field(WorldGenClay.class, new WorldGenClay(4), "field_150546_a"));
    }
}
