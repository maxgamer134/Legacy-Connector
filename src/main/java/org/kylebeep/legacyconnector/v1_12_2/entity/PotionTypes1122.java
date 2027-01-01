package org.kylebeep.legacyconnector.v1_12_2.entity;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GameNamed1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods' 1.12.2 potion types as modern potions. Each type a mod registers gets a {@link LegacyPotion} in the game's potion registry, so the game
 * itself lists its bottles and tipped arrows, colours and names them, brews them and applies their effects.
 */
public final class PotionTypes1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Potions");
    private static final Map<PotionType, Holder<Potion>> POTIONS = new ConcurrentHashMap<>();
    /** The items a potion type names, in 1.12.2's lang files {@code <item>.effect.<type>}. */
    private static final String[] ITEMS = {"potion", "splash_potion", "lingering_potion", "tipped_arrow"};

    private PotionTypes1122() {}

    /** A potion type was registered: makes and registers its modern potion, or gives the one of the type it replaces the new type. */
    public static void register(PotionType type) {
        var name = type == null ? null : type.getRegistryName();
        if (name == null || POTIONS.containsKey(type)) return;
        if ("minecraft".equals(name.getNamespace()) && Vanilla1122.isPotionType(name.getPath())) {
            if (type != PotionType.mcc$vanilla(name.getPath())) take(name.getPath(), type);
            return;
        }
        try {
            for (var known : POTIONS.entrySet()) {
                // a registry override (Forge 1.12's ForgeRegistry): the later type takes the name, the potion made for the first runs it
                if (name.equals(known.getKey().getRegistryName()) && known.getValue().value() instanceof LegacyPotion potion) {
                    potion.type = type;
                    potion.made = null;
                    POTIONS.put(type, known.getValue());
                    return;
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GameNamed1122.owner(name.getNamespace(), IForgeRegistryEntry.Impl.mcc$activeModId()),
                    Ids.normalizePath(name.getPath()).replace('/', '_'));
            String called = type.getNamePrefixed("");
            LegacyPotion potion = new LegacyPotion(called, type);
            if (LegacyRegistrar.register(BuiltInRegistries.POTION, id, potion) != potion) return; // the registrar has said why
            BuiltInRegistries.POTION.getHolder(id).ifPresent(h -> POTIONS.put(type, h));
            for (String item : ITEMS) {
                String old = item + ".effect.";
                LegacyLang.alias("item.minecraft." + old + called, () -> List.of(potion.type.getNamePrefixed(old)));
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Potion type {} could not become a modern potion: {}", name, e.toString());
        }
    }

    /** The game's own potions whose name a mod's type took, with what answers for them; replaced as a whole, as the game's threads read it. */
    private static volatile Map<Potion, LegacyPotion> taken = Map.of();

    private static synchronized void take(String path, PotionType type) {
        Potion own = BuiltInRegistries.POTION.getOptional(ResourceLocation.withDefaultNamespace(path)).orElse(null);
        if (own == null) return; // "empty" has no potion today
        Map<Potion, LegacyPotion> now = new java.util.HashMap<>(taken);
        now.put(own, new LegacyPotion(path, type));
        taken = Map.copyOf(now);
    }

    /** What answers for the game's own potion because a mod's type took its name ({@code PotionEffectsTaken1122Mixin}), or null. */
    public static Potion taken(Potion own) {
        return taken.get(own);
    }

    /** The modern potion of a mod's type, or null. */
    public static Holder<Potion> holder(PotionType type) {
        return type == null ? null : POTIONS.get(type);
    }

    /** The type a modern potion was made for, or null when it is not one of these. */
    public static PotionType legacy(Holder<Potion> potion) {
        return potion != null && potion.isBound() && potion.value() instanceof LegacyPotion l ? l.type : null;
    }

    /** A mod's potion type: its effects are asked when needed, as a type may be registered before the effects it names. */
    static final class LegacyPotion extends Potion {
        private volatile PotionType type;
        private volatile Made made;

        /** The effects made of one of the type's lists. */
        private record Made(List<PotionEffect> from, List<MobEffectInstance> effects) {}

        LegacyPotion(String name, PotionType type) {
            super(name);
            this.type = type;
        }

        @Override
        public List<MobEffectInstance> getEffects() {
            List<PotionEffect> from = type.getEffects();
            Made known = made;
            if (known != null && known.from == from) return known.effects;
            List<MobEffectInstance> out = new ArrayList<>(from.size());
            for (PotionEffect effect : from) {
                var modern = effect == null ? null : effect.mcc$toModern();
                if (modern != null) out.add(modern);
            }
            out = List.copyOf(out);
            // kept only when it is final: a mod's own class may answer another list each time, and an effect may still be without its modern one
            if (from instanceof ImmutableList && out.size() == from.size()) made = new Made(from, out);
            return out;
        }

        @Override
        public boolean hasInstantEffects() {
            return type.hasInstantEffect();
        }
    }
}
