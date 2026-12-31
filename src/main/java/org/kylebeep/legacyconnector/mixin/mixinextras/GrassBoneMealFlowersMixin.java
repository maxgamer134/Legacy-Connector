package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature;
import org.kylebeep.legacyconnector.core.worldgen.OldBoneMeal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bone meal on grass takes the first flower feature of the biome. What an old mod added to one of the game's biomes ({@code BiomeGenBase.addFlower}) or to all
 * grass ({@code MinecraftForge.addGrassPlant}) would stand behind it and never be asked, and no data can put it in front. Grass with a plant on it takes the bone meal
 * an old mod's own code gives it ({@link OldBoneMeal}).
 */
@Mixin(GrassBlock.class)
public abstract class GrassBoneMealFlowersMixin {
    @ModifyExpressionValue(method = "performBonemeal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/BiomeGenerationSettings;getFlowerFeatures()Ljava/util/List;"), require = 0)
    private List<ConfiguredFeature<?, ?>> legacyconnector$addedFlowers(List<ConfiguredFeature<?, ?>> flowers) {
        return LegacyFlowerFeature.withAdded(flowers);
    }

    @ModifyReturnValue(method = "isValidBonemealTarget", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$oldBoneMeal(boolean valid, LevelReader level, BlockPos pos, BlockState state) {
        return valid || OldBoneMeal.asks(level, pos);
    }
}
