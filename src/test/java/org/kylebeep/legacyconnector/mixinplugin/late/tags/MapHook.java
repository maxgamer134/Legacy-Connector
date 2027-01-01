package org.kylebeep.legacyconnector.mixinplugin.late.tags;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Tags1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What a translated 1.18.2 mod has at the end of {@code TagLoader.build}: it reads the finished tags as {@code Tag} and puts one of its own in. */
@Mixin(TagLoader.class)
public abstract class MapHook {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("RETURN"))
    private void mod$built(Map<ResourceLocation, List<TagLoader.EntryWithSource>> builders, CallbackInfoReturnable<Map<ResourceLocation, Collection>> cir) {
        Map tags = cir.getReturnValue();
        for (Object e : List.copyOf(tags.entrySet())) {
            Map.Entry<ResourceLocation, Tag1171<Object>> entry = (Map.Entry<ResourceLocation, Tag1171<Object>>) e;
            Tag1171<Object> tag = entry.getValue();
            System.out.println("TAG seen " + entry.getKey().getPath() + " " + tag.getValues());
            if (entry.getKey().getPath().equals("replaced")) tags.put(entry.getKey(), Tags1182.of(List.of("mine")));
        }
    }
}
