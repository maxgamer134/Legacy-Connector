package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Arguments for constructors 1.21.1 reshaped, and members it dropped, that 1.18.2 / 1.19.2 mods use. The rows that name these are {@code =args} rows, so
 * a mod's {@code super(...)} and its {@code new} take them alike.
 */
public final class Ctors1192 {
    private Ctors1192() {}

    // new Pack(id, title, required, resources, metadata, type, position, source), the 1.18.2 / 1.19.2 constructor

    public static PackLocationInfo packLocation(String id, Component title, PackSource source) {
        return new PackLocationInfo(org.kylebeep.legacyconnector.v1_20_1.migrate.DataContainment1201.ownPack(id), title, source, Optional.empty());
    }

    /**
     * As 1.20.1's one-method supplier: the later stage's class table names the game's {@code Pack.ResourcesSupplier} that, in this call too, and its
     * row for the reshaped constructor makes the 1.21.1 one from it.
     */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyResourcesSupplier packSupplier(Supplier<PackResources> resources) {
        return id -> resources.get();
    }

    /** The mod's description; it made its own pack, so the pack is taken as compatible (as the game's own built-in packs are). */
    public static Pack.Metadata packMetadata(PackMetadataSection section, PackType type) {
        Component description = section == null ? Component.empty() : section.description();
        return new Pack.Metadata(description, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
    }

    public static PackSelectionConfig packSelection(boolean required, Pack.Position position) {
        return new PackSelectionConfig(required, position, false);
    }

    /** For a subclass's {@code super(...)} of the constructor 1.19.3 removed: the compatibility and the hidden mark the mod passed. */
    public static Pack.Metadata packDescribed(Component description, PackCompatibility compatibility) {
        return packDescribed(description, compatibility, false);
    }

    public static Pack.Metadata packDescribed(Component description, PackCompatibility compatibility, boolean hidden) {
        return new Pack.Metadata(description, compatibility, FeatureFlagSet.of(), List.of(), hidden);
    }

    public static PackSelectionConfig packPlaced(boolean required, Pack.Position position, boolean fixedPosition) {
        return new PackSelectionConfig(required, position, fixedPosition);
    }

    /** The frequency rule a structure placement had before it could choose one. */
    public static StructurePlacement.FrequencyReductionMethod everyTime() {
        return StructurePlacement.FrequencyReductionMethod.DEFAULT;
    }

    public static Optional<StructurePlacement.ExclusionZone> noExclusionZone() {
        return Optional.empty();
    }

    /**
     * {@code new BoatModel(root, chest)}: 1.21.1's constructor looks for a {@code water_patch} part, which a mod's own boat layer does not have. The mod's
     * parts stay, the game's water patch is added to them.
     */
    public static ModelPart boatRoot(ModelPart root, boolean chest) {
        if (root == null) return Render1192.boatBodyModel(chest).bakeRoot();
        if (root.hasChild("water_patch")) return root;
        Map<String, ModelPart> parts = new HashMap<>(Ctors1192.<Map<String, ModelPart>>read(root, "children"));
        parts.put("water_patch", Render1192.boatBodyModel(chest).bakeRoot().getChild("water_patch"));
        return new ModelPart(read(root, "cubes"), parts);
    }

    /** {@code Pools.forceBootstrap()}: the template pools are data now, loaded with the world. */
    public static void poolsBootstrapped() {
    }

    /** {@code Registry.checkRegistry(registry)}: the old start-up check that a built-in registry had entries. */
    public static void registryChecked(Registry<?> registry) {
    }

    /** {@code MobEffectInstance.noCounter = x} (hides the duration in the inventory): 1.21.1 has no such field. */
    public static void setNoCounter(MobEffectInstance effect, boolean noCounter) {
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(ModelPart part, String field) {
        try {
            return (T) ObfuscationReflectionHelper.findField(ModelPart.class, field).get(part);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
