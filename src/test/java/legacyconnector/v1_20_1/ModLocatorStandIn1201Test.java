package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.cpw.mods.modlauncher.api.INameMappingService;
import legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator;
import net.neoforged.neoforgespi.locating.IModFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The stand-ins for Forge's mod locator and FML's naming function (see {@link Early1201#modFileLocator} and {@link Early1201#nameFunction}). */
class ModLocatorStandIn1201Test {
    /** A mod file whose resources are the files under {@code root}. */
    private static IModFile modFile(Path root) {
        return (IModFile) Proxy.newProxyInstance(IModFile.class.getClassLoader(), new Class<?>[] {IModFile.class}, (proxy, method, args) -> {
            if (method.getName().equals("findResource")) {
                Path p = root;
                for (String part : (String[]) args[0]) p = p.resolve(part.startsWith("/") ? part.substring(1) : part);
                return p;
            }
            if (method.getName().equals("getFilePath")) return root;
            throw new UnsupportedOperationException(method.getName());
        });
    }

    @Test
    void theLocatorServesTheModFilesOwnResources(@TempDir Path root) throws Exception {
        Path lang = root.resolve("assets/twilightforest/lang/en_us.json");
        Files.createDirectories(lang.getParent());
        Files.writeString(lang, "{}");
        IModFile file = modFile(root);
        IModLocator locator = Early1201.modFileLocator(file);
        // Forge 36's resource pack: findPath(file, "assets/...") then Files.exists / newInputStream / walk
        Path found = locator.findPath(file, "assets/twilightforest/lang/en_us.json");
        assertTrue(Files.exists(found));
        assertEquals("{}", Files.readString(found));
        assertTrue(!Files.exists(locator.findPath(file, "assets/twilightforest/lang/xx_xx.json")), "an absent resource is a path that does not exist");
        assertTrue(Files.isDirectory(locator.findPath(file, "assets")));
        List<Path> scanned = new ArrayList<>();
        locator.scanFile(file, scanned::add);
        assertEquals(1, scanned.size());
        assertTrue(locator.isValid(file));
        assertEquals(List.of(), locator.scanMods());
    }

    @Test
    void srgNamesAreTheGamesNames() {
        var f = Early1201.nameFunction("srg");
        assertTrue(f.isPresent());
        assertEquals("m_1234_", f.get().apply(INameMappingService.Domain.METHOD, "m_1234_"));
        assertEquals("func_71410_x", f.get().apply(INameMappingService.Domain.METHOD, "func_71410_x"));
        assertTrue(Early1201.nameFunction("mcp").isEmpty(), "no other naming has a function, as in Forge without a service");
    }
}
