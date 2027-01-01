package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.IProjectile;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ModLanguage;

/** What lists show for the entity types of a 1.12.2 mod that gives many of them one text, made for its death messages. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
class SharedEntityNames1122Test {
    static class Thing extends Entity {
        public Thing(World world) { super(world); }
        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(NBTTagCompound tag) {}
    }
    static class Bolt extends Thing implements IProjectile {
        public Bolt(World world) { super(world); }
        @Override public void shoot(double x, double y, double z, float speed, float spread) {}
    }
    static class Orb extends Bolt { public Orb(World world) { super(world); } }
    static class Rune extends Thing { public Rune(World world) { super(world); } }
    static class Meteor extends Thing { public Meteor(World world) { super(world); } }
    static class TwinA extends Thing { public TwinA(World world) { super(world); } }
    static class TwinB extends Thing { public TwinB(World world) { super(world); } }
    static class Foreign extends Thing { public Foreign(World world) { super(world); } }
    static class Nameless extends Thing { public Nameless(World world) { super(world); } }
    static class Ghost extends EntityLiving { public Ghost(World world) { super(world); } }
    static class Ghoul extends EntityLiving { public Ghoul(World world) { super(world); } }
    static class Shade extends EntityLiving { public Shade(World world) { super(world); } }
    static class Boss extends EntityLiving { public Boss(World world) { super(world); } }

    static EntityType<?> bolt, orb, rune, meteor, twinA, twinB, foreign, nameless, ghost, ghoul, shade, boss;

    @BeforeAll
    static void register() {
        GameForTests.entities();
        if (BuiltInRegistries.ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        bolt = type(Bolt.class, "sharednames1122", "thunder_bolt");
        orb = type(Orb.class, "sharednames1122", "force_orb");
        rune = type(Rune.class, "sharednames1122", "fire_rune");
        meteor = type(Meteor.class, "sharednames1122", "meteor");
        twinA = type(TwinA.class, "sharednames1122", "twin_a");
        twinB = type(TwinB.class, "sharednames1122", "twin_b");
        foreign = type(Foreign.class, "sharednames1122other", "spark");
        nameless = type(Nameless.class, "sharednames1122", "no_text");
        ghost = type(Ghost.class, "sharednames1122", "ghost_one");
        ghoul = type(Ghoul.class, "sharednames1122", "ghost_two");
        shade = type(Shade.class, "sharednames1122", "ghost_three");
    }

    private static EntityType<?> type(Class<? extends Entity> cls, String mod, String name) {
        var entry = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry(cls, mod + ":" + name); // as EntityEntryBuilder.name(id.toString())
        entry.setRegistryName(mod, name);
        entry.trackingRange = 64;
        entry.updateFrequency = 3;
        return Hosts1122.register(entry).type();
    }

    /** An entry named by a word alone, as most mods do it: the text is under "entity.word.name", without the mod's id. */
    @Test
    void anEntryNamedByAWordAloneHasItsText() {
        var entry = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry(Boss.class, "thestoneking");
        entry.setRegistryName("sharednames1122", "thestoneking");
        entry.trackingRange = 64;
        entry.updateFrequency = 3;
        boss = Hosts1122.register(entry).type();
        var texts = english();
        var before = Language.getInstance();
        try {
            Language.inject(new ModLanguage(texts));
            assertEquals("Thestoneking", Hosts1122.displayName(boss).getString(), "without a text the name made from the id");
            texts.put("entity.thestoneking.name", "The Stone King");
            var lang = new ModLanguage(texts);
            Language.inject(lang);
            assertEquals("The Stone King", lang.show(boss));
            assertEquals("The Stone King", Hosts1122.displayName(boss).getString(), "the boss bar, death messages, chat");
        } finally {
            Language.inject(before);
        }
    }

    /** While another entity has a name, the 1.12.2 one gets a second one; a world saved then finds it when it has the first. */
    @Test
    void theSecondNameOfAnEntityFindsIt() {
        var second = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("sharednames1122", "meteor_" + Integer.toHexString(Meteor.class.getName().hashCode()));
        org.junit.jupiter.api.Assertions.assertSame(meteor, BuiltInRegistries.ENTITY_TYPE.get(second));
        org.junit.jupiter.api.Assertions.assertFalse(BuiltInRegistries.ENTITY_TYPE.containsKey(second), "no entity of its own");
    }

    private static String key(String mod, String name) {
        return "entity." + mod + ":" + name + ".name";
    }

    private static Map<String, String> english() {
        Map<String, String> lang = new HashMap<>();
        for (String name : new String[] {"thunder_bolt", "force_orb", "fire_rune"}) lang.put(key("sharednames1122", name), "Magic");
        lang.put(key("sharednames1122", "meteor"), "Falling Star");
        lang.put(key("sharednames1122", "twin_a"), "Twin");
        lang.put(key("sharednames1122", "twin_b"), "Twin");
        lang.put(key("sharednames1122other", "spark"), "Magic");
        for (String name : new String[] {"ghost_one", "ghost_two", "ghost_three"}) lang.put(key("sharednames1122", name), "Ghost");
        return lang;
    }

    private static final String BOLT = "entity.sharednames1122.thunder_bolt", ORB = "entity.sharednames1122.force_orb", RUNE = "entity.sharednames1122.fire_rune";

    @Test
    void typesWithOneTextAreToldApart() {
        var lang = new ModLanguage(english());
        assertEquals(BOLT, bolt.getDescriptionId());
        assertEquals("Thunder Bolt", lang.show(bolt));
        assertEquals("Force Orb", lang.show(orb));
        assertEquals("Fire Rune", lang.show(rune));
        assertTrue(lang.has(BOLT));
    }

    /** The converted lang file of a mod has the mod's text under the modern key as well. */
    @Test
    void alsoWhereTheConvertedFileHasTheModernKey() {
        var texts = english();
        for (String key : new String[] {BOLT, ORB, RUNE}) texts.put(key, "Magic");
        texts.put("entity.sharednames1122.ghost_one", "Ghost");
        var lang = new ModLanguage(texts);
        assertEquals("Thunder Bolt", lang.show(bolt));
        assertEquals("Fire Rune", lang.show(rune));
        assertEquals("Ghost", lang.show(ghost));
    }

    @Test
    void otherNamesStay() {
        var lang = new ModLanguage(english());
        assertEquals("Falling Star", lang.show(meteor));
        assertEquals("Twin", lang.show(twinA));
        assertEquals("Twin", lang.show(twinB), "two are no group");
        assertEquals("Magic", lang.show(foreign), "another mod's only one");
        assertEquals("No Text", lang.show(nameless));
        for (var living : new EntityType<?>[] {ghost, ghoul, shade}) assertEquals("Ghost", lang.show(living));
    }

    @Test
    void aNameGivenToTheModernKeyWins() {
        var texts = english();
        texts.put(BOLT, "Bolt from the Blue");
        var lang = new ModLanguage(texts);
        assertEquals("Bolt from the Blue", lang.show(bolt));
        assertEquals("Force Orb", lang.show(orb));
        GeneratedTranslations.put("en_US", RUNE, "Rune by Code");
        try {
            assertEquals("Rune by Code", lang.show(rune));
        } finally {
            GeneratedTranslations.table("en_US").remove(RUNE);
        }
    }

    @Test
    void eachLanguageForItself() {
        var english = new ModLanguage(english());
        var texts = english();
        texts.put(key("sharednames1122", "thunder_bolt"), "Donnerkeil");
        texts.put(key("sharednames1122", "force_orb"), "Kraftkugel");
        texts.put(key("sharednames1122", "fire_rune"), "Feuerrune");
        for (String name : new String[] {"meteor", "twin_a", "twin_b"}) texts.put(key("sharednames1122", name), "Ding");
        var german = new ModLanguage(texts);
        for (int i = 0; i < 2; i++) { // back and forth, as a player changes it
            assertEquals("Thunder Bolt", english.show(bolt));
            assertEquals("Falling Star", english.show(meteor));
            assertEquals("Donnerkeil", german.show(bolt));
            assertEquals("Feuerrune", german.show(rune));
            assertEquals("Meteor", german.show(meteor));
        }
    }

    @Test
    void aNameFromCodeAfterTheFirstLookCounts() {
        var texts = english();
        texts.remove(key("sharednames1122", "fire_rune"));
        var lang = new ModLanguage(texts);
        assertEquals("Magic", lang.show(bolt), "two are no group");
        GeneratedTranslations.put("en_US", key("sharednames1122", "fire_rune"), "Magic");
        try {
            assertEquals("Thunder Bolt", lang.show(bolt));
            assertEquals("Fire Rune", lang.show(rune));
        } finally {
            GeneratedTranslations.table("en_US").remove(key("sharednames1122", "fire_rune"));
        }
    }

    /** Death messages, chat and Jade ask the entity, which keeps what the mod calls it. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theModsKeyAndTheEntitysOwnNameKeepItsText() throws ReflectiveOperationException {
        var lang = new ModLanguage(english());
        assertEquals("Magic", lang.getOrDefault(key("sharednames1122", "thunder_bolt")));
        var before = Language.getInstance();
        Language.inject(lang);
        try {
            assertEquals("Thunder Bolt", bolt.getDescription().getString());
            assertEquals("Magic", Hosts1122.displayName(bolt).getString());
            var level = BlocksLevel.of(Map.of());
            var flying = new ProjectileHost1122((EntityType) bolt, level, null);
            assertEquals("Magic", flying.getName().getString());
            assertEquals("Magic", flying.getDisplayName().getString());
            assertEquals("Magic", new EntityHost1122((EntityType) rune, level, null).getName().getString());
            assertFalse(flying.hasCustomName());
        } finally {
            Language.inject(before);
        }
    }
}
