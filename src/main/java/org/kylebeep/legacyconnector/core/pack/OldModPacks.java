package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforgespi.language.IModFileInfo;

/**
 * The pack of a jar written for Minecraft 1.12.2 or older serves no data: data packs came with 1.13, so the game never looked into a {@code data/}
 * folder of such a jar. A mod may have one all the same, for code of its own; read as a data pack its old names broke the game's tags (one unknown
 * id drops the whole tag, {@code minecraft:logs} for example). The files stay in the jar, where the mod reads them. What the layer itself makes for
 * these mods comes from its generated packs. The one exception are the structure files the loader copied from the mod's {@code assets/} to where the game
 * has them since 1.13 ({@code data/<mod>/structure/*.nbt}): they name nothing of the game's data, and structure blocks, {@code /place template} and viewers
 * find them only there.
 */
public final class OldModPacks extends PathPackResources.PathResourcesSupplier {
    /** Written into every translated jar by the loader ({@code Provenance.RESOURCE}). */
    private static final String PROVENANCE = "META-INF/legacyconnector/provenance.json";

    private final Path root;

    private OldModPacks(Path root) {
        super(root);
        this.root = root;
    }

    /** The supplier of a mod file's pack: without data for a jar older than 1.13, NeoForge's for every other file. */
    public static Pack.ResourcesSupplier forMod(IModFileInfo file, Pack.ResourcesSupplier neoforge) {
        if (file == null || file.getFile() == null || !(neoforge instanceof PathPackResources.PathResourcesSupplier)) return neoforge;
        Path root = org.kylebeep.legacyconnector.core.ModFileRoots.of(file.getFile());
        return beforeDataPacks(root) ? new OldModPacks(root) : neoforge;
    }

    /** True for a translated jar of 1.12.2 or older; jars of 1.13.2 and later are hosted as 1.20.1. */
    static boolean beforeDataPacks(Path root) {
        Path provenance = root.resolve(PROVENANCE);
        if (!Files.isRegularFile(provenance)) return false;
        try {
            var json = JsonParser.parseString(Files.readString(provenance, StandardCharsets.UTF_8)).getAsJsonObject();
            return json.has("legacyVersion") && !"1.20.1".equals(json.get("legacyVersion").getAsString());
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public PackResources openPrimary(PackLocationInfo location) {
        return new WithoutData(location, root);
    }

    static final class WithoutData extends PathPackResources {
        private static final String STRUCTURES = "structure/";
        private final Path root;

        WithoutData(PackLocationInfo location, Path root) {
            super(location, root);
            this.root = root;
        }

        @Override
        public IoSupplier<java.io.InputStream> getResource(PackType type, Identifier id) {
            return type != PackType.SERVER_DATA || structure(id.getPath()) ? super.getResource(type, id) : null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type != PackType.SERVER_DATA) super.listResources(type, namespace, path, output);
            else if ((path + "/").startsWith(STRUCTURES)) {
                super.listResources(type, namespace, path, (id, file) -> {
                    if (structure(id.getPath())) output.accept(id, file);
                });
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            Set<String> namespaces = super.getNamespaces(type);
            if (type != PackType.SERVER_DATA) return namespaces;
            Set<String> out = new java.util.HashSet<>();
            for (String ns : namespaces) if (Files.isDirectory(root.resolve("data").resolve(ns).resolve("structure"))) out.add(ns);
            return out;
        }

        private static boolean structure(String path) {
            return path.startsWith(STRUCTURES) && path.endsWith(".nbt");
        }
    }
}
