package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Up to 1.18.2 Forge's {@code LootModifierManager.apply} collected the ids of the listed global loot modifiers in an {@code ArrayList} and went through them
 * with {@code forEach}. Mods hook that call: a script mod runs its loot scripts there on every data load, and a script may take ids off the list. NeoForge
 * loops over the modifiers' map, so the hook had no call to hold on to and the scripts never ran. The call is made here, before NeoForge's loop; the hooks
 * follow by the {@code C} row of {@code forward/1.20.1/mixin-targets.tsv}. Priority below the default: Mixin lets a mod inject only into methods merged
 * by a mixin of lower priority.
 */
@Mixin(value = LootModifierManager.class, priority = 500)
public abstract class LootModifierLocationsLegacy1182Mixin {
    @ModifyVariable(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"), argsOnly = true)
    private Map<Identifier, JsonElement> legacyconnector$listed(Map<Identifier, JsonElement> found) {
        return lc$locations(found);
    }

    /** The modifiers left after the hooks saw the list; the map itself when none was taken off. */
    public Map<Identifier, JsonElement> lc$locations(Map<Identifier, JsonElement> found) {
        ArrayList<Identifier> locations = new ArrayList<>(found.keySet());
        Map<Identifier, JsonElement> kept = new LinkedHashMap<>();
        locations.forEach(id -> {
            JsonElement json = found.get(id);
            if (json != null) kept.put(id, json);
        });
        return kept.size() == found.size() ? found : kept;
    }
}
