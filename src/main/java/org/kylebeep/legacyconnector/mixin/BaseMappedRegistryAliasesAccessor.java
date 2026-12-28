package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.BaseMappedRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A registry's aliases, so the ones a world's missing-mappings step added ({@code MissingMappings1201}) come off again when the world closes. */
@Mixin(BaseMappedRegistry.class)
public interface BaseMappedRegistryAliasesAccessor {
    @Accessor("aliases")
    Map<Identifier, Identifier> legacyconnector$aliases();
}
