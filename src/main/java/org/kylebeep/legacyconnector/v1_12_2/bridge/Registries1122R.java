package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;

/** Posts the registry events of the registries typed at runtime. */
public final class Registries1122R {
    private Registries1122R() {}

    /** The vanilla potion types as entries of the registry (idempotent); the event of the registry still goes out later. */
    public static void registerVanillaPotionTypes() {
        Registries1122.POTION_TYPES.mcc$type("net.minecraft.potion.PotionType");
        Vanilla1122.registerPotionTypes(Registries1122.POTION_TYPES.getRegistrySuperType());
    }

    /** The game's own effects, enchantments, potion types and professions as entries of their registries (idempotent). */
    @SuppressWarnings("unchecked")
    public static void registerVanilla() {
        // the vanilla effects and enchantments become registry entries when their constant classes load
        for (String c : new String[] {"legacyconnector.v1_12_2.net.minecraft.init.MobEffects", "legacyconnector.v1_12_2.net.minecraft.init.Enchantments"}) {
            try {
                Class.forName(c, true, Registries1122R.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                // the constants stay unregistered
            }
        }
        registerVanillaPotionTypes();
        Registries1122.VILLAGER_PROFESSIONS.mcc$type("net.minecraftforge.fml.common.registry.VillagerRegistry$VillagerProfession");
        // the vanilla professions and careers, so handlers of the event and later code find them by name
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.mcc$registerVanilla();
    }

    /**
     * A registry typed by a class only the synthesizer has: its event goes out once the type is known. Before it, {@code holders} fills the mods' object
     * holders: a handler reads the game's own potion types through them, and no field finds its registry before the type is known.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void postSynthesized(Registries1122.Reg reg, Runnable holders, Consumer<Event> post) {
        registerVanilla();
        holders.run();
        if (reg.getRegistrySuperType() != null) post.accept(new RegistryEvent.Register(reg));
    }

    /**
     * The registries whose events follow those of blocks and items, in Forge's order: all of them, the mods' own among them, by name without regard to
     * case ({@code GameData.fireRegistryEvents}). The recipes come later, with the recipe files.
     */
    public static java.util.List<Registries1122.Reg<?>> afterItems() {
        java.util.List<java.util.Map.Entry<String, Registries1122.Reg<?>>> named = new java.util.ArrayList<>();
        named.add(java.util.Map.entry("minecraft:biomes", Registries1122.BIOMES));
        named.add(java.util.Map.entry("minecraft:dataserializers", Registries1122.DATA_SERIALIZERS));
        named.add(java.util.Map.entry("minecraft:enchantments", Registries1122.ENCHANTMENTS));
        named.add(java.util.Map.entry("minecraft:entities", Registries1122.ENTITIES));
        named.add(java.util.Map.entry("minecraft:potions", Registries1122.POTIONS));
        named.add(java.util.Map.entry("minecraft:potiontypes", Registries1122.POTION_TYPES));
        named.add(java.util.Map.entry("minecraft:soundevents", Registries1122.SOUND_EVENTS));
        named.add(java.util.Map.entry("minecraft:villagerprofessions", Registries1122.VILLAGER_PROFESSIONS));
        for (var custom : Registries1122.customRegistries()) {
            var name = Registries1122.customName(custom);
            named.add(java.util.Map.entry(name == null ? "~" : name.toString(), custom));
        }
        named.sort(java.util.Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
        java.util.List<Registries1122.Reg<?>> out = new java.util.ArrayList<>(named.size());
        for (var e : named) out.add(e.getValue());
        return out;
    }

    /** Populate the 1.12 sound registry in its original order before taking the VANILLA stage. */
    public static void initializeVanillaSoundEvents() {
        Registries1122.SOUND_EVENTS.getKeys(); // the first read fills it
    }

    /** The game's 549 sounds in their original order, under the constants of SoundEvents. */
    static void vanillaSoundEvents(Registries1122.Reg<legacyconnector.v1_12_2.net.minecraft.util.SoundEvent> registry) {
        for (String field : VanillaSoundIds1122.IDS.keySet()) {
            try {
                var sound = (legacyconnector.v1_12_2.net.minecraft.util.SoundEvent)
                        legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.class.getField(field).get(null);
                registry.registerVanilla(sound);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("missing 1.12 sound constant " + field, e);
            }
        }
    }
}
