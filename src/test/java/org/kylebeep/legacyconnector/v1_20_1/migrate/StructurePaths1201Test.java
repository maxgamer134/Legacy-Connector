package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import net.minecraft.ResourceLocationException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;

/** The file of a saved structure, asked the way mods for 1.14 to 1.20.1 do. */
class StructurePaths1201Test {
    private static final String MANAGER = "net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager";
    private static final String ID = "Lnet/minecraft/resources/ResourceLocation;", TEXT = "Ljava/lang/String;", PATH = "Ljava/nio/file/Path;";
    private static final Path DIRECTORY = Path.of("world", "generated");
    private static StructureTemplateManager manager;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        manager = (StructureTemplateManager) ((sun.misc.Unsafe) field.get(null)).allocateInstance(StructureTemplateManager.class);
        var directory = StructureTemplateManager.class.getDeclaredField("generatedDir");
        directory.setAccessible(true);
        directory.set(manager, DIRECTORY);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mod", path);
    }

    @Test
    void theManagerTellsWhereAStructureLies() {
        Path expected = DIRECTORY.resolve("mod").resolve("structures").resolve("houses").resolve("one.nbt");
        assertEquals(expected, OneCall1201.virtual("1.20.1", MANAGER, "getPathToGeneratedStructure", "(" + ID + TEXT + ")" + PATH, manager, id("houses/one"), ".nbt"));
        assertEquals(expected, OneCall1201.virtual("1.19.2", MANAGER, "getPathToGeneratedStructure", "(" + ID + TEXT + ")" + PATH, manager, id("houses/one"), ".nbt"));
        assertEquals(expected, OneCall1201.virtual("1.18.2", MANAGER, "createPathToStructure", "(" + ID + TEXT + ")" + PATH, manager, id("houses/one"), ".nbt"));
        assertEquals(expected, OneCall1201.virtual("1.16.5", MANAGER, "createPathToStructure", "(" + ID + TEXT + ")" + PATH, manager, id("houses/one"), ".nbt"));
    }

    @Test
    void anyDirectoryCanBeAskedFor() {
        assertEquals(Path.of("out", "mod", "structures", "one.snbt"),
                OneCall1201.ofStatic("1.20.1", MANAGER, "createPathToStructure", "(" + PATH + ID + TEXT + ")" + PATH, Path.of("out"), id("one"), ".snbt"));
    }

    /** 1.21.1's own method refuses these; the old one left that to its callers. */
    @Test
    void aNameIsNotJudged() {
        assertThrows(ResourceLocationException.class, () -> manager.createAndValidatePathToGeneratedStructure(id("a/../b"), ".nbt"));
        assertEquals(DIRECTORY.resolve("mod").resolve("structures").resolve("a").resolve("..").resolve("b.nbt"), StructurePaths1201.generated(manager, id("a/../b"), ".nbt"));
    }
}
