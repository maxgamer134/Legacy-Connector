package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VanillaSoundStage1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Without a stage of its own: whoever asks first, another test of this process or a mod's constructor, finds the game's numbers. */
    @Test void originalSoundIdsPopulate() {
        var registry = Registries1122.SOUND_EVENTS;
        var oldName = new ResourceLocation("minecraft:entity.armorstand.break");
        var renamedModern = net.minecraft.resources.Identifier.withDefaultNamespace("entity.armor_stand.break");
        assertSame(SoundEvents.ENTITY_ARMORSTAND_BREAK, registry.getValue(oldName));
        assertEquals(oldName, SoundEvents.ENTITY_ARMORSTAND_BREAK.getRegistryName());
        assertSame(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(renamedModern), SoundEvents.ENTITY_ARMORSTAND_BREAK.mcc$modern);
        assertEquals(0, registry.getID(SoundEvents.AMBIENT_CAVE));
        assertEquals(9, registry.getID(SoundEvents.BLOCK_BREWING_STAND_BREW));
        int expectedId = 0;
        for (String legacyName : VanillaSoundIds1122.IDS.values()) {
            var registered = registry.getValue(new ResourceLocation("minecraft", legacyName));
            assertNotNull(registered, legacyName);
            assertEquals(expectedId, registry.getID(registered), legacyName);
            assertSame(registered, registry.getValue(expectedId), legacyName);
            expectedId++;
        }
        assertEquals(549, expectedId);
        Registries1122R.initializeVanillaSoundEvents();
        assertEquals(0, registry.getID(SoundEvents.AMBIENT_CAVE));
    }

    private static Registries1122.Reg<legacyconnector.v1_12_2.net.minecraft.util.SoundEvent> untouched() {
        var registry = new Registries1122.Reg<>(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.class, s -> {});
        registry.vanilla = Registries1122R::vanillaSoundEvents;
        return registry;
    }

    /** A mod's constructor runs before preInit: a sound it looks up is the constant itself, and one it registers comes after the game's. */
    @Test void aModThatIsFirstFindsTheGamesSounds() {
        var asked = untouched();
        assertSame(SoundEvents.ENTITY_SLIME_JUMP, asked.find(new ResourceLocation("minecraft:entity.slime.jump")));
        assertEquals(List.copyOf(VanillaSoundIds1122.IDS.values()).indexOf("entity.slime.jump"), asked.getID(SoundEvents.ENTITY_SLIME_JUMP));

        var registered = untouched();
        var own = new legacyconnector.v1_12_2.net.minecraft.util.SoundEvent(new ResourceLocation("lctest:hum"));
        own.setRegistryName(new ResourceLocation("lctest:hum"));
        registered.register(own);
        assertEquals(549, registered.getID(own));
        assertEquals(0, registered.getID(SoundEvents.AMBIENT_CAVE));
    }

    @Test void everyOldSoundNamePlaysAGameSound() {
        var silent = new java.util.ArrayList<String>();
        for (String name : VanillaSoundIds1122.IDS.values()) {
            // a mod's own event over the name, as new SoundEvent(new ResourceLocation("minecraft:entity.endermen.teleport"))
            var event = new legacyconnector.v1_12_2.net.minecraft.util.SoundEvent(new ResourceLocation("minecraft", name)).mcc$event();
            if (event == null || !net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(event.location())) silent.add(name);
        }
        // imitations a parrot no longer does
        assertEquals(List.of("entity.parrot.imitate.enderman", "entity.parrot.imitate.polar_bear", "entity.parrot.imitate.wolf",
                "entity.parrot.imitate.zombie_pigman"), silent);
    }

    @Test void renamedSoundsGoBothWays() {
        var old = net.minecraft.resources.Identifier.withDefaultNamespace("entity.endermen.teleport");
        var now = net.minecraft.resources.Identifier.withDefaultNamespace("entity.enderman.teleport");
        assertEquals(now, Vanilla1122.soundId(old));
        assertEquals(old, Vanilla1122.legacySoundId(now));
        assertEquals("entity.slime.death_small", Vanilla1122.soundId(net.minecraft.resources.Identifier.withDefaultNamespace("entity.small_slime.death")).getPath());
        assertEquals("entity.illusioner.cast_spell",
                Vanilla1122.soundId(net.minecraft.resources.Identifier.withDefaultNamespace("entity.illusion_illager.cast_spell")).getPath());
        var same = net.minecraft.resources.Identifier.withDefaultNamespace("entity.cow.ambient");
        assertEquals(same, Vanilla1122.soundId(same));
        assertEquals(same, Vanilla1122.legacySoundId(same));
        var mods = net.minecraft.resources.Identifier.parse("somemod:entity.endermen.teleport");
        assertEquals(mods, Vanilla1122.soundId(mods));
        var event = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(now);
        assertEquals(new ResourceLocation("minecraft:entity.endermen.teleport"),
                org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(event).getSoundName());
    }
}
