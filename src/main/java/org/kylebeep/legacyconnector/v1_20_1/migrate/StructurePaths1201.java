package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import net.minecraft.FileUtil;
import net.minecraft.ResourceLocationException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Where a saved structure lies: 1.14 to 1.20.1 answered the plain path; the one method 1.21.1 has left refuses names that a file could not have everywhere. */
public final class StructurePaths1201 {
    private StructurePaths1201() {}

    /** {@code manager.getPathToGeneratedStructure(id, extension)} (1.19 to 1.20.1), {@code createPathToStructure(id, extension)} before. */
    public static Path generated(StructureTemplateManager manager, ResourceLocation id, String extension) {
        // <generated>/a/structures/b.nbt: the directory is a private field, a name nothing is wrong with leads back to it
        Path known = manager.createAndValidatePathToGeneratedStructure(ResourceLocation.fromNamespaceAndPath("a", "b"), ".nbt");
        return path(known.getParent().getParent().getParent(), id, extension);
    }

    /** The static {@code StructureTemplateManager.createPathToStructure(directory, id, extension)}. */
    public static Path path(Path generated, ResourceLocation id, String extension) {
        try {
            return FileUtil.createPathToResource(generated.resolve(id.getNamespace()).resolve("structures"), id.getPath(), extension);
        } catch (InvalidPathException e) {
            throw new ResourceLocationException("Invalid resource path: " + id, e);
        }
    }
}
