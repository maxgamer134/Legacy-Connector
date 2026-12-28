package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;

/**
 * Armor materials of 1.20.1 (an interface the mod implements, see {@link LegacyArmorMaterial}) as 1.21.1 wants them: a {@code Holder<ArmorMaterial>} for the
 * {@code ArmorItem} constructor, durability on the item properties (the item took it from the material before), and the way back for {@code getMaterial()}.
 */
public final class ArmorCompat {
    private static final Map<LegacyArmorMaterial, Holder<ArmorMaterial>> CACHE = new ConcurrentHashMap<>();
    /** By identity: the record's hash asks its sound, which may not be registered yet, and two equal materials stay two. */
    private static final Map<ArmorMaterial, LegacyArmorMaterial> BACK = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    private ArmorCompat() {}

    private static final Map<ArmorMaterial, ArmorMaterial.Layer> OVERLAYS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * The untinted second texture of a dyeable piece ({@code <name>_layer_1_overlay}): up to 1.20.1 the item being dyeable drew it, for any material; 1.21.1 lists
     * it in the material, which here is shared with pieces that take no dye. Null for a material of the game, whose layers say it all.
     */
    public static ArmorMaterial.Layer overlay(ArmorMaterial material) {
        LegacyArmorMaterial old = BACK.get(material);
        return old == null || material.layers().size() != 1 ? null
                : OVERLAYS.computeIfAbsent(material, m -> new ArmorMaterial.Layer(layerId(name(old)), "_overlay", false));
    }

    /** Whether Forge's armour texture hooks were asked for this layer with the type "overlay". */
    public static boolean isOverlay(ArmorMaterial material, ArmorMaterial.Layer layer) {
        return material.layers().indexOf(layer) > 0 || layer != null && OVERLAYS.get(material) == layer;
    }

    public static Holder<ArmorMaterial> holder(LegacyArmorMaterial material) {
        if (material instanceof LegacyArmorMaterials v) return v.holder;
        return CACHE.computeIfAbsent(material, ArmorCompat::build);
    }

    private static Holder<ArmorMaterial> build(LegacyArmorMaterial m) {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type t : new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
            defense.put(t, m.getDefenseForType(t));
        }
        defense.put(ArmorItem.Type.BODY, m.getDefenseForType(ArmorItem.Type.CHESTPLATE));
        // up to 1.20.1 the item's constructor never asked for the sound (only ArmorItem.getEquipSound, when the piece is worn): up to 1.18.2 a mod's own
        // sounds are registered after its items
        ArmorMaterial built = new ArmorMaterial(defense, m.getEnchantmentValue(), new LateHolder<>(BuiltInRegistries.SOUND_EVENT, m::getEquipSound), m::getRepairIngredient,
                List.of(new ArmorMaterial.Layer(layerId(name(m)))), m.getToughness(), m.getKnockbackResistance());
        BACK.put(built, m);
        return Holder.direct(built);
    }

    /**
     * The material's name (its armor layer texture). 1.20.1's {@code ArmorMaterial.getName()} was {@code @OnlyIn(Dist.CLIENT)} and mods copied the annotation
     * onto their override, so a dedicated server strips the method at class load (1.20.1 never called it there); the 1.21.1 record is built on both sides,
     * so the server takes the enum constant's (or the class's) name: it never draws the layer, and the client keeps the real one.
     */
    private static String name(LegacyArmorMaterial m) {
        try {
            return m.getName();
        } catch (AbstractMethodError stripped) {
            String n = m instanceof Enum<?> e ? e.name() : m.getClass().getSimpleName();
            return n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        }
    }

    /**
     * The armour layer id of a 1.20.1 material name. 1.20.1 used the name only to build the default texture path when the armour was drawn (a mod that
     * gives its own texture never reaches it), so a name an id cannot hold ({@code "yellow seathworm"}) was harmless there; 1.21.1 needs the id when the
     * material is made. A valid name keeps its id; any other is split at its first {@code ':'} as the 1.20.1 renderer did, lower case, with every
     * character an id cannot hold made {@code _}.
     */
    static Identifier layerId(String name) {
        Identifier id = Identifier.tryParse(name);
        if (id != null) return id;
        int colon = name.indexOf(':');
        String namespace = colon < 0 ? "" : clean(name.substring(0, colon), true);
        String path = clean(colon < 0 ? name : name.substring(colon + 1), false);
        return Identifier.fromNamespaceAndPath(namespace.isEmpty() ? "minecraft" : namespace, path.isEmpty() ? "unnamed" : path);
    }

    private static String clean(String s, boolean namespace) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
            b.append(namespace ? (Identifier.validNamespaceChar(c) ? c : '_') : (Identifier.validPathChar(c) ? c : '_'));
        }
        return b.toString();
    }

    /** 1.20.1 {@code ArmorItem.Type.values()}: the four wearable slots (1.21.1 added BODY; mods size arrays by the length). */
    public static ArmorItem.Type[] typeValues() {
        return new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};
    }

    /**
     * The item properties of an armor piece: 1.20.1 derived the durability from the material and type with {@code defaultDurability}, which kept a
     * durability the mod had set and left a material without durability (0) undamageable.
     */
    public static Item.Properties properties(LegacyArmorMaterial material, ArmorItem.Type type, Item.Properties props) {
        return MiscCompat.defaultDurability(props, material.getDurabilityForType(type));
    }

    /** {@code ArmorItem.getMaterial()}. */
    public static LegacyArmorMaterial getMaterial(ArmorItem item) {
        return material(item.getMaterial());
    }

    /** The 1.20.1 material of a 1.21.1 material entry: the mod's own, a vanilla constant, else a view of the entry (a retyped mixin parameter too). */
    public static LegacyArmorMaterial material(Holder<ArmorMaterial> h) {
        if (h == null) return null;
        ArmorMaterial value = h.value();
        LegacyArmorMaterial back = BACK.get(value);
        if (back != null) return back;
        for (LegacyArmorMaterials v : LegacyArmorMaterials.values()) if (v.holder.value() == value) return v;
        return new Wrapped(value, h.unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown"));
    }

    /** {@code ArmorItem.getEquipSound()}. */
    public static SoundEvent getEquipSound(ArmorItem item) {
        return item.getEquipSound().value();
    }

    /** The legacy Equipable.getEquipSound() contract, unwrapped from the 1.21.1 holder. */
    public static SoundEvent getEquipSound(Equipable equipable) {
        return equipable.getEquipSound().value();
    }

    /** A 1.21.1 material seen through the 1.20.1 interface. */
    private record Wrapped(ArmorMaterial m, String name) implements LegacyArmorMaterial {
        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return 0;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return m.getDefense(type);
        }

        @Override
        public int getEnchantmentValue() {
            return m.enchantmentValue();
        }

        @Override
        public SoundEvent getEquipSound() {
            return m.equipSound().value();
        }

        @Override
        public net.minecraft.world.item.crafting.Ingredient getRepairIngredient() {
            return m.repairIngredient().get();
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public float getToughness() {
            return m.toughness();
        }

        @Override
        public float getKnockbackResistance() {
            return m.knockbackResistance();
        }
    }
}
