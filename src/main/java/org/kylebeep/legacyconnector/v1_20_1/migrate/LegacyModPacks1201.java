package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.neoforged.neoforgespi.language.IModFileInfo;

/**
 * The own resources of a hosted Forge mod, opened the way Forge 1.19.2-1.20.1 made them: Forge built each mod's pack in
 * {@code ResourcePackLoader.createPackForMod(IModFileInfo)}, which returned the pack ({@code PathPackResources}), and mods' mixins hook that method to
 * set the pack up (a texture library reads the mod's {@code pack.mcmeta} there and gives the pack an overrides folder). NeoForge 1.21.1's
 * {@code createPackForMod} returns a supplier that opens a vanilla path pack, so the old method is never called for the real packs.
 *
 * <p>{@code ResourcePackLoaderLegacy1201Mixin} gives the mod files of hosted mods this supplier instead: each time the game opens the pack it is the
 * old {@code createPackForMod}'s answer (the layer's {@code legacyconnector.v1_20_1...ResourcePackLoader}, with every legacy injection into it), for
 * the location NeoForge asked for. Overlays are opened as NeoForge's supplier opens them.
 */
public final class LegacyModPacks1201 extends PathPackResources.PathResourcesSupplier {
    /** The location NeoForge opens the pack at, while the old {@code createPackForMod} builds it. */
    private static final ThreadLocal<PackLocationInfo> OPENING = new ThreadLocal<>();

    private final IModFileInfo file;

    public LegacyModPacks1201(IModFileInfo file) {
        super(org.kylebeep.legacyconnector.core.ModFileRoots.of(file.getFile()));
        this.file = file;
    }

    /** True for a mod file whose mods the layer hosts as Forge 1.20.1 (also 1.19.2 and 1.18.2 jars). */
    public static boolean hosted(IModFileInfo file) {
        return hosted(file, org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds());
    }

    static boolean hosted(IModFileInfo file, java.util.Set<String> ids) {
        if (file == null || file.getFile() == null || ids.isEmpty()) return false;
        for (var mod : file.getMods()) if (ids.contains(mod.getModId())) return true;
        return false;
    }

    @Override
    public PackResources openPrimary(PackLocationInfo location) {
        PackLocationInfo was = OPENING.get();
        OPENING.set(location);
        try {
            return legacyconnector.v1_20_1.net.minecraftforge.resource.ResourcePackLoader.createPackForMod(file);
        } finally {
            if (was == null) OPENING.remove();
            else OPENING.set(was);
        }
    }

    /** The location the pack being built is opened at, or null when a mod calls the old {@code createPackForMod} itself. */
    public static PackLocationInfo opening() {
        return OPENING.get();
    }

    /** Wraps NeoForge's supplier for a hosted mod's file; any other file keeps NeoForge's. */
    public static Pack.ResourcesSupplier forMod(IModFileInfo file, Pack.ResourcesSupplier neoforge) {
        return hosted(file) && neoforge instanceof PathPackResources.PathResourcesSupplier ? new LegacyModPacks1201(file) : neoforge;
    }
}
