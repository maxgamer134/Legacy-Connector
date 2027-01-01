package org.kylebeep.legacyconnector.mixinplugin.late.tags;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What a translated 1.18.2 recipe viewer has at the end of {@code Tag.Builder.build}: it goes through the builder's entries, tells the four kinds apart,
 * asks the two functions whether the thing is there, and keeps the ids under the finished tag.
 */
@Mixin(TagBuilder1182.class)
public abstract class EntryKindsHook {
    @Shadow
    @Final
    public List<TagLoader.EntryWithSource> entries;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "build", at = @At("RETURN"))
    private void mod$read(Function tags, Function elements, CallbackInfoReturnable<Either> cir) {
        Tag1171 tag = (Tag1171) cir.getReturnValue().right().orElse(null);
        if (tag == null) return;
        List<ResourceLocation> otherElements = new ArrayList<>(), otherTags = new ArrayList<>();
        for (TagLoader.EntryWithSource from : entries) {
            TagEntry entry = TagEntries1182.entry(from);
            if (entry instanceof TagEntries1182.OptionalTagEntry e) {
                if (tags.apply(e.id) != null) otherTags.add(e.id);
            } else if (entry instanceof TagEntries1182.TagRefEntry e) {
                if (tags.apply(e.id) != null) otherTags.add(e.id);
            } else if (entry instanceof TagEntries1182.OptionalElementEntry e) {
                if (elements.apply(e.id) != null) otherElements.add(e.id);
            } else if (entry instanceof TagEntries1182.ElementEntry e) {
                if (elements.apply(e.id) != null) otherElements.add(e.id);
            }
        }
        Map<Object, String> raw = (Map<Object, String>) System.getProperties().computeIfAbsent("tag.raw", k -> new IdentityHashMap<Object, String>());
        raw.put(tag, otherElements + " " + otherTags);
    }
}
