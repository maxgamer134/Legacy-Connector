package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_18_2.migrate.BuiltTag1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The per-tag entry lists of {@code TagLoader.load} are {@link TagBuilder1182} lists while the 1.18.2-1.20.1 hosting is on: Forge 1.18.2 mods get that
 * map as {@code Map<ResourceLocation, Tag.Builder>} (mixins on {@code load}, direct calls) and cast its values to their builder. The list holds the same
 * entries as vanilla's {@code ArrayList} would; vanilla reads it as a list. A tag file it cannot read is counted (dropped data).
 */
@Mixin(TagLoader.class)
public abstract class TagLoaderLegacyBuilderMixin {
    @SuppressWarnings("rawtypes")
    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    Function idToValue;

    @SuppressWarnings("rawtypes")
    @ModifyArg(method = "load", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), index = 1)
    private Function legacyconnector$legacyBuilders(Function factory) {
        return TagBuilder1182.listFactory(factory);
    }

    /**
     * A tag file 1.21.1 cannot read is read value by value the way 1.18.2 did ({@link TagBuilder1182#parseTagFile}), so entry kinds that 1.18.2 mods
     * add ({@code Tag.Builder.parseEntry} mixins, {@code LegacyTagEntry1182}) load. Only while the 1.18.2-1.20.1 hosting is on; the vanilla error
     * stands (and is counted below) when that fails too.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "load", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/Dynamic;)Lcom/mojang/serialization/DataResult;", remap = false))
    private DataResult legacyconnector$legacyEntryKinds(Codec codec, Dynamic input, Operation<DataResult> original) {
        DataResult result = original.call(codec, input);
        if (result.isSuccess() || !TagBuilder1182.hosting() || !(input.getValue() instanceof com.google.gson.JsonElement json)) return result;
        Function elements = id -> ((java.util.Optional<?>) idToValue.apply(id)).map(e -> e instanceof net.minecraft.core.Holder<?> h ? h.value() : e);
        DataResult legacy = TagBuilder1182.parseTagFile(json, elements);
        return legacy.isSuccess() ? legacy : result;
    }

    private static final String BUILD_ONE = "build(Lnet/minecraft/tags/TagEntry$Lookup;Ljava/util/List;)Lcom/mojang/datafixers/util/Either;";

    /** A tag is built by 1.18.2's {@code Tag.Builder.build} when a mod has a hook there ({@link TagBuilder1182#buildHooked}). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = BUILD_ONE, at = @At("HEAD"), cancellable = true)
    private void legacyconnector$throughTheBuilder(TagEntry.Lookup lookup, List entries, CallbackInfoReturnable<Either> cir) {
        if (!TagBuilder1182.hosting()) return;
        Collection built = TagBuilder1182.buildHooked(lookup, entries);
        if (built != null) cir.setReturnValue(Either.right(built));
    }

    /** Each built tag is the old {@code Tag} too ({@link BuiltTag1182}): 1.18.2's loader answered a map of those, which mods read and change. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @ModifyReturnValue(method = BUILD_ONE, at = @At("RETURN"))
    private Either legacyconnector$alsoTheOldTag(Either built) {
        return TagBuilder1182.hosting() ? built.mapRight(values -> BuiltTag1182.of((Collection) values)) : built;
    }

    /** A legacy pack's tag file that could not be read is counted as dropped data on its mod (DataContainment1201), not only logged. */
    @ModifyArg(method = "load", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;[Ljava/lang/Object;)V"), index = 1)
    private Object[] legacyconnector$countUnreadableTag(Object[] args) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DataContainment1201.countUnreadableTag(args);
    }
}
