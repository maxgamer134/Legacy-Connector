package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Single answers of the classes of Minecraft 1.12.2 and its Forge. */
class SingleAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void twoEmptyStacksAreEqualOnlyWhenTheyAreOne() {
        ItemStack used = new ItemStack(Items.STICK);
        used.setCount(0);
        assertTrue(ItemStack.areItemsEqual(ItemStack.EMPTY, ItemStack.EMPTY));
        assertFalse(ItemStack.areItemsEqual(used, ItemStack.EMPTY));
        assertTrue(ItemStack.areItemsEqual(new ItemStack(Items.STICK), new ItemStack(Items.STICK, 4)));
    }

    @Test
    void theEmptyStackIsSavedWithOne() {
        assertEquals(1, ItemStack.EMPTY.serializeNBT().getByte("Count"));
        assertTrue(new ItemStack(ItemStack.EMPTY.serializeNBT()).isEmpty());
    }

    @Test
    void anUnknownPotionIsTheEmptyOne() {
        var unknown = ForgeRegistries.POTION_TYPES.getValue(new ResourceLocation("answers", "none"));
        assertNotNull(unknown);
        assertEquals("minecraft:empty", String.valueOf(unknown.getRegistryName()));
    }

    @Test
    void aDimensionTypeIsNamedInSmallLetters() {
        assertEquals("answers_of_1122", DimensionType.register("Answers Of 1122", "_answers", 4712, WorldProvider.class, false).name());
    }

    @Test
    void anIngredientCountsOneAndAResultAsItSays() {
        var json = com.google.gson.JsonParser.parseString("{\"item\":\"minecraft:apple\",\"count\":2}").getAsJsonObject();
        var context = new legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext("minecraft");
        assertEquals(1, legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(json, context).getMatchingStacks()[0].getCount());
        assertEquals(2, legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getItemStack(json, context).getCount());
    }

    /** Forge gives nothing back, and its shapeless recipe then says so, instead of a recipe nobody can craft. */
    @Test
    void whatIsNoIngredientIsNone() {
        assertEquals(null, legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(7));
        var result = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE);
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> new legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe((ResourceLocation) null, result, 7));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112.addShapelessRecipe0(result, new Object[] {7}));
    }

    @Test
    void fortuneGivesMoreSeeds() {
        int most = 0;
        for (int i = 0; i < 200; i++) most = Math.max(most, ForgeHooks.getGrassSeed(new Random(i), 3).getCount());
        assertTrue(most > 1 && most <= 7, "" + most);
        assertEquals(1, ForgeHooks.getGrassSeed(new Random(1), 0).getCount());
    }
}
