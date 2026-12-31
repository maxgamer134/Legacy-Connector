package testentries;

import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.resources.ResourceLocation;

/** Makes a trigger of a class only its own package sees, as mods write them (outside the layer's packages). */
public final class HiddenTriggers1201 {
    private HiddenTriggers1201() {}

    public static PlayerTrigger make() {
        return new Hidden();
    }

    static class Hidden extends PlayerTrigger {
        public ResourceLocation getId() {
            return ResourceLocation.parse("triggertest:rang");
        }
    }
}
