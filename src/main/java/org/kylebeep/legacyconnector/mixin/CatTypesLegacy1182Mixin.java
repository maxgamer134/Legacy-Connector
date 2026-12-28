package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariant;
import net.minecraft.world.level.ServerLevelAccessor;
import org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.18.2's {@code Cat.setCatType(number)} and the two random picks of its {@code finalizeSpawn}, for mods that add a cat type ({@link CatTypes1182}). 1.21.1
 * picks among the eleven variants of a tag; with an added type the old pick runs too, and only an added number replaces the tag's pick. The mod's number is
 * one of the pick's {@code n + 1} equal results and the tag's eleven share the rest, so every type keeps 1.18.2's chance. The all black cat of a swamp hut
 * is set after it, as in 1.18.2.
 */
@Mixin(value = Cat.class, priority = 100)
public abstract class CatTypesLegacy1182Mixin implements CatTypes1182.Numbered {
    @Shadow
    public abstract void setVariant(Holder<CatVariant> variant);

    @Override
    public void setCatType(int type) {
        if (type < 0 || type >= 11) type = ((Cat) (Object) this).getRandom().nextInt(10);
        setVariant(CatTypes1182.variant(type));
    }

    private int lc$spawnCatType(boolean fullMoon, RandomSource random) {
        return fullMoon ? random.nextInt(11) : random.nextInt(10);
    }

    @Inject(method = "finalizeSpawn", at = @At(value = "INVOKE", target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V", shift = At.Shift.AFTER))
    private void legacyconnector$addedType(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data,
            CallbackInfoReturnable<SpawnGroupData> cir) {
        if (!CatTypes1182.anyAdded()) return;
        int type = lc$spawnCatType(level.getMoonBrightness() > 0.9F, ((Cat) (Object) this).getRandom());
        if (type > 10) setCatType(type);
    }
}
