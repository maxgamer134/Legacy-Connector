package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.common.collect.ArrayListMultimap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent.MissingMappings;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLMissingMappingsEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLMissingMappingsEvent.MissingMapping;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.kylebeep.legacyconnector.core.MissingContent;
import org.kylebeep.legacyconnector.core.MissingContent.Kind;

/** {@link MissingContent} for 1.12.2 mods ({@code RegistryEvent.MissingMappings}) and the 1.8.9 to 1.11.2 mods hosted with them ({@code FMLMissingMappingsEvent}, which 1.12.2 no longer had). */
public final class MissingContent1122 implements MissingContent.Lane {
    private final Consumer<FMLMissingMappingsEvent> toMods;
    private final Consumer<MissingMappings<?>> toBus;

    public MissingContent1122(Consumer<FMLMissingMappingsEvent> toMods, Consumer<MissingMappings<?>> toBus) {
        this.toMods = toMods;
        this.toBus = toBus;
    }

    @Override
    public void collect(MissingContent.Names out) {
        for (Block block : BlockBridge1122.modBlocks()) {
            var modern = BlockBridge1122.modern(block);
            if (block.getRegistryName() == null || modern == null) continue;
            var id = BuiltInRegistries.BLOCK.getKey(modern);
            if (BuiltInRegistries.BLOCK.containsKey(id)) out.add(Kind.BLOCK, id, block.getRegistryName().toString(), 0);
        }
        for (Item item : ItemBridge1122.modItems()) {
            if (item.getRegistryName() == null) continue;
            ItemBridge1122.variants(item).forEach((meta, modern) -> {
                if (BuiltInRegistries.ITEM.getResourceKey(modern).isPresent()) {
                    out.add(Kind.ITEM, BuiltInRegistries.ITEM.getKey(modern), item.getRegistryName().toString(), meta);
                }
            });
        }
        for (EntityEntry entry : Registries1122.ENTITIES.getValues()) add(out, Kind.ENTITY, entry.getRegistryName());
        for (Potion potion : Registries1122.POTIONS.getValues()) add(out, Kind.EFFECT, potion.getRegistryName());
    }

    /** Entities and effects keep the mod's name as their id. */
    private static void add(MissingContent.Names out, Kind kind, ResourceLocation name) {
        if (name == null || name.getNamespace().equals("minecraft")) return;
        var registry = kind == Kind.ENTITY ? BuiltInRegistries.ENTITY_TYPE : BuiltInRegistries.MOB_EFFECT;
        if (registry.containsKey(name.mcc$modern())) out.add(kind, name.mcc$modern(), name.toString(), 0);
    }

    @Override
    public boolean registers(Kind kind, String name) {
        ResourceLocation key = new ResourceLocation(name);
        return kind == Kind.ENTITY && Registries1122.ENTITIES.containsKey(key) || kind == Kind.EFFECT && Registries1122.POTIONS.containsKey(key);
    }

    @Override
    public void ask(List<MissingContent.Missing> missing) {
        ArrayListMultimap<String, MissingMapping> byMod = ArrayListMultimap.create();
        Map<MissingContent.Missing, MissingMapping> asked = new IdentityHashMap<>();
        for (MissingContent.Missing m : missing) {
            if (m.kind != Kind.BLOCK && m.kind != Kind.ITEM) continue; // only the registry event knows them
            ResourceLocation name = new ResourceLocation(m.name);
            MissingMapping mapping = new MissingMapping(m.kind == Kind.BLOCK ? GameRegistry.Type.BLOCK : GameRegistry.Type.ITEM, name, m.id);
            asked.put(m, mapping);
            byMod.put(name.getNamespace(), mapping);
        }
        toMods.accept(new FMLMissingMappingsEvent(byMod));
        asked.forEach((m, mapping) -> {
            m.target = mapping.getAction() == FMLMissingMappingsEvent.Action.REMAP ? mapping.getTarget() : null;
            switch (mapping.getAction()) {
                case WARN -> org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").warn("{} is gone, which may cause world breakage", m.name);
                case FAIL -> m.refused = true;
                default -> {}
            }
            m.handled = switch (mapping.getAction()) {
                case IGNORE, BLOCKONLY, WARN -> true;
                default -> false;
            };
        });
        postRegistry("blocks", Registries1122.BLOCKS, Kind.BLOCK, missing);
        postRegistry("items", Registries1122.ITEMS, Kind.ITEM, missing);
        postRegistry("entities", Registries1122.ENTITIES, Kind.ENTITY, missing);
        postRegistry("potions", Registries1122.POTIONS, Kind.EFFECT, missing);
        for (String name : registries().keySet()) {
            List<MissingContent.Missing> own = missing.stream().filter(m -> name.equals(m.registry)).toList();
            if (!own.isEmpty()) post(name, own);
        }
    }

    private <T extends IForgeRegistryEntry<T>> void postRegistry(String name, IForgeRegistry<T> registry, Kind kind, List<MissingContent.Missing> everything) {
        List<MissingContent.Missing> missing = everything.stream().filter(m -> m.kind == kind).toList();
        if (!missing.isEmpty()) post(new ResourceLocation("minecraft", name), registry, missing);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void post(String name, List<MissingContent.Missing> missing) {
        Registries1122.Reg reg = registries().get(name);
        post(new ResourceLocation(name), reg, missing);
        if (reg.mcc$missing == null) return;
        for (MissingContent.Missing m : missing) {
            if (m.target != null || m.handled || m.refused) continue;
            var key = new ResourceLocation(m.name);
            try {
                IForgeRegistryEntry made = reg.mcc$missing.createMissing(key, false);
                if (made == null) continue;
                if (made.getRegistryName() == null) made.setRegistryName(key);
                reg.mcc$unasked(() -> reg.register(made)); // the registries are locked, and Forge put it in all the same
                m.handled = m.kept = true;
                MissingContent.undo(() -> reg.mcc$unasked(() -> reg.remove(made.getRegistryName())));
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").warn("The stand-in for {} of {} could not be made", m.name, name, e);
            }
        }
    }

    private <T extends IForgeRegistryEntry<T>> void post(ResourceLocation name, IForgeRegistry<T> registry, List<MissingContent.Missing> missing) {
        Map<MissingContent.Missing, MissingMappings.Mapping<T>> asked = new IdentityHashMap<>();
        List<MissingMappings.Mapping<T>> all = new java.util.ArrayList<>();
        for (MissingContent.Missing m : missing) {
            var mapping = new MissingMappings.Mapping<>(registry, new ResourceLocation(m.name), m.id);
            asked.put(m, mapping);
            all.add(mapping);
        }
        toBus.accept(new MissingMappings<>(name, registry, all));
        asked.forEach((m, mapping) -> {
            if (mapping.getAction() == MissingMappings.Action.REMAP) m.target = mapping.getTarget();
            else if (mapping.getAction() == MissingMappings.Action.IGNORE) m.handled = true;
            else if (mapping.getAction() == MissingMappings.Action.FAIL) {
                // Forge 1.12.2 filed it in a list nothing read: the world opened without the entry and without a question for it
                m.handled = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").error(
                        "{} of {} is gone from this world, and its mod did not want the world opened without it; it opens all the same, as in Forge 1.12.2", m.name, name);
            }
            else if (mapping.getAction() == MissingMappings.Action.WARN) {
                m.handled = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").warn("{} may cause world breakage!", m.name);
            }
        });
    }

    // ------------------------------------------------------------------ the other registries Forge saved

    /** By the name Forge gave them, those of a {@link Kind} left out. */
    @SuppressWarnings("rawtypes")
    private static Map<String, Registries1122.Reg> registries() {
        Map<String, Registries1122.Reg> out = new java.util.LinkedHashMap<>();
        out.put("minecraft:biomes", Registries1122.BIOMES);
        out.put("minecraft:soundevents", Registries1122.SOUND_EVENTS);
        out.put("minecraft:potiontypes", Registries1122.POTION_TYPES);
        out.put("minecraft:enchantments", Registries1122.ENCHANTMENTS);
        out.put("minecraft:villagerprofessions", Registries1122.VILLAGER_PROFESSIONS);
        for (Registries1122.Reg<?> reg : Registries1122.customRegistries()) {
            ResourceLocation name = Registries1122.customName(reg);
            if (name != null) out.put(name.toString(), reg);
        }
        return out;
    }

    /** Registry by registry, name to modern id, as it is when the first world opens: Forge's registries were frozen by then, and no world's stand-ins are in yet. */
    private static Map<String, Map<String, net.minecraft.resources.ResourceLocation>> entries;

    @SuppressWarnings("unchecked")
    private static synchronized Map<String, Map<String, net.minecraft.resources.ResourceLocation>> collected() {
        if (entries != null) return entries;
        Map<String, Map<String, net.minecraft.resources.ResourceLocation>> out = new java.util.LinkedHashMap<>();
        registries().forEach((registry, reg) -> {
            if (!reg.mcc$saved) return;
            Map<String, net.minecraft.resources.ResourceLocation> names = new java.util.LinkedHashMap<>();
            ((Map<ResourceLocation, Object>) reg.mcc$own()).forEach((name, value) -> names.put(name.toString(), modern(registry, name, value)));
            out.put(registry, names);
        });
        return entries = out;
    }

    /** For tests. */
    public static synchronized void forget() {
        entries = null;
    }

    private static net.minecraft.resources.ResourceLocation modern(String registry, ResourceLocation name, Object value) {
        try {
            return switch (registry) {
                case "minecraft:biomes" -> BiomeBridge1122.modernId((legacyconnector.v1_12_2.net.minecraft.world.biome.Biome) value);
                case "minecraft:enchantments" -> Enchantments1122.modernId(name);
                case "minecraft:potiontypes" -> {
                    var potion = org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.holder((legacyconnector.v1_12_2.net.minecraft.potion.PotionType) value);
                    yield potion == null ? name.mcc$modern() : potion.unwrapKey().orElseThrow().location();
                }
                case "minecraft:villagerprofessions" -> name.mcc$modern();
                default -> null;
            };
        } catch (RuntimeException | LinkageError e) {
            return null; // a name the modern game cannot have
        }
    }

    @Override
    public Map<String, String> sources() {
        Map<String, String> out = new java.util.HashMap<>();
        for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.ordered()) {
            if (mod.version.equals("1.12.2")) out.put(mod.legacyId.toLowerCase(java.util.Locale.ROOT), mod.minecraftVersion());
        }
        return out;
    }

    @Override
    public void entries(MissingContent.Entries out) {
        collected().forEach((registry, names) -> {
            if (!registry.startsWith("minecraft:")) out.registry(registry); // the game's are always there
            names.forEach((name, modern) -> out.add(registry, name, modern));
        });
    }

    @Override
    public boolean hasRegistry(String registry) {
        return registries().containsKey(registry);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public boolean has(String registry, String name) {
        collected();
        Registries1122.Reg reg = registries().get(registry);
        if (reg == null) return false;
        ResourceLocation key = new ResourceLocation(name);
        if ("minecraft".equals(key.getNamespace())) Registries1122R.registerVanilla(); // a mod had replaced an entry of the game
        return reg.containsKey(key) || reg.containsKey(reg.mcc$dealias(key)); // Forge looked through a registry's aliases too
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public String nameOf(MissingContent.Missing missing) {
        Registries1122.Reg reg = registries().get(missing.registry);
        ResourceLocation name = reg == null ? null : reg.mcc$name((IForgeRegistryEntry) missing.target);
        return name == null ? null : name.toString();
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public net.minecraft.resources.ResourceLocation alias(String registry, String from, String to, Consumer<Runnable> undo) {
        Registries1122.Reg reg = registries().get(registry);
        ResourceLocation old = new ResourceLocation(from), now = new ResourceLocation(to);
        if (reg.mcc$alias(old, now)) undo.accept(() -> reg.mcc$unalias(old));
        return modern(registry, now, reg.getValue(now));
    }

    @Override
    public net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> modern(String registry) {
        return switch (registry) {
            case "minecraft:biomes" -> net.minecraft.core.registries.Registries.BIOME;
            case "minecraft:enchantments" -> net.minecraft.core.registries.Registries.ENCHANTMENT;
            case "minecraft:potiontypes" -> net.minecraft.core.registries.Registries.POTION;
            case "minecraft:villagerprofessions" -> net.minecraft.core.registries.Registries.VILLAGER_PROFESSION;
            default -> null;
        };
    }

    @Override
    public net.minecraft.resources.ResourceLocation idOf(Kind kind, Object target, int meta) {
        if (kind == Kind.ENTITY || kind == Kind.EFFECT) {
            var name = ((IForgeRegistryEntry<?>) target).getRegistryName();
            if (name == null) return null;
            return kind == Kind.EFFECT ? name.mcc$modern() : net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(Registries1122.modernEntityId(name.toString())));
        }
        if (kind == Kind.BLOCK) {
            var modern = BlockBridge1122.modern((Block) target);
            if (modern == null && ((Block) target).mcc$modern instanceof net.minecraft.world.level.block.Block b) modern = b;
            return modern == null ? null : BuiltInRegistries.BLOCK.getKey(modern);
        }
        var modern = ItemBridge1122.modern((Item) target, meta);
        return modern == null ? null : BuiltInRegistries.ITEM.getKey(modern);
    }
}
