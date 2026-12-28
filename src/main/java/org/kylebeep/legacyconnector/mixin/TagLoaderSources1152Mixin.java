package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_15_2.migrate.TagSources1152;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the entries tags are built from for 1.13 to 1.15's {@code Tag.getSource()} ({@link TagSources1152}); applied only with mods of those versions. */
@Mixin(TagLoader.class)
public abstract class TagLoaderSources1152Mixin {
    @Shadow
    @Final
    private String directory;

    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("RETURN"))
    private void legacyconnector$keepSources(Map<Identifier, List<TagLoader.EntryWithSource>> tags, CallbackInfoReturnable<?> cir) {
        TagSources1152.loaded(directory, tags);
    }
}
