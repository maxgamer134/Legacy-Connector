package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.BuiltInMetadata;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.VanillaPackResourcesBuilder;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import org.kylebeep.legacyconnector.v1_19_2.migrate.OwnPackRepository1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackConstructor1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RepositorySource1192;

/**
 * 1.16's resource and data pack members that 1.21.1 reshaped (forward stage A1, mc-calls.tsv block {@code r10-other-mc}; the folder source is
 * {@link FolderRepositorySource1165}, zip packs {@link PackFiles1165}).
 */
public final class PackRepositories1165 {
    private PackRepositories1165() {
    }

    /** 1.16's {@code version.getPackVersion()}: the resource pack format (1.18 asks for the pack type; 1.16 had one number, the resource pack's). */
    public static int getPackVersion(WorldVersion version) {
        return version.getPackVersion(PackType.CLIENT_RESOURCES);
    }

    /**
     * 1.16's {@code new VanillaPackResources(namespaces...)}: the game's own assets and data of those namespaces, read from the game jar (1.19.3 builds
     * it with {@link VanillaPackResourcesBuilder}), with the vanilla data pack's description.
     */
    public static VanillaPackResources newVanillaPack(String[] namespaces) {
        PackMetadataSection meta = new PackMetadataSection(Component.translatable("dataPack.vanilla.description"),
                SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA), Optional.empty());
        return new VanillaPackResourcesBuilder()
                .setMetadata(BuiltInMetadata.of(PackMetadataSection.TYPE, meta))
                .exposeNamespace(namespaces)
                .applyDevelopmentConfig()
                .pushJarResources()
                .build(new PackLocationInfo("vanilla", Component.translatable("dataPack.vanilla.name"), PackSource.BUILT_IN, Optional.empty()));
    }

    /** 1.16's {@code pack.getRootResource(name)}: the file at the pack's root (a legacy pack class answers its own); a missing file throws, as in 1.16. */
    public static InputStream getRootResource(PackResources pack, String name) throws IOException {
        if (pack instanceof PackResources1192.Root legacy) return legacy.getRootResource(name);
        var supplier = pack.getRootResource(name.split("/"));
        if (supplier == null) throw new FileNotFoundException(name);
        return supplier.get();
    }

    /** 1.16's {@code PackSource.decorating(key)}: a source that shows a pack's name followed by the translated key, in grey. */
    public static PackSource decorating(String key) {
        Component source = Component.translatable(key);
        return PackSource.create(name -> Component.translatable("pack.nameAndSource", name, source).withStyle(ChatFormatting.GRAY), true);
    }

    /** 1.16's {@code new PackRepository(constructor, sources...)}: the sources make their packs with that constructor (1.19.3 dropped it). */
    public static PackRepository newPackRepository(PackConstructor1192 constructor, RepositorySource1192[] sources) {
        return new OwnPackRepository1192(constructor, sources);
    }

    /** 1.16's {@code repository.close()}: closed the packs it held open; 1.21.1's packs open their resources only while read. Nothing to do. */
    public static void close(PackRepository repository) {
    }
}
