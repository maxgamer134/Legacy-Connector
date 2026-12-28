package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.MissingMappings;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.MissingContent1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import testmod1122.Biomes1122;
import testmod1122.OwnRegistry1122.Ench;
import testmod1122.OwnRegistry1122.Quiet;
import testmod1122.OwnRegistry1122.Spell;

/** Forge 1.12.2 asked about the entries of every registry it saved, not of blocks and items only, and about registries nobody makes any more. */
class MissingRegistries1122Test {
    private static final String SPELLS = "mqtest:spells";
    private static final Map<String, Integer> GAMES = Map.of("minecraft:biomes", 1, "minecraft:soundevents", 1, "minecraft:potiontypes", 1, "minecraft:enchantments", 1);
    /** Made in {@link #boot}: a biome or a sound needs the game's own to be there, also when this class runs alone. */
    private static SoundEvent sound;
    private static PotionType type;
    private static Biomes1122.Plain biome;
    private static Ench ench;
    private static Spell spell;
    /** What the registry's missing factory makes; null for nothing. */
    private static Spell standIn;
    private static IForgeRegistry<Spell> spells;

    private final List<MissingMappings<?>> posted = new ArrayList<>();
    private Consumer<MissingMappings.Mapping<?>> mod = m -> {};
    private String result, noBackup;

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
        sound = new SoundEvent(new ResourceLocation("mqtest", "ping"));
        type = new PotionType();
        biome = new Biomes1122.Plain(0.5F, 0.5F);
        ench = new Ench();
        spell = new Spell();
        sound.setRegistryName("mqtest", "ping");
        type.setRegistryName("mqtest", "tea");
        biome.setRegistryName("mqtest", "grey hills");
        ench.setRegistryName("mqtest", "reach");
        spell.setRegistryName("mqtest", "spark");
        spells = new RegistryBuilder<Spell>().setName(new ResourceLocation(SPELLS)).setType(Spell.class)
                .set((IForgeRegistry.MissingFactory<Spell>) (key, network) -> standIn).create();
        IForgeRegistry<Quiet> quiet = new RegistryBuilder<Quiet>().setName(new ResourceLocation("mqtest:quiet")).setType(Quiet.class).disableSaving().create();
        Quiet q = new Quiet();
        q.setRegistryName("mqtest", "hush");
        quiet.register(q);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void start() {
        result = System.clearProperty("fml.queryResult");
        noBackup = System.clearProperty("fml.doNotBackup");
        Registries1122.SOUND_EVENTS.register(sound);
        Registries1122.POTION_TYPES.register(type);
        Registries1122.BIOMES.register(biome);
        Registries1122.ENCHANTMENTS.register(ench);
        spells.register(spell);
        standIn = null;
        MissingContent1122.forget();
        MissingContent.resetNames();
        WorldQuestion.begin();
    }

    @AfterEach
    void end() {
        MissingContent.onServerStopped();
        Registries1122.SOUND_EVENTS.remove(sound.getRegistryName());
        Registries1122.POTION_TYPES.remove(type.getRegistryName());
        Registries1122.BIOMES.remove(biome.getRegistryName());
        Registries1122.ENCHANTMENTS.remove(ench.getRegistryName());
        ((Registries1122.Reg<Spell>) spells).remove(spell.getRegistryName());
        MissingContent1122.forget();
        MissingContent.resetNames();
        WorldQuestion.begin();
        for (var p : new String[][] {{"fml.queryResult", result}, {"fml.doNotBackup", noBackup}}) {
            if (p[1] == null) System.clearProperty(p[0]);
            else System.setProperty(p[0], p[1]);
        }
    }

    private Map<String, MissingContent.Lane> lanes() {
        return Map.of("1.12.2", new MissingContent1122(e -> {}, e -> {
            posted.add(e);
            e.getAllMappings().forEach(m -> mod.accept(m));
        }));
    }

    private CompoundTag save() {
        return MissingContent.write(lanes()).copy();
    }

    private WorldQuestion open(CompoundTag world) {
        WorldQuestion.begin();
        posted.clear();
        MissingContent.read(world.copy(), lanes());
        return WorldQuestion.take();
    }

    private static CompoundTag registries(CompoundTag world) {
        return world.getCompoundOrEmpty("names").getCompoundOrEmpty("1.12.2").getCompoundOrEmpty("registries");
    }

    private static List<String> names(CompoundTag world, String registry) {
        return org.kylebeep.legacyconnector.core.OldNbt.list(registries(world), registry, Tag.TAG_COMPOUND).stream().map(t -> ((CompoundTag) t).getStringOr("N", "")).toList();
    }

    /** The world knew an entry that is gone now. */
    private static CompoundTag with(CompoundTag world, String registry, String name) {
        CompoundTag e = new CompoundTag();
        e.putString("N", name);
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(registries(world), registry, Tag.TAG_COMPOUND);
        list.add(e);
        registries(world).put(registry, list);
        return world;
    }

    private static List<String> left(WorldQuestion q) {
        List<String> out = new ArrayList<>();
        q.each(out::add, n -> out.add("refused " + n));
        return out;
    }

    @Test
    void theModsNamesAreSavedAndNothingIsAskedWhileTheyAreThere() {
        CompoundTag world = save();
        assertTrue(names(world, "minecraft:soundevents").contains("mqtest:ping"));
        assertTrue(names(world, "minecraft:potiontypes").contains("mqtest:tea"));
        assertTrue(names(world, "minecraft:biomes").contains("mqtest:grey hills"));
        assertTrue(names(world, "minecraft:enchantments").contains("mqtest:reach"));
        assertEquals(List.of("mqtest:spark"), names(world, SPELLS));
        assertFalse(names(world, "minecraft:soundevents").contains("minecraft:entity.cow.ambient"), "the game's own are always there");
        assertFalse(registries(world).contains("mqtest:quiet"), "disableSaving");
        assertFalse(registries(world).contains("minecraft:recipes"));
        assertNull(open(world));
        assertEquals(List.of(), posted);
    }

    @Test
    void anEarlierWorldSaysNothing() {
        CompoundTag world = save();
        world.getCompoundOrEmpty("names").getCompoundOrEmpty("1.12.2").remove("registries");
        assertNull(open(world));
        assertNull(open(new CompoundTag()));
    }

    @Test
    void whatIsGoneIsAskedAboutOnce() {
        CompoundTag world = save();
        for (String registry : GAMES.keySet()) with(world, registry, "mqgone:thing");
        with(world, "minecraft:villagerprofessions", "mqgone:thing");
        with(world, SPELLS, "mqgone:thing");
        WorldQuestion q = open(world);
        assertNotNull(q);
        assertNull(q.next());
        List<String> left = left(q);
        assertEquals(6, left.size(), left.toString());
        for (String registry : List.of("minecraft:biomes", "minecraft:soundevents", "minecraft:potiontypes", "minecraft:enchantments", "minecraft:villagerprofessions", SPELLS)) {
            assertTrue(left.contains(registry + " mqgone:thing"), registry);
            assertEquals(1, posted.stream().filter(e -> e.getName().toString().equals(registry)).count(), registry);
        }
        String text = q.message(true).getString();
        assertTrue(text.contains("mqgone (biomes): thing"), text);
        assertTrue(text.contains("mqgone (" + SPELLS + "): thing"), text);
        assertNull(open(save()), "the names are gone from the world after a yes");
    }

    @Test
    void theGamesOwnNamesAreNeverGone() {
        CompoundTag world = save();
        with(with(world, "minecraft:biomes", "minecraft:plains"), "minecraft:soundevents", "minecraft:entity.cow.ambient");
        with(with(world, "minecraft:potiontypes", "minecraft:swiftness"), "minecraft:enchantments", "minecraft:sharpness");
        with(world, "minecraft:villagerprofessions", "minecraft:farmer");
        assertNull(open(world), "a mod had replaced them");
    }

    @Test
    void aModAnswersForItsNames() {
        CompoundTag world = save();
        with(with(with(world, SPELLS, "mqtest:ignored"), SPELLS, "mqtest:warned"), SPELLS, "mqtest:old");
        mod = m -> {
            switch (m.key.getPath()) {
                case "ignored" -> m.ignore();
                case "warned" -> m.warn();
                default -> remap(m, spell);
            }
        };
        assertNull(open(world));
        assertSame(spell, spells.getValue(new ResourceLocation("mqtest:old")));
        CompoundTag again = save();
        assertEquals(List.of("mqtest:spark"), names(again, SPELLS));
        MissingContent.onServerStopped();
        assertNull(spells.getValue(new ResourceLocation("mqtest:old")), "the next world has names of its own");
        mod = m -> {};
        assertNull(open(again));
        assertEquals(List.of(), posted, "asked once");
        assertSame(spell, spells.getValue(new ResourceLocation("mqtest:old")), "the world keeps it");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void remap(MissingMappings.Mapping m, Spell to) {
        m.remap(to);
    }

    @Test
    void aNameRenamedTwiceFindsTheLastOne() {
        CompoundTag world = save();
        CompoundTag moved = new CompoundTag();
        moved.putString("Version", "1.12.2");
        moved.putString("Registry", SPELLS);
        moved.putString("N", "mqtest:first");
        moved.putString("To", "mqtest:second");
        ListTag list = new ListTag();
        list.add(moved);
        world.put("moved", list);
        with(world, SPELLS, "mqtest:second");
        mod = m -> remap(m, spell);
        assertNull(open(world));
        assertSame(spell, spells.getValue(new ResourceLocation("mqtest:second")));
        assertSame(spell, spells.getValue(new ResourceLocation("mqtest:first")));
    }

    @Test
    void failAloneOpensTheWorldWithoutAQuestion() {
        CompoundTag world = with(save(), "minecraft:biomes", "mqtest:needed");
        mod = MissingMappings.Mapping::fail;
        assertNull(open(world));
        assertFalse(names(save(), "minecraft:biomes").contains("mqtest:needed"), "the entry is gone");
    }

    @Test
    void failBesideAnUnansweredNameAsksAboutThatOneAlone() {
        CompoundTag world = with(with(save(), "minecraft:biomes", "mqtest:needed"), "minecraft:biomes", "mqtest:hills");
        mod = m -> {
            if (m.key.getPath().equals("needed")) m.fail();
        };
        WorldQuestion q = open(world);
        assertNotNull(q);
        assertFalse(q.isRefusal());
        assertEquals(List.of("minecraft:biomes mqtest:hills"), left(q));
    }

    /** The event of 1.8.9 to 1.11.2 mods: their Forge returned the failed names from injectSnapshot, and FMLContainer.readData closed the world over them. */
    @Test
    void failInTheEventOfTheVersionsBefore1122KeepsTheWorldClosed() {
        CompoundTag world = save();
        ListTag items = new ListTag();
        for (String name : List.of("mqtest:needed", "mqtest:rod")) {
            CompoundTag e = new CompoundTag();
            e.putString("K", name);
            e.putString("N", name);
            items.add(e);
        }
        world.getCompoundOrEmpty("names").getCompoundOrEmpty("1.12.2").put("item", items);
        List<String> asked = new ArrayList<>();
        WorldQuestion.begin();
        MissingContent.read(world, Map.of("1.12.2", new MissingContent1122(e -> e.getAll().forEach(m -> {
            asked.add(m.name);
            if (m.name.endsWith("needed")) m.fail();
        }), e -> {})));
        WorldQuestion q = WorldQuestion.take();
        assertEquals(List.of("mqtest:needed", "mqtest:rod"), asked);
        assertNotNull(q);
        assertTrue(q.isRefusal());
        assertTrue(left(q).contains("refused item mqtest:needed"), left(q).toString());
    }

    // ------------------------------------------------------------------ which version the mod was made for

    private static final List<String> OLD = List.of("1.8.9", "1.9.4", "1.10.2", "1.11.2");

    /** Opens a world saved with {@code saved} (null: the world does not say), its mod now being {@code now} (null: not installed). */
    private static WorldQuestion openMade(CompoundTag world, String saved, String now, boolean failed) {
        if (saved != null) {
            CompoundTag of = new CompoundTag(), all = new CompoundTag();
            of.putString("mqold", saved);
            all.put("1.12.2", of);
            world.put("sources", all);
        }
        WorldQuestion.begin();
        MissingContent.read(world, Map.of("1.12.2", made(now, failed)));
        return WorldQuestion.take();
    }

    private static MissingContent.Lane made(String now, boolean failed) {
        MissingContent1122 lane = new MissingContent1122(e -> {}, e -> {});
        return (MissingContent.Lane) java.lang.reflect.Proxy.newProxyInstance(MissingContent.Lane.class.getClassLoader(), new Class<?>[] {MissingContent.Lane.class}, (p, m, args) ->
                m.getName().equals("sources") ? now == null ? Map.of() : Map.of("mqold", now) : m.getName().equals("failed") ? (Object) failed : m.invoke(lane, args));
    }

    private static CompoundTag kind(CompoundTag world, String kind, String name) {
        CompoundTag e = new CompoundTag();
        e.putString("K", name);
        ListTag list = new ListTag();
        list.add(e);
        world.getCompoundOrEmpty("names").getCompoundOrEmpty("1.12.2").put(kind, list);
        return world;
    }

    private CompoundTag others() {
        CompoundTag world = with(with(save(), "minecraft:biomes", "mqold:hills"), "minecraft:soundevents", "mqold:hum");
        return kind(kind(world, "entity", "mqold:beast"), "effect", "mqold:glow");
    }

    @Test
    void otherEntriesOfModsUpTo1112AreDroppedWithoutAQuestion() {
        for (String version : OLD) {
            for (String now : new String[] {null, version}) assertNull(openMade(others(), version, now, false), version + ", installed: " + now);
        }
    }

    @Test
    void theirBlocksAndItemsAreAskedAbout() {
        for (String version : OLD) {
            WorldQuestion q = openMade(kind(kind(others(), "block", "mqold:ore"), "item", "mqold:gem"), version, null, false);
            assertNotNull(q, version);
            assertEquals(List.of("block mqold:ore", "item mqold:gem"), left(q), version);
        }
    }

    /** 1.10.2 and 1.11.2 asked; 1.8.9 and 1.9.4 closed the world, the question is the layer's. */
    @Test
    void aWholeRegistryOfTheirsIsAskedAbout() {
        for (String version : OLD) {
            WorldQuestion q = openMade(with(save(), "mqold:runes", "mqold:rune"), version, null, false);
            assertNotNull(q, version);
            assertFalse(q.isRefusal(), version);
            assertEquals(List.of("registry mqold:runes"), left(q), version);
        }
    }

    @Test
    void aWorldThatDoesNotSayTheVersionAndA1122ModAreAskedAboutAll() {
        List<String> all = List.of("entity mqold:beast", "effect mqold:glow", "minecraft:biomes mqold:hills", "minecraft:soundevents mqold:hum");
        for (String version : new String[] {null, "1.12.2"}) {
            WorldQuestion q = openMade(others(), version, null, false);
            assertNotNull(q, version);
            assertEquals(java.util.Set.copyOf(all), java.util.Set.copyOf(left(q)), version);
        }
        assertNotNull(openMade(others(), null, "1.10.2", false), "the world does not say, the mod that is there is not asked");
        assertNotNull(openMade(others(), "1.10.2", "1.12.2", false), "the mod is one for 1.12.2 now");
        assertNotNull(openMade(others(), "1.10.2", "1.10.2", true), "it is there and did not load");
    }

    @Test
    void anEntryTheModStillRegistersIsNotOneItDropped() {
        var glow = new testmod1122.MissingPotion();
        glow.setRegistryName(new ResourceLocation("mqold:glow"));
        Registries1122.POTIONS.register(glow);
        try {
            WorldQuestion q = openMade(others(), "1.10.2", "1.10.2", false);
            assertNotNull(q);
            assertEquals(List.of("effect mqold:glow"), left(q));
        } finally {
            Registries1122.POTIONS.remove(glow.getRegistryName());
        }
    }

    /** Its mod is gone and says its version no more; without the stand-in the name is lost at a later opening. */
    @Test
    void aStandInKeepsTheVersionOfItsMod() {
        CompoundTag world = with(save(), SPELLS, "mqold:lost"), of = new CompoundTag(), all = new CompoundTag();
        of.putString("mqold", "1.10.2");
        all.put("1.12.2", of);
        world.put("sources", all);
        standIn = new Spell();
        assertNull(open(world));
        CompoundTag again = save();
        assertEquals("1.10.2", again.getCompoundOrEmpty("sources").getCompoundOrEmpty("1.12.2").getStringOr("mqold", ""));
        MissingContent.onServerStopped();
        standIn = null;
        assertNull(open(again));
        assertFalse(save().getCompoundOrEmpty("sources").getCompoundOrEmpty("1.12.2").contains("mqold"), "not into the next world");
    }

    @Test
    void theVersionIsSavedWithTheNames() {
        CompoundTag world = MissingContent.write(Map.of("1.12.2", made("1.10.2", false)));
        assertEquals("1.10.2", world.getCompoundOrEmpty("sources").getCompoundOrEmpty("1.12.2").getStringOr("mqold", ""));
    }

    @Test
    void aStandInOfTheRegistryIsNotAskedAbout() {
        CompoundTag world = with(save(), SPELLS, "mqtest:lost");
        standIn = new Spell();
        assertNull(open(world));
        assertSame(standIn, spells.getValue(new ResourceLocation("mqtest:lost")));
        assertEquals(List.of("mqtest:spark", "mqtest:lost"), names(save(), SPELLS), "its name stays in the world");
        MissingContent.onServerStopped();
        assertNull(spells.getValue(new ResourceLocation("mqtest:lost")));
    }

    @Test
    void aMissingRegistryIsAQuestionOfItsOwnAndTheFirst() {
        CompoundTag world = with(with(save(), "mqgone:runes", "mqgone:rune"), "minecraft:biomes", "mqgone:hills");
        with(world, "mqtest:quiet", "mqtest:hush"); // no longer saved, but there
        WorldQuestion q = open(world);
        assertNotNull(q);
        assertEquals(List.of("registry mqgone:runes"), left(q), "without its entries");
        assertNotNull(q.next());
        assertEquals(List.of("minecraft:biomes mqgone:hills"), left(q.next()));
        var backups = new ArrayList<Path>();
        WorldQuestion.Backup backup = () -> {
            backups.add(Path.of("x.zip"));
            return backups.get(0);
        };
        assertFalse(open(world).askServer(console("/fml cancel\n"), backup));
        assertFalse(open(world).askServer(console("/fml confirm\n/fml cancel\n"), backup));
        assertEquals(0, backups.size(), "nothing is written before the last answer");
        assertTrue(open(world).askServer(console("/fml confirm\n/fml confirm\n"), backup));
        assertEquals(1, backups.size());
        System.setProperty("fml.queryResult", "confirm");
        assertTrue(open(world).askServer(console(""), backup));
    }

    private static ByteArrayInputStream console(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void anEmptyRegistryOfAModIsMissedTooAndAWorldWithoutModsHasNoneToMiss() {
        CompoundTag world = save();
        registries(world).put("mqgone:empty", new ListTag());
        assertEquals(List.of("registry mqgone:empty"), left(open(world)));
        WorldQuestion.begin();
        MissingContent.read(with(save(), "minecraft:biomes", "mqgone:hills"), Map.of());
        assertTrue(left(WorldQuestion.take()).contains("registry " + SPELLS), "no lane for the version: only the game's registries are there");
    }

    /** Enchantments and biomes are the world's own data today: the old id has to find the new entry there. */
    @Test
    void aRenamedEnchantmentIsFoundInTheWorldsRegistry() {
        CompoundTag world = with(save(), "minecraft:enchantments", "mqtest:long_arm");
        mod = m -> remapTo(m, ench);
        assertNull(open(world));
        var registry = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        var id = net.minecraft.resources.Identifier.parse("mqtest:reach");
        var cost = net.minecraft.world.item.enchantment.Enchantment.constantCost(1);
        var modern = net.minecraft.world.item.enchantment.Enchantment.enchantment(net.minecraft.world.item.enchantment.Enchantment.definition(
                net.minecraft.core.HolderSet.empty(), 1, 1, cost, cost, 1)).build(id);
        registry.register(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id), modern, net.minecraft.core.RegistrationInfo.BUILT_IN);
        MissingContent.onServerStarting(new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(List.of(registry)));
        var old = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, net.minecraft.resources.Identifier.parse("mqtest:long_arm"));
        assertSame(modern, registry.get(old).orElseThrow().value(), "how a saved stack looks it up");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void remapTo(MissingMappings.Mapping m, legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment to) {
        m.remap(to);
    }
}
