package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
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
        Path root = file.getFile().getSecureJar().getRootPath();
        return beforeDataPacks(root) ? new OldModPacks(root) : neoforge;
    }

    /** True for a translated jar of 1.12.2 or older; jars of 1.13.2 and later are hosted as 1.20.1. */
    static boolean beforeDataPacks(Path root) {
        return hostedAs(root) != null;
    }

    /** The version a jar of 1.12.2 or older is hosted as; null for every other file. */
    static String hostedAs(Path root) {
        Path provenance = root.resolve(PROVENANCE);
        if (!Files.isRegularFile(provenance)) return null;
        try {
            var json = JsonParser.parseString(Files.readString(provenance, StandardCharsets.UTF_8)).getAsJsonObject();
            String version = json.has("legacyVersion") ? json.get("legacyVersion").getAsString() : "1.20.1";
            return version.equals("1.20.1") ? null : version;
        } catch (IOException | RuntimeException e) {
            return null;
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
        public IoSupplier<java.io.InputStream> getResource(PackType type, ResourceLocation id) {
            if (type != PackType.SERVER_DATA) return oldNames(id) ? null : super.getResource(type, id);
            return structure(id.getPath()) ? super.getResource(type, id) : null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type != PackType.SERVER_DATA) {
                if (!namespace.equals("minecraft") || !(path + "/").startsWith(BLOCK_STATES)) super.listResources(type, namespace, path, output);
                else super.listResources(type, namespace, path, (id, file) -> {
                    if (!oldNames(id)) output.accept(id, file);
                });
            }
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

        private static final String BLOCK_STATES = "blockstates/";

        /**
         * A block state file for one of the game's own blocks. It names the variants of before 1.13 ({@code normal}, {@code variant=oak}), which none of today's
         * states has: the game drew the missing model. What it says is written out in today's names in the layer's generated pack, and the mod itself reads
         * the file in the jar. A block of the {@code minecraft} namespace that is a mod's own is not the game's.
         */
        static boolean oldNames(ResourceLocation id) {
            if (!id.getNamespace().equals("minecraft") || !id.getPath().startsWith(BLOCK_STATES) || !id.getPath().endsWith(".json")) return false;
            var name = ResourceLocation.tryBuild("minecraft", id.getPath().substring(BLOCK_STATES.length(), id.getPath().length() - ".json".length()));
            var block = name == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(name).orElse(null);
            return block != null && block.getClass().getName().startsWith("net.minecraft.");
        }

        private static boolean structure(String path) {
            return path.startsWith(STRUCTURES) && path.endsWith(".nbt");
        }
    }
}
