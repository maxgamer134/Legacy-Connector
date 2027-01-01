package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylebeep.legacyconnector.core.registry.ArmorMaterialEntries;

/**
 * Armor materials of 1.20.1 (an interface the mod implements, see {@link LegacyArmorMaterial}) as 1.21.1 wants them: a {@code Holder<ArmorMaterial>} for the
 * {@code ArmorItem} constructor, durability on the item properties (the item took it from the material before), and the way back for {@code getMaterial()}.
 */
public final class ArmorCompat {
    private static final Map<LegacyArmorMaterial, Holder<ArmorMaterial>> CACHE = new ConcurrentHashMap<>();
    /** What {@link #lookup} made for a material no item was made with (yet). */
    private static final Map<LegacyArmorMaterial, Holder<ArmorMaterial>> OUTSIDE = new ConcurrentHashMap<>();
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

    /**
     * The entry of the material an item is being made with, registered at the first one. For item constructors only: the registry is compared when a client
     * joins a server, so an entry may not come from anything only one side does (drawing, a tooltip: {@link #lookup}).
     */
    public static Holder<ArmorMaterial> holder(LegacyArmorMaterial material) {
        Holder<ArmorMaterial> game = ofTheGame(material);
        return game != null ? game
                : CACHE.computeIfAbsent(material, m -> ArmorMaterialEntries.register(entryId(modOfClass.apply(m.getClass()), className(m)), record(m)));
    }

    /** What a caller that only asks about a material gets: the entry its items were made with, else a holder outside the registry. Registers nothing. */
    public static Holder<ArmorMaterial> lookup(LegacyArmorMaterial material) {
        Holder<ArmorMaterial> known = ofTheGame(material);
        if (known == null) known = CACHE.get(material);
        return known != null ? known : OUTSIDE.computeIfAbsent(material, m -> Holder.direct(record(m)));
    }

    /** A vanilla constant, or the view of an entry that is there already ({@link #material}): that entry, never a second one. Null for a mod's own. */
    private static Holder<ArmorMaterial> ofTheGame(LegacyArmorMaterial material) {
        if (material instanceof LegacyArmorMaterials v) return v.holder;
        return material instanceof Wrapped w ? BuiltInRegistries.ARMOR_MATERIAL.wrapAsHolder(w.m()) : null;
    }

    private static ArmorMaterial record(LegacyArmorMaterial m) {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type t : new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
            defense.put(t, m.getDefenseForType(t));
        }
        defense.put(ArmorItem.Type.BODY, m.getDefenseForType(ArmorItem.Type.CHESTPLATE));
        // up to 1.20.1 the item's constructor never asked for the sound (only ArmorItem.getEquipSound, when the piece is worn): up to 1.18.2 a mod's own
        // sounds are registered after its items
        // a registered material is read by native mods: one without a repair ingredient answers an empty one, never null
        ArmorMaterial built = new ArmorMaterial(defense, m.getEnchantmentValue(), new LateHolder<>(BuiltInRegistries.SOUND_EVENT, m::getEquipSound),
                () -> Objects.requireNonNullElse(m.getRepairIngredient(), Ingredient.EMPTY),
                List.of(new ArmorMaterial.Layer(layerId(name(m)))), m.getToughness(), m.getKnockbackResistance());
        BACK.put(built, m);
        return built;
    }

    /**
     * The registry id of an entry: {@code mod} is the mod whose code it comes from (null: none). Neither part may depend on which mod is loading at the
     * moment: mod constructors run side by side, so that differs from one start to the next and between a client and its server.
     */
    static ResourceLocation entryId(String mod, String path) {
        return ResourceLocation.fromNamespaceAndPath(mod == null ? "legacyconnector" : mod, clean(path, false));
    }

    /** The mod whose jar holds a class, or null for the layer's, the game's and NeoForge's own. Replaced by tests, which have no mod files. */
    static Function<Class<?>, String> modOfClass = ArmorCompat::modOfModFile;

    private static String modOfModFile(Class<?> c) {
        String module = c.getModule().getName();
        var mods = net.neoforged.fml.ModList.get();
        if (module == null || mods == null) return null;
        for (var file : mods.getModFiles()) {
            if (!module.equals(file.moduleName()) || file.getMods().isEmpty()) continue;
            String id = file.getMods().get(0).getModId();
            return id.equals("minecraft") || id.equals("neoforge") || id.equals("legacyconnector") ? null : id;
        }
        return null;
    }

    /** The mod of the nearest code on the stack that is one's: a subclass's constructor, or whoever called {@code new} on a class of the layer. */
    static String callingMod() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(s -> s.map(f -> modOfClass.apply(f.getDeclaringClass())).filter(Objects::nonNull).findFirst().orElse(null));
    }

    /** The enum constant's name, else the class's own (an anonymous class keeps its outer class's: {@code Gear$1}). A proxy's number is left out. */
    private static String className(LegacyArmorMaterial m) {
        if (m instanceof Enum<?> e) return e.name();
        if (java.lang.reflect.Proxy.isProxyClass(m.getClass())) return "proxy";
        String n = m.getClass().getName();
        return n.substring(n.lastIndexOf('.') + 1);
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
    static ResourceLocation layerId(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null) return id;
        int colon = name.indexOf(':');
        String namespace = colon < 0 ? "" : clean(name.substring(0, colon), true);
        String path = clean(colon < 0 ? name : name.substring(colon + 1), false);
        return ResourceLocation.fromNamespaceAndPath(namespace.isEmpty() ? "minecraft" : namespace, path.isEmpty() ? "unnamed" : path);
    }

    private static String clean(String s, boolean namespace) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
            b.append(namespace ? (ResourceLocation.validNamespaceChar(c) ? c : '_') : (ResourceLocation.validPathChar(c) ? c : '_'));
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

    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_MATERIAL = OwnMethods1201.own("getMaterial", LegacyArmorMaterial.class);

    /** {@code item.getMaterial()} of a caller that is not the item's own super call: a mod's piece may name another material than it was made with. */
    public static LegacyArmorMaterial askMaterial(ArmorItem item) {
        var own = OWN_MATERIAL.get(item.getClass());
        return own.isPresent() ? (LegacyArmorMaterial) OwnMethods1201.invoke(own.get(), item) : getMaterial(item);
    }

    /** Whether the item's class is a mod's with a {@code getMaterial()} of its own. */
    public static boolean hasOwnMaterial(ArmorItem item) {
        return OWN_MATERIAL.get(item.getClass()).isPresent();
    }

    /** The entry of the material {@link #askMaterial} names, where the game itself asks an item: Forge 1.20.1's armour layer, equip sound and piglins did. */
    public static Holder<ArmorMaterial> askedHolder(ArmorItem item) {
        return askedHolder(item, item.getMaterial());
    }

    /** {@link #askedHolder(ArmorItem)}, with the entry the item was made with. */
    public static Holder<ArmorMaterial> askedHolder(ArmorItem item, Holder<ArmorMaterial> made) {
        var own = OWN_MATERIAL.get(item.getClass());
        if (own.isEmpty()) return made;
        LegacyArmorMaterial asked = (LegacyArmorMaterial) OwnMethods1201.invoke(own.get(), item);
        return asked == null || made != null && BACK.get(made.value()) == asked ? made : lookup(asked);
    }

    /** {@code super.getMaterial()}, and what an item without a method of its own answers. */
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
        return new Wrapped(value, viewName(value, h.unwrapKey().map(k -> k.location()).orElse(null)));
    }

    /**
     * The name of a material of the game or a modern mod. 1.20.1 made the texture's path of it ({@code <namespace>:textures/models/armor/<name>_layer_1.png},
     * the namespace being the part before a colon, else minecraft), and so do mods that make the path themselves: it names the material's first layer.
     */
    private static String viewName(ArmorMaterial material, ResourceLocation entry) {
        ResourceLocation id = entry;
        if (!material.layers().isEmpty()) {
            ResourceLocation texture = material.layers().get(0).texture(false);
            String path = texture.getPath(), folder = "textures/models/armor/";
            int end = path.lastIndexOf("_layer_1");
            if (path.startsWith(folder) && end > folder.length()) id = texture.withPath(path.substring(folder.length(), end));
        }
        return id == null ? "unknown" : id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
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

    /** {@code armor.getSlot()}. */
    public static net.minecraft.world.entity.EquipmentSlot slotOf(net.minecraft.world.item.ArmorItem armor) {
        return armor.getEquipmentSlot();
    }
}
