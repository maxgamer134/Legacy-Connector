package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Optional;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITagManager;
import mekanism.api.chemical.Chemical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/** Mekanism 10.4's {@code ChemicalTags} (1.20.1): the tags of the four registries, which are one in 10.7. */
public class ChemicalTags {
    public static final ChemicalTags GAS = new ChemicalTags(ChemicalKind.GAS);
    public static final ChemicalTags INFUSE_TYPE = new ChemicalTags(ChemicalKind.INFUSION);
    public static final ChemicalTags PIGMENT = new ChemicalTags(ChemicalKind.PIGMENT);
    public static final ChemicalTags SLURRY = new ChemicalTags(ChemicalKind.SLURRY);

    private final ChemicalKind kind;

    private ChemicalTags(ChemicalKind kind) {
        this.kind = kind;
    }

    @SuppressWarnings("unchecked")
    private ITagManager<Chemical> tags() {
        return ((IForgeRegistry<Chemical>) ChemicalCompat.registry(kind)).tags();
    }

    public TagKey<Chemical> tag(ResourceLocation name) {
        return tags().createTagKey(name);
    }

    public Optional<ITagManager<Chemical>> getManager() {
        return Optional.of(tags());
    }
}
