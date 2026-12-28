package org.kylebeep.legacyconnector.mixin;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.fixes.References;
import org.kylebeep.legacyconnector.core.EntityUpgrade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Old chunks, entity files and structures that hold mods' entities are upgraded entity by entity ({@link EntityUpgrade}); others pay a list lookup. */
@Mixin(DataFixTypes.class)
public abstract class DataFixTypesModEntitiesMixin {
    @Inject(method = "update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;",
            at = @At("HEAD"), cancellable = true)
    private void legacyconnector$modEntitiesApart(DataFixer fixer, CompoundTag tag, int version, int newVersion, CallbackInfoReturnable<CompoundTag> cir) {
        if (version >= newVersion) return;
        DataFixTypes type = (DataFixTypes) (Object) this;
        EntityUpgrade.Kind kind = type == DataFixTypes.CHUNK ? EntityUpgrade.Kind.CHUNK
                : type == DataFixTypes.ENTITY_CHUNK ? EntityUpgrade.Kind.ENTITY_CHUNK : type == DataFixTypes.STRUCTURE ? EntityUpgrade.Kind.STRUCTURE
                : type == DataFixTypes.PLAYER ? EntityUpgrade.Kind.PLAYER : null;
        if (kind == null) return;
        CompoundTag upgraded = EntityUpgrade.apart(kind, tag, new EntityUpgrade.Game(rest -> type.update(fixer, rest, version, newVersion),
                one -> (CompoundTag) fixer.update(References.ENTITY, new Dynamic<>(NbtOps.INSTANCE, one), version, newVersion).getValue(),
                one -> (CompoundTag) fixer.update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, one), version, newVersion).getValue(),
                id -> {
                    Identifier key = Identifier.tryParse(id);
                    return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
                }));
        if (upgraded != null) cir.setReturnValue(upgraded);
    }
}
