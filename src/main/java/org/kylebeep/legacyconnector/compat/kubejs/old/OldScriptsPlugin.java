package org.kylebeep.legacyconnector.compat.kubejs.old;

import dev.latvian.mods.kubejs.generator.KubeAssetGenerator;
import dev.latvian.mods.kubejs.generator.KubeDataGenerator;
import dev.latvian.mods.kubejs.generator.KubeResourceGenerator;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.ScriptManager;
import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** What {@link OldScripts} needs from KubeJS's own extension point; named in {@code kubejs.plugins.txt}, so it exists only with a native KubeJS. */
public final class OldScriptsPlugin implements KubeJSPlugin {
    @Override
    public void beforeScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == dev.latvian.mods.kubejs.script.ScriptType.SERVER) OldData.serverScriptsStart();
        OldScripts.oldFolders(manager);
    }

    @Override
    public void afterScriptsLoaded(ScriptManager manager) {
        OldScripts.loaded(manager);
    }

    @Override
    public void generateData(KubeDataGenerator generator) {
        write(generator, OldData.STARTUP);
    }

    @Override
    public void generateAssets(KubeAssetGenerator generator) {
        write(generator, OldData.ASSETS);
    }

    private static void write(KubeResourceGenerator generator, Map<ResourceLocation, JsonElement> files) {
        files.forEach((id, json) -> {
            if (!id.getPath().startsWith("loot_table/")) generator.text(id, json.toString());
        });
    }
}
