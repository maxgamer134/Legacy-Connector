package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.14.4's resource manager without a namespace: names none, answers and lists the files of all, the last pack first. */
class AllNamespaces1144Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void filesOfEveryNamespace(@TempDir Path dir) throws Exception {
        var manager = AllNamespaces1144.of(PackType.SERVER_DATA);
        assertEquals(Set.of(), manager.getNamespaces());
        manager.push(pack(dir, "first", "one", "two"));
        manager.push(pack(dir, "second", "two"));
        assertEquals(Set.of(), manager.getNamespaces());
        var listed = manager.listResources("things", id -> id.getPath().endsWith(".txt"));
        assertEquals(List.of("one:things/a.txt", "two:things/a.txt"), listed.keySet().stream().map(ResourceLocation::toString).toList());
        ResourceLocation both = ResourceLocation.parse("two:things/a.txt");
        try (var in = listed.get(both).open()) {
            assertEquals("second", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        try (var in = manager.getResource(both).orElseThrow().open()) {
            assertEquals("second", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertEquals(2, manager.listResourceStacks("things", id -> true).get(both).size());
        assertTrue(manager.getResource(ResourceLocation.parse("three:things/a.txt")).isEmpty());
    }

    private static PathPackResources pack(Path dir, String name, String... namespaces) throws Exception {
        Path root = dir.resolve(name);
        for (String namespace : namespaces) {
            Path file = root.resolve("data/" + namespace + "/things/a.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, name);
        }
        return new PathPackResources(new PackLocationInfo(name, Component.literal(name), PackSource.DEFAULT, Optional.empty()), root);
    }
}
