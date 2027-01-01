package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

class LegacyModPacksTest {
    private static IResourcePack pack(String... files) {
        var has = Set.of(files);
        return (IResourcePack) Proxy.newProxyInstance(LegacyModPacksTest.class.getClassLoader(), new Class<?>[] {IResourcePack.class},
                (p, method, args) -> method.getName().equals("resourceExists") ? has.contains(args[0].toString()) : null);
    }

    /** A content pack a mod registers for itself has no jar beside it: its models were never found, and the vehicles in it were given up. */
    @Test
    void aPackAModAddedServesItsFiles() {
        var file = new ResourceLocation("cars:textures/model/car.mqo");
        assertTrue(LegacyModPacks.serves(new IResourcePack[] {pack("cars:textures/model/car.mqo"), null}, file));
        assertFalse(LegacyModPacks.serves(new IResourcePack[] {pack(), null}, file));
    }

    @Test
    void aCustomPackServesOnlyWhatTheJarHasNot() {
        var file = new ResourceLocation("heroes:a.json");
        assertTrue(LegacyModPacks.serves(new IResourcePack[] {pack("heroes:a.json"), pack()}, file));
        assertFalse(LegacyModPacks.serves(new IResourcePack[] {pack("heroes:a.json"), pack("heroes:a.json")}, file));
    }

    /** The files of an archive a mod serves itself keep their capitals: 1.7.10 asked for the very name the mod used, "textures/icons/IS_boosters_0.png". */
    @Test
    void aPackIsAskedForTheNameTheModWrote() {
        var atlas = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(4711, "textures/icons");
        atlas.registerIcon("packnames:IS_boosters_0");
        var png = PackNames.of("packnames", "textures/icons/is_boosters_0.png");
        assertEquals("[packnames:textures/icons/IS_boosters_0.png, packnames:textures/icons/is_boosters_0.png]", png.toString());
        var has = new IResourcePack[] {pack("packnames:textures/icons/IS_boosters_0.png"), pack()};
        assertTrue(png.stream().anyMatch(name -> LegacyModPacks.serves(has, name)));
        // the animation beside it
        assertEquals("packnames:textures/icons/IS_boosters_0.png.mcmeta", PackNames.of("packnames", "textures/icons/is_boosters_0.png.mcmeta").get(0).toString());
        // a texture bound by name, and a sound of a sounds.json
        new ResourceLocation("packnames", "textures/heroes/Suit One.png").mcc$modern();
        assertEquals("packnames:textures/heroes/Suit One.png", PackNames.of("packnames", "textures/heroes/suit_one.png").get(0).toString());
        LegacyModPacks.convertSounds("{\"Fly\":{\"sounds\":[\"suits/Fly_Loop\"]}}".getBytes(java.nio.charset.StandardCharsets.UTF_8), "packnames");
        assertEquals("packnames:sounds/suits/Fly_Loop.ogg", PackNames.of("packnames", "sounds/suits/fly_loop.ogg").get(0).toString());
        // names in small letters are asked for once
        atlas.registerIcon("packnames:plain");
        assertEquals("[packnames:textures/icons/plain.png]", PackNames.of("packnames", "textures/icons/plain.png").toString());
    }

    /** A content pack as it is shared: a zip with capitals in its file names, its own sounds.json and old language files. */
    @Test
    void aZipAModAddedIsServedByTheNamesTheGameAsksFor(@org.junit.jupiter.api.io.TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER) java.nio.file.Path dir) throws Exception {
        var one = zip(dir.resolve("one.zip"), "assets/cars/textures/items/IconCar.png", "old", "assets/cars/lang/en_US.lang", "item.a.name=A",
                "assets/cars/sounds.json", "{\"Horn\":{\"category\":\"player\",\"sounds\":[\"cars:Horn\"]}}");
        var two = zip(dir.resolve("two.zip"), "assets/cars/textures/items/IconCar.png", "new", "assets/cars/lang/en_US.lang", "item.b.name=B",
                "assets/cars/sounds.json", "{\"Brake\":{\"sounds\":[\"Brake\"]}}");
        var packs = java.util.List.of(LegacyModPacks.files(one), LegacyModPacks.files(two));
        assertEquals("new", read(packs, "textures/items/iconcar.png"));
        assertEquals("{\"item.a.name\":\"A\",\"item.b.name\":\"B\"}", read(packs, "lang/en_us.json"));
        assertEquals("{\"horn\":{\"sounds\":[\"cars:horn\"]},\"brake\":{\"sounds\":[\"cars:brake\"]}}", read(packs, "sounds.json"));
        assertNull(LegacyModPacks.added(packs, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("cars", "textures/items/other.png")));
        var listed = new java.util.HashSet<String>();
        packs.get(0).listResources(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, "cars", "textures/items", (id, data) -> listed.add(id.toString()));
        assertEquals(Set.of("cars:textures/items/iconcar.png"), listed);
        assertNull(LegacyModPacks.files(zip(dir.resolve("three.zip"), "cars/car.txt", "x")));
    }

    /** 1.7.10 asked a pack for a sound by the name its sounds.json wrote, capitals included; a pack that looks files up by name has no other. */
    @Test
    void aSoundWrittenWithCapitalsIsFoundInThePackThatHasItSo() throws Exception {
        var files = java.util.Map.of("caps:sounds.json", "{\"Suit.Step\":{\"category\":\"player\",\"sounds\":[\"Suit/HulkStep\",{\"name\":\"caps:suit/land\"},\"Suit/Gone\"]}}",
                "caps:sounds/Suit/HulkStep.ogg", "step", "caps:sounds/suit/land.ogg", "land");
        var pack = (IResourcePack) Proxy.newProxyInstance(LegacyModPacksTest.class.getClassLoader(), new Class<?>[] {IResourcePack.class}, (p, method, args) -> switch (method.getName()) {
            case "resourceExists" -> files.containsKey(args[0].toString());
            case "getInputStream" -> new java.io.ByteArrayInputStream(files.get(args[0].toString()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            case "getResourceDomains" -> Set.of("caps");
            case "equals" -> p == args[0];
            case "hashCode" -> System.identityHashCode(p);
            default -> null;
        });
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks.add(pack);
        var game = new LegacyModPacks(new net.minecraft.server.packs.PackLocationInfo("test", net.minecraft.network.chat.Component.literal("test"),
                net.minecraft.server.packs.repository.PackSource.BUILT_IN, java.util.Optional.empty()), LegacyModPacks.Kind.ADDED);
        var listed = new java.util.TreeMap<String, String>();
        game.listResources(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, "caps", "sounds", (id, data) -> {
            try (var in = data.get()) {
                listed.put(id.toString(), new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        assertEquals(java.util.Map.of("caps:sounds/suit/hulkstep.ogg", "step", "caps:sounds/suit/land.ogg", "land"), listed);
    }

    private static String read(java.util.List<net.minecraft.server.packs.PackResources> packs, String path) throws Exception {
        try (var in = LegacyModPacks.added(packs, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("cars", path)).get()) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static java.io.File zip(java.nio.file.Path file, String... entries) throws Exception {
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(file))) {
            for (int i = 0; i < entries.length; i += 2) {
                out.putNextEntry(new java.util.zip.ZipEntry(entries[i]));
                out.write(entries[i + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return file.toFile();
    }
}
