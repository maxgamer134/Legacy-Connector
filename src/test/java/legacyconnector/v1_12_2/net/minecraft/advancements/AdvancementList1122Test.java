package legacyconnector.v1_12_2.net.minecraft.advancements;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.JsonUtils;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.FakePlayer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.ServerAdvancementManager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The advancement manager answers from a list mods reach by reflection: what they take out or put in is gone from or in the game's advancements. */
class AdvancementList1122Test {
    private static java.lang.reflect.Field current;
    private MinecraftServer server;
    private ServerAdvancementManager game;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
    }

    @BeforeEach
    void run() throws Exception {
        server = BlocksLevel.of(Map.of()).withServer().getServer();
        game = new ServerAdvancementManager(null);
        var data = Allocated.of(ReloadableServerResources.class);
        Allocated.set(data, ReloadableServerResources.class, "advancements", game);
        var packs = Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources")
                .getDeclaredConstructor(net.minecraft.server.packs.resources.CloseableResourceManager.class, ReloadableServerResources.class);
        packs.setAccessible(true);
        Allocated.set(server, MinecraftServer.class, "resources", packs.newInstance(null, data));
        // not RegistryLayer.createRegistryAccess: that closes the game's registries for every test after this one
        var layers = Allocated.of(net.minecraft.core.LayeredRegistryAccess.class);
        Allocated.set(layers, net.minecraft.core.LayeredRegistryAccess.class, "composite",
                net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
        Allocated.set(server, MinecraftServer.class, "registries", layers);
        var read = new HashMap<net.minecraft.resources.ResourceLocation, AdvancementHolder>();
        for (var holder : List.of(holder("coils:root", null), holder("coils:wire", "coils:root"), holder("coils:spool", "coils:wire"))) read.put(holder.id(), holder);
        game.advancements = Map.copyOf(read);
        game.tree().addAll(read.values());
        current.set(null, server);
    }

    @AfterEach
    void stop() throws Exception {
        current.set(null, null);
    }

    private static AdvancementHolder holder(String id, String parent) {
        return new AdvancementHolder(net.minecraft.resources.ResourceLocation.parse(id), new net.minecraft.advancements.Advancement(
                Optional.ofNullable(parent).map(net.minecraft.resources.ResourceLocation::parse), Optional.empty(),
                net.minecraft.advancements.AdvancementRewards.EMPTY, Map.of(), new net.minecraft.advancements.AdvancementRequirements(List.of()), false));
    }

    private static AdvancementList list() throws Exception {
        var field = AdvancementManager.class.getDeclaredField("ADVANCEMENT_LIST");
        field.setAccessible(true);
        return (AdvancementList) field.get(null);
    }

    private static Advancement.Builder builder(String parent) {
        return JsonUtils.gsonDeserialize(AdvancementManager.GSON, "{\"parent\": \"" + parent + "\", \"criteria\": {\"never\": {\"trigger\": \"minecraft:impossible\"}}}",
                Advancement.Builder.class);
    }

    private Set<String> names() {
        var out = new TreeSet<String>();
        for (var a : AdvancementManager.INSTANCE.getAdvancements()) out.add(a.getId().getPath());
        var known = new TreeSet<String>();
        for (var holder : game.getAllAdvancements()) known.add(holder.id().getPath());
        assertEquals(known, out, "the game's two tables");
        return out;
    }

    @Test
    void whatAModAddsIsInTheGame() throws Exception {
        Map<ResourceLocation, Advancement.Builder> more = new HashMap<>();
        more.put(new ResourceLocation("coils:made_below"), builder("coils:made"));
        more.put(new ResourceLocation("coils:made"), builder("coils:root"));
        more.put(new ResourceLocation("coils:lost"), builder("coils:nowhere"));
        list().loadAdvancements(more);
        assertEquals(Set.of("root", "wire", "spool", "made", "made_below"), names());
        assertEquals(Set.of(new ResourceLocation("coils:lost")), more.keySet());
        var made = game.get(net.minecraft.resources.ResourceLocation.parse("coils:made_below"));
        assertEquals(Set.of("never"), made.value().criteria().keySet());
        assertEquals("coils:made", AdvancementManager.INSTANCE.getAdvancement(new ResourceLocation("coils:made_below")).getParent().getId().toString());
    }

    private static Object field(String name) throws Exception {
        var field = AdvancementList.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(list());
    }

    /** Mods reach the list's own fields by name. */
    @Test
    @SuppressWarnings("unchecked")
    void theFieldsShowTheTree() throws Exception {
        var all = (Map<ResourceLocation, Advancement>) field("advancements");
        var roots = (Set<Advancement>) field("roots");
        var others = (Set<Advancement>) field("nonRoots");
        var root = AdvancementManager.INSTANCE.getAdvancement(new ResourceLocation("coils:root"));
        assertEquals(3, all.size());
        assertEquals(root, all.get(new ResourceLocation("coils:root")));
        assertEquals(Set.of(root), roots);
        assertEquals(2, others.size());
        all.remove(new ResourceLocation("coils:wire"));
        assertEquals(Set.of("root"), names());
        assertEquals(0, others.size());
    }

    @Test
    void whatAModTakesOutIsGoneWithWhatHangsOnIt() throws Exception {
        list().removeAll(Set.of(new ResourceLocation("coils:wire"), new ResourceLocation("coils:unknown")));
        assertEquals(Set.of("root"), names());
        assertNull(AdvancementManager.INSTANCE.getAdvancement(new ResourceLocation("coils:spool")));
        assertEquals(0, com.google.common.collect.Iterables.size(AdvancementManager.INSTANCE.getAdvancement(new ResourceLocation("coils:root")).getChildren()));
        AdvancementManager.INSTANCE.reload();
        assertEquals(Set.of("root", "wire", "spool"), names());
    }

    @Test
    void oneThatIsReplacedKeepsWhatHangsOnIt() throws Exception {
        Map<ResourceLocation, Advancement.Builder> more = new HashMap<>();
        more.put(new ResourceLocation("coils:wire"), builder("coils:root"));
        list().loadAdvancements(more);
        assertEquals(Set.of("root", "wire", "spool"), names());
        assertEquals(Set.of("never"), game.get(net.minecraft.resources.ResourceLocation.parse("coils:wire")).value().criteria().keySet());
        assertEquals(1, com.google.common.collect.Iterables.size(AdvancementManager.INSTANCE.getAdvancement(new ResourceLocation("coils:root")).getChildren()));
    }

    /** What a mod does that loads them all again: it empties the list, asks the manager's own methods and adds its own. */
    @Test
    void aModLoadsThemAllAgain() throws Exception {
        var before = game.get(net.minecraft.resources.ResourceLocation.parse("coils:spool"));
        list().clear();
        assertEquals(Set.of(), names());
        var custom = AdvancementManager.class.getDeclaredMethod("loadCustomAdvancements");
        custom.setAccessible(true);
        @SuppressWarnings("unchecked")
        var all = (Map<ResourceLocation, Advancement.Builder>) custom.invoke(AdvancementManager.INSTANCE);
        var own = AdvancementManager.class.getDeclaredMethod("loadBuiltInAdvancements", Map.class);
        own.setAccessible(true);
        own.invoke(AdvancementManager.INSTANCE, all);
        all.put(new ResourceLocation("coils:made"), builder("coils:spool"));
        list().loadAdvancements(all);
        assertEquals(Set.of("root", "wire", "spool", "made"), names());
        assertSame(before, game.get(before.id()));
    }

    /** What {@code ForgeHooks.loadAdvancements} asks for: only the namespaces of the mods, and none that is in the map already. */
    @Test
    void theOnesOfSomeNamespacesAreRead() throws Exception {
        var more = holder("wires:root", null);
        var read = new HashMap<>(game.advancements);
        read.put(more.id(), more);
        game.advancements = Map.copyOf(read);
        game.tree().addAll(List.of(more));
        Map<ResourceLocation, Advancement.Builder> into = new HashMap<>();
        var own = builder("coils:root");
        into.put(new ResourceLocation("coils:wire"), own);
        ServerAdvancementList.read(into, "coils"::equals);
        assertEquals(Set.of(new ResourceLocation("coils:root"), new ResourceLocation("coils:wire"), new ResourceLocation("coils:spool")), into.keySet());
        assertSame(own, into.get(new ResourceLocation("coils:wire")));
    }

    private static final class Own extends AdvancementManager {
        int reloads;

        Own() {
            super(null);
        }

        @Override
        public void reload() {
            super.reload();
            reloads++;
            try {
                Map<ResourceLocation, Advancement.Builder> made = new HashMap<>();
                made.put(new ResourceLocation("coils:by_manager"), builder("coils:root"));
                list().loadAdvancements(made);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Test
    void aManagerOfAModLoadsWhenItIsMade() {
        var own = new Own();
        assertEquals(1, own.reloads);
        assertNotNull(own.getAdvancement(new ResourceLocation("coils:by_manager")));
        assertEquals(4, names().size());
    }

    private void write(java.nio.file.Path saves, String name, String json) throws Exception {
        var file = saves.resolve("a").resolve("data/advancements").resolve(name);
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, json);
    }

    /** The world's own folder, as the game goes: read when the world opens and when the game has read its data again. */
    @Test
    void theWorldsOwnFilesCount(@org.junit.jupiter.api.io.TempDir java.nio.file.Path saves) throws Exception {
        String never = "{\"parent\": \"%s\", \"criteria\": {\"%s\": {\"trigger\": \"minecraft:impossible\"}}}";
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("a")) {
            Allocated.set(server, MinecraftServer.class, "storageSource", access);
            Allocated.set(server, MinecraftServer.class, "levels", new java.util.LinkedHashMap<>());
            AdvancementManager.mcc$worldOpens(server);
            assertEquals(Set.of("root", "wire", "spool"), names());
            org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.isDirectory(saves.resolve("a").resolve("data/advancements")), "1.12 made the folder");
            var untouched = game.advancements;
            AdvancementManager.mcc$worldOpens(server);
            assertSame(untouched, game.advancements, "nothing to add");

            write(saves, "coils/deep/below.json", never.formatted("coils:own", "one"));
            write(saves, "coils/own.json", never.formatted("coils:root", "two"));
            write(saves, "coils/wire.json", never.formatted("coils:root", "three"));
            write(saves, "no_mod.json", never.formatted("coils:root", "four"));
            AdvancementManager.mcc$worldOpens(server);
            assertEquals(Set.of("root", "wire", "spool", "own", "deep/below"), names());
            assertEquals(Set.of("three"), game.get(net.minecraft.resources.ResourceLocation.parse("coils:wire")).value().criteria().keySet());
            org.junit.jupiter.api.Assertions.assertFalse(AdvancementManager.INSTANCE.hasErrored());

            write(saves, "coils/broken.json", "{\"parent\": ");
            write(saves, "coils/later.json", never.formatted("coils:spool", "five"));
            java.nio.file.Files.delete(saves.resolve("a").resolve("data/advancements/coils/wire.json"));
            AdvancementManager.mcc$gameHasRead(server);
            assertEquals(Set.of("root", "wire", "spool", "own", "deep/below", "later"), names());
            assertEquals(Set.of(), game.get(net.minecraft.resources.ResourceLocation.parse("coils:wire")).value().criteria().keySet());
            org.junit.jupiter.api.Assertions.assertTrue(AdvancementManager.INSTANCE.hasErrored());
        } finally {
            Allocated.set(AdvancementManager.INSTANCE, AdvancementManager.class, "advancementsDir", null);
            Allocated.set(AdvancementManager.INSTANCE, AdvancementManager.class, "hasErrored", false);
        }
    }

    /** A manager a mod makes reads the folder it is given. */
    @Test
    void aManagerOfAModReadsItsOwnFolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        java.nio.file.Files.createDirectories(folder.resolve("coils"));
        java.nio.file.Files.writeString(folder.resolve("coils/mine.json"), "{\"criteria\": {\"never\": {\"trigger\": \"minecraft:impossible\"}}}");
        new AdvancementManager(folder.toFile());
        assertEquals(Set.of("root", "wire", "spool", "mine"), names());
    }

    /** Without a server the list is a mod's own, as one made with {@code new AdvancementList()}. */
    @Test
    void aListOfItsOwn() throws Exception {
        current.set(null, null);
        var list = new AdvancementList();
        Map<ResourceLocation, Advancement.Builder> more = new HashMap<>();
        more.put(new ResourceLocation("coils:one"), new Advancement.Builder(null, null, null, Map.of(), new String[0][]));
        more.put(new ResourceLocation("coils:two"), new Advancement.Builder(new ResourceLocation("coils:one"), null, null, Map.of(), new String[0][]));
        list.loadAdvancements(more);
        assertEquals(2, com.google.common.collect.Iterables.size(list.getAdvancements()));
        list.clear();
        assertNull(list.getAdvancement(new ResourceLocation("coils:one")));
        assertEquals(3, game.getAllAdvancements().size());
    }

    /** Only Forge's own FakePlayer got no advancements; the game's player behind any player a mod makes is a fake one too. */
    @Test
    void aPlayerAModMadeHasAdvancements() throws Exception {
        var id = UUID.fromString("4f7f3c1e-9d64-4be2-8a55-0d7b5a0c1f11");
        var modern = Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "uuid", id);
        Allocated.set(modern, net.minecraft.server.level.ServerPlayer.class, "server", server);
        var list = Allocated.of(net.minecraft.server.dedicated.DedicatedPlayerList.class);
        Allocated.set(list, net.minecraft.server.players.PlayerList.class, "playersByUUID", new HashMap<>());
        Allocated.set(server, MinecraftServer.class, "playerList", list);
        var known = org.kylebeep.legacyconnector.v1_12_2.advancement.MadePlayers1122.class.getDeclaredField("KNOWN");
        known.setAccessible(true);
        var own = Allocated.of(net.minecraft.server.PlayerAdvancements.class);
        @SuppressWarnings("unchecked")
        var map = (Map<UUID, net.minecraft.server.PlayerAdvancements>) known.get(null);
        map.put(id, own);
        try {
            var made = Allocated.of(EntityPlayerMP.class);
            Allocated.set(made, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", modern);
            assertSame(own, new PlayerAdvancements(made).mcc$modern());
            assertSame(modern, own.player);
            var fake = Allocated.of(FakePlayer.class);
            Allocated.set(fake, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", modern);
            assertNull(new PlayerAdvancements(fake).mcc$modern(), "what the game's fake player has: here nothing");
        } finally {
            map.clear();
        }
    }
}
