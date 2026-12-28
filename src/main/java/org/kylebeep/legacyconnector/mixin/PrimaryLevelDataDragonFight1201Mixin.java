package org.kylebeep.legacyconnector.mixin;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DragonFightNbt1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keys legacy mods add to the saved dragon fight ({@code EnderDragonFight.saveData()} up to 1.19.4) stay in level.dat, where those versions kept them. */
@Mixin(PrimaryLevelData.class)
public abstract class PrimaryLevelDataDragonFight1201Mixin {
    @Shadow
    private EnderDragonFight.Data endDragonFightData;

    @Inject(method = "parse", at = @At("RETURN"))
    private static <T> void legacyconnector$readFightKeys(Dynamic<T> tag, LevelSettings settings, PrimaryLevelData.SpecialWorldProperty special,
            WorldOptions options, Lifecycle lifecycle, CallbackInfoReturnable<PrimaryLevelData> cir) {
        tag.get("DragonFight").result().ifPresent(fight -> {
            if (fight.convert(NbtOps.INSTANCE).getValue() instanceof CompoundTag saved) DragonFightNbt1201.keepAdded(cir.getReturnValue().endDragonFightData(), saved);
        });
    }

    @Inject(method = "setTagData", at = @At("RETURN"))
    private void legacyconnector$writeFightKeys(RegistryAccess registries, CompoundTag nbt, CompoundTag player, CallbackInfo ci) {
        DragonFightNbt1201.writeAdded(endDragonFightData, nbt.getCompoundOrEmpty("DragonFight"));
    }
}
