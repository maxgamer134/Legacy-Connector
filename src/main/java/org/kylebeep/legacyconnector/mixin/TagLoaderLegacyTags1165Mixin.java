package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_16_5.migrate.OptionalTagDefaults1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.TierTags1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Old Forge's tag rules for a registry's tag files, after the game's loader read them:
 * <ul>
 * <li>a registry a legacy mod gave its own tag folder ({@link TagFolders1165}, {@code RegistryBuilder.tagFolder}) also reads that folder. The old
 * folder's files come first in each tag's list, NeoForge's folder after; a {@code replace} file clears the entries of its own folder only (each
 * folder is read by the game's loader code on its own);</li>
 * <li>the block tags get the tags of legacy tool tiers ({@link TierTags1201});</li>
 * <li>an optional tag no data pack defines takes the defaults its mod gave ({@link OptionalTagDefaults1165}, {@code ForgeTagHandler.createOptionalTag}).</li>
 * </ul>
 */
@Mixin(TagLoader.class)
public abstract class TagLoaderLegacyTags1165Mixin {
    @Shadow @Final private String directory;

    @Inject(method = "load(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;", at = @At("RETURN"))
    private void legacyconnector$legacyTagRules(ResourceManager resources, CallbackInfoReturnable<Map<ResourceLocation, List<TagLoader.EntryWithSource>>> cir) {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> now = cir.getReturnValue();
        String old = TagFolders1165.oldDirectory(directory);
        if (old != null) {
            // the old folder read by the game's own loader code (replace, remove entries, errors logged per file)
            Map<ResourceLocation, List<TagLoader.EntryWithSource>> before = new TagLoader<>(id -> Optional.empty(), old).load(resources);
            for (Map.Entry<ResourceLocation, List<TagLoader.EntryWithSource>> e : before.entrySet()) {
                List<TagLoader.EntryWithSource> later = now.get(e.getKey());
                List<TagLoader.EntryWithSource> merged = TagBuilder1182.newList();
                merged.addAll(e.getValue());
                if (later != null) merged.addAll(later);
                now.put(e.getKey(), merged);
            }
        }
        OptionalTagDefaults1165.addMissing(directory, now, TagBuilder1182::newList);
        if (Forge1201Runtime.active()) TierTags1201.onLoad(directory, now, resources, TagBuilder1182::newList);
    }
}
