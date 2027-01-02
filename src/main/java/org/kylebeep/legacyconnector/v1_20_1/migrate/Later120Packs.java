package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;

/**
 * The resource and data packs of NeoForge 20.2 to 20.4 mods. Their {@code Pack.ResourcesSupplier} opened a pack by its id (twice: {@code openPrimary} and
 * {@code openFull}); 1.21.1 hands a {@link PackLocationInfo} instead. A mod's own suppliers are bridged (mc-bridges rows), its calls come here.
 */
public final class Later120Packs {
    private Later120Packs() {}

    private static PackLocationInfo info(String id, Component title, PackSource source) {
        return new PackLocationInfo(id, title, source, Optional.empty());
    }

    private static PackLocationInfo info(String id) {
        return info(id, Component.literal(id), PackSource.DEFAULT);
    }

    /** The id a bridged supplier of the mod is opened with. */
    public static String id(PackLocationInfo info) {
        return info.id();
    }

    public static PackResources openPrimary(Pack.ResourcesSupplier supplier, String id) {
        return supplier.openPrimary(info(id));
    }

    public static PackResources openFull(Pack.ResourcesSupplier supplier, String id, Pack.Metadata metadata) {
        return supplier.openFull(info(id), metadata);
    }

    /** {@code Pack.create(id, title, required, supplier, info, position, fixedPosition, source)}. */
    public static Pack create(String id, Component title, boolean required, Pack.ResourcesSupplier supplier, Pack.Metadata metadata,
            Pack.Position position, boolean fixedPosition, PackSource source) {
        return new Pack(info(DataContainment1201.ownPack(id), title, source), supplier, metadata,
                new PackSelectionConfig(required, position, fixedPosition));
    }

    /** {@code Pack.readMetaAndCreate(id, title, required, supplier, type, position, source)}. */
    public static Pack readMetaAndCreate(String id, Component title, boolean required, Pack.ResourcesSupplier supplier, PackType type,
            Pack.Position position, PackSource source) {
        return Pack.readMetaAndCreate(info(DataContainment1201.ownPack(id), title, source), supplier, type,
                new PackSelectionConfig(required, position, false));
    }

    /** {@code Pack.readPackInfo(id, supplier, packFormat)}. */
    public static Pack.Metadata readPackInfo(String id, Pack.ResourcesSupplier supplier, int packFormat) {
        return Pack.readPackMetadata(info(id), supplier, packFormat);
    }

    /** {@code new Pack.Info(description, compatibility, features, overlays, hidden)}; 1.21.1 reads whether a pack is hidden from the pack itself. */
    public static Pack.Metadata metadata(Component description, PackCompatibility compatibility, FeatureFlagSet features, List<String> overlays,
            boolean hidden) {
        return new Pack.Metadata(description, compatibility, features, overlays);
    }

    public static PathPackResources.PathResourcesSupplier pathSupplier(Path path, boolean builtin) {
        return new PathPackResources.PathResourcesSupplier(path);
    }

    public static FilePackResources.FileResourcesSupplier fileSupplier(File file, boolean builtin) {
        return new FilePackResources.FileResourcesSupplier(file);
    }

    public static FilePackResources.FileResourcesSupplier fileSupplier(Path file, boolean builtin) {
        return new FilePackResources.FileResourcesSupplier(file);
    }
}
