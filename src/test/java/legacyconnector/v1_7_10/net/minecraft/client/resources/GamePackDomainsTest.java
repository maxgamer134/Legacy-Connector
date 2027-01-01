package legacyconnector.v1_7_10.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites;

/** The game's resource manager shows the packs of the mods' jars by domain, as 1.7.10's did; a library that lists files walks them (GTNHLib's block models). */
@SuppressWarnings({"unchecked", "rawtypes"})
class GamePackDomainsTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    Path dir;
    private final List<Object> before = List.of(LegacyResourcePacks.DEFAULT_PACKS.toArray());

    @AfterEach
    void restore() throws Exception {
        var added = LegacyResourcePacks.class.getDeclaredField("ADDED"); // what addResourcePack gave the game
        added.setAccessible(true);
        ((List<?>) added.get(null)).removeIf(p -> p instanceof Counting);
        LegacyResourcePacks.DEFAULT_PACKS.clear();
        LegacyResourcePacks.DEFAULT_PACKS.addAll(before);
    }

    private static final class Counting extends FileResourcePack {
        int asked;

        Counting(Path jar) {
            super(jar.toFile());
        }

        @Override
        public Set getResourceDomains() {
            asked++;
            return super.getResourceDomains();
        }
    }

    private Counting pack(String jar, String... files) throws Exception {
        Path path = dir.resolve(jar);
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String f : files) {
                zip.putNextEntry(new ZipEntry(f));
                zip.write('{');
                zip.closeEntry();
            }
        }
        return new Counting(path);
    }

    private static List<Object> packs(Object manager) {
        return assertInstanceOf(FallbackResourceManager.class, manager).resourcePacks;
    }

    @Test
    void theModsPacksStandInTheirDomains() throws Exception {
        Counting a = pack("a.jar", "assets/alpha/blockstates/x.json", "assets/shared/a.txt"), b = pack("b.jar", "assets/shared/b.txt");
        LegacyResourcePacks.DEFAULT_PACKS.clear();
        LegacyResourcePacks.DEFAULT_PACKS.add(a);
        SimpleReloadableResourceManager game = new LegacySprites.ModResources();
        assertEquals(0, a.asked, "nobody looked yet");
        assertEquals(Set.of("minecraft", "alpha", "shared"), game.domainResourceManagers.keySet());
        assertEquals(List.of(DefaultResourcePack.mcc$INSTANCE), packs(game.domainResourceManagers.get("minecraft")), "the game's own assets");
        assertEquals(List.of(a), packs(game.domainResourceManagers.get("alpha")));
        LegacyResourcePacks.DEFAULT_PACKS.add(b);
        assertEquals(List.of(a, b), packs(game.domainResourceManagers.get("shared")), "a pack that came since");
        int asked = a.asked;
        for (Object e : game.domainResourceManagers.entrySet()) assertNotNull(e);
        assertEquals(asked, a.asked, "the same packs are not read again");
    }

    @Test
    void theLayersOwnLookupsSeeOnlyWhatModsAdded() throws Exception {
        Counting jar = pack("a.jar", "assets/alpha/a.txt"), added = pack("added.jar", "assets/alpha/b.txt");
        LegacyResourcePacks.DEFAULT_PACKS.clear();
        LegacyResourcePacks.DEFAULT_PACKS.add(jar);
        SimpleReloadableResourceManager game = new LegacySprites.ModResources();
        assertNull(game.mcc$added("alpha"));
        assertEquals(0, jar.asked, "the look-up does not read the jars");
        assertNotNull(game.domainResourceManagers.get("alpha"));
        assertNull(game.mcc$added("alpha"), "the modern game has the jar's files");
        FallbackResourceManager alpha = (FallbackResourceManager) game.domainResourceManagers.get("alpha");
        alpha.addResourcePack(added);
        assertSame(alpha, game.mcc$added("alpha"));
        assertNull(alpha.mcc$packWith(new ResourceLocation("alpha", "a.txt")));
        assertSame(added, alpha.mcc$packWith(new ResourceLocation("alpha", "b.txt")));
        LegacyResourcePacks.DEFAULT_PACKS.add(pack("late.jar", "assets/alpha/c.txt"));
        assertSame(added, packs(game.domainResourceManagers.get("alpha")).get(2), "a mod's pack stays on top");
        // a manager of the mod's own is left alone
        IResourceManager own = new FallbackResourceManager(null) {};
        game.domainResourceManagers.put("mine", own);
        assertSame(own, game.domainResourceManagers.get("mine"));
        game.domainResourceManagers.clear();
        assertTrue(game.domainResourceManagers.containsKey("alpha"), "a cleared manager is filled again");
    }
}
