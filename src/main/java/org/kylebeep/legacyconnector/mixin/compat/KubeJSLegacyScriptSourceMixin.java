package org.kylebeep.legacyconnector.mixin.compat;

import org.kylebeep.legacyconnector.compat.kubejs.LegacyScriptTags;
import org.kylebeep.legacyconnector.util.Declared;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * KubeJS 1802 (hosted 1.18.2 KubeJS): its {@code ScriptFileInfo} keeps no source lines, so the Forge tag literals of a script are translated in the
 * source string {@code ScriptFile.load} evaluates ({@link LegacyScriptTags#translateSource}; in memory only). A KubeJS whose {@code ScriptFileInfo} keeps
 * the lines (1902, 2001) is translated at preload ({@link KubeJSLegacyScriptTagsMixin}) and left alone here. Only while a hosted KubeJS is loaded.
 */
@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.script.ScriptFile", remap = false)
public abstract class KubeJSLegacyScriptSourceMixin {
    @ModifyArg(method = "load()Z", at = @At(value = "INVOKE",
            target = "Ldev/latvian/mods/rhino/Context;evaluateString(Ldev/latvian/mods/rhino/Scriptable;Ljava/lang/String;Ljava/lang/String;ILjava/lang/Object;)Ljava/lang/Object;"),
            index = 1, remap = false, require = 0)
    private String legacyconnector$translateForgeTags(String source) {
        // the fields by reflection, not shadowed: their types are KubeJS classes the layer does not compile against
        Object info;
        try {
            info = Declared.publicField(((Object) this).getClass(), "info").get(this);
        } catch (ReflectiveOperationException e) {
            return source;
        }
        if (info == null || LegacyScriptTags.keepsLines(info.getClass())
                || !org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains("kubejs")) return source;
        String location;
        try {
            location = (String) Declared.publicField(info.getClass(), "location").get(info);
        } catch (ReflectiveOperationException | ClassCastException e) {
            location = "?";
        }
        return LegacyScriptTags.translateSource(location, source);
    }
}
