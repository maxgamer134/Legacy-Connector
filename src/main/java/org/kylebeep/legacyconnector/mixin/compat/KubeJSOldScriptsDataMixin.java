package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.latvian.mods.kubejs.script.data.GeneratedData;
import dev.latvian.mods.kubejs.script.data.KubeFileResourcePack;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.compat.kubejs.old.OldFiles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The files an old pack has in {@code kubejs/data} under the folder names of 1.20.6 and before are read as today's ({@link OldFiles}). */
@Pseudo
@Mixin(value = KubeFileResourcePack.class, remap = false)
public abstract class KubeJSOldScriptsDataMixin {
    @Shadow(remap = false)
    @Final
    protected PackType packType;

    @ModifyExpressionValue(method = "getGenerated", at = @At(value = "INVOKE", target = "Ljava/util/Map;copyOf(Ljava/util/Map;)Ljava/util/Map;"), remap = false, require = 0)
    private Map<Identifier, GeneratedData> legacyconnector$oldFiles(Map<Identifier, GeneratedData> files) {
        return packType == PackType.SERVER_DATA ? OldFiles.now(files) : files;
    }
}
