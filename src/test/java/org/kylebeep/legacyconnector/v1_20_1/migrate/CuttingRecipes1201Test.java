package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;
import vectorwing.farmersdelight.common.crafting.ingredient.ChanceResult;

/** A cutting recipe an add-on makes the 1.20.1 way (rows of lib-calls.tsv), with the native class. */
class CuttingRecipes1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static CuttingBoardRecipe recipe(String sound) {
        return new CuttingBoardRecipe("", Ingredient.of(Items.STONE), Ingredient.of(Items.IRON_PICKAXE), NonNullList.of(ChanceResult.EMPTY,
                new ChanceResult(new ItemStack(Items.COBBLESTONE, 2), 1)), FarmersDelightCompat.sound(sound));
    }

    @Test
    void theSoundIsGivenAndAnsweredById() {
        assertEquals(SoundEvents.AXE_STRIP, recipe("minecraft:item.axe.strip").getSoundEvent().orElseThrow());
        assertEquals("minecraft:item.axe.strip", FarmersDelightCompat.soundId(recipe("minecraft:item.axe.strip").getSoundEvent()));
        assertEquals("", FarmersDelightCompat.soundId(recipe("").getSoundEvent()));
        assertEquals("", FarmersDelightCompat.soundId(recipe("not an id").getSoundEvent()));
    }

    @Test
    void resultsAreRolledWithoutAnInventory() {
        // no config file is loaded here
        vectorwing.farmersdelight.common.Configuration.CUTTING_BOARD_FORTUNE_BONUS = () -> 0.1;
        List<ItemStack> rolled = recipe("").rollResults(RandomSource.create(1), 0, FarmersDelightCompat.noInventory());
        assertEquals(List.of("2 minecraft:cobblestone"), rolled.stream().map(ItemStack::toString).toList());
    }
}
