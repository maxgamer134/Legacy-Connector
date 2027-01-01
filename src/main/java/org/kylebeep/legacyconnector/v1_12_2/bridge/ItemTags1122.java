package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.mojang.serialization.DynamicOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import org.kylebeep.legacyconnector.core.LegacyText;
import org.kylebeep.legacyconnector.core.PrivateUseColors;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.core.itemdata.ItemTagParts;
import org.kylebeep.legacyconnector.core.itemdata.PlainItemData;
import org.kylebeep.legacyconnector.core.itemdata.TagPart;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * The keys of a 1.12.2 stack's tag (1.8.9 to 1.11.2 on the same class) that the game keeps in components. Enchantments are {@link StoredEnchantments1122},
 * signed books {@link WrittenBooks1122}.
 */
public final class ItemTags1122 {
    static final String BLOCK_ENTITY = "BlockEntityTag";
    static final Map<String, Holder<Attribute>> ATTRIBUTES = attributes();

    /** The flags are last: they are set on what the others made. */
    public static final ItemTagParts PARTS = new ItemTagParts(PlainItemData.name(ItemTags1122::text), PlainItemData.lore(ItemTags1122::text), PlainItemData.locName(),
            PlainItemData.colour(), PlainItemData.quill(), PlainItemData.repairCost(), PlainItemData.unbreakable(), PlainItemData.modifiers(ATTRIBUTES, true),
            new Potion(), PlainItemData.head(), PlainItemData.star(), PlainItemData.rocket(), new Contents(), new Patterns(), new ShieldBase(),
            new PlacedData1122.Loot(), new PlacedData1122.Lock(), new PlacedData1122.Block(), new PlacedData1122.Entity(),
            new MapIcons(), PlainItemData.mapColour(), PlainItemData.mapScale("map_scale_direction"),
            new Blocks("CanDestroy", DataComponents.CAN_BREAK), new Blocks("CanPlaceOn", DataComponents.CAN_PLACE_ON), PlainItemData.hideFlags());

    private ItemTags1122() {}

    /** The text with its codes as styles, or as it is when the styles would not read back as the same codes. */
    private static Component text(String old) {
        if (PrivateUseColors.has(old)) return Stacks1122.legacyText(old);
        if (old.contains("\u00a7r") || old.contains("\u00a7R")) return LegacyText.text(old);
        Component styled = Stacks1122.legacyText(old);
        if (!LegacyText.of(styled).equals(old)) return Component.literal(old);
        // a colour code ended the old font's tilt, also the one the game puts in front of a renamed item's name
        for (Component run : styled.getSiblings()) {
            if (run.getStyle().getColor() != null && !run.getStyle().isItalic() && run instanceof MutableComponent own) own.withStyle(s -> s.withItalic(false));
        }
        return styled;
    }

    private static Map<String, Holder<Attribute>> attributes() {
        Map<String, Holder<Attribute>> out = new HashMap<>();
        for (String name : List.of("generic.maxHealth", "generic.followRange", "generic.knockbackResistance", "generic.movementSpeed", "generic.flyingSpeed",
                "generic.attackDamage", "generic.attackSpeed", "generic.armor", "generic.armorToughness", "generic.luck", "generic.reachDistance", "horse.jumpStrength",
                "zombie.spawnReinforcements", "forge.swimSpeed")) {
            var attribute = IAttribute.mcc$modernByName(name);
            if (attribute != null) out.put(name, attribute);
        }
        return out;
    }

    // ------------------------------------------------------------------ potions

    /** {@code Potion}, {@code CustomPotionColor} and {@code CustomPotionEffects}, of potions and tipped arrows. */
    private static final class Potion extends TagPart {
        Potion() {
            super(DataComponents.POTION_CONTENTS, null, true, "Potion", "CustomPotionColor", "CustomPotionEffects");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getItem() instanceof PotionItem || stack.is(Items.TIPPED_ARROW);
        }

        @Override
        protected Tag read(ItemStack stack) {
            PotionContents contents = own(stack, DataComponents.POTION_CONTENTS);
            if (contents == null) return null;
            CompoundTag out = new CompoundTag();
            var type = org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.legacy(contents.potion().orElse(null));
            if (type != null) out.putString("Potion", type.getRegistryName().toString()); // the name the mod gave it
            else contents.potion().flatMap(Holder::unwrapKey).ifPresent(k -> out.putString("Potion", k.location().toString()));
            contents.customColor().ifPresent(c -> out.putInt("CustomPotionColor", c));
            ListTag effects = new ListTag();
            for (MobEffectInstance e : contents.customEffects()) {
                var legacy = PotionEffect.mcc$fromModern(e);
                if (legacy != null) effects.add(legacy.writeCustomPotionEffectToNBT(new NBTTagCompound()).mcc$modern());
            }
            if (!effects.isEmpty()) out.put("CustomPotionEffects", effects);
            return out.isEmpty() ? null : out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            CompoundTag c = (CompoundTag) value;
            Optional<Holder<net.minecraft.world.item.alchemy.Potion>> potion = c.contains("Potion", Tag.TAG_STRING) ? named(c.getString("Potion")) : Optional.empty();
            Optional<Integer> colour = c.contains("CustomPotionColor", Tag.TAG_ANY_NUMERIC) ? Optional.of(c.getInt("CustomPotionColor")) : Optional.empty();
            List<MobEffectInstance> effects = new ArrayList<>();
            ListTag list = c.getList("CustomPotionEffects", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                var legacy = PotionEffect.readCustomPotionEffectFromNBT(new NBTTagCompound(list.getCompound(i)));
                var effect = legacy == null ? null : legacy.mcc$toModern();
                if (effect != null) effects.add(effect);
            }
            if (potion.isEmpty() && colour.isEmpty() && effects.isEmpty()) return false;
            set(stack, DataComponents.POTION_CONTENTS, new PotionContents(potion, colour, effects));
            return true;
        }

        /** The potion of a 1.12.2 name: a mod's type by the name the mod gave it, else the game's or a modern mod's. */
        private static Optional<Holder<net.minecraft.world.item.alchemy.Potion>> named(String name) {
            if (name.isEmpty()) return Optional.empty();
            var type = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.POTION_TYPES.getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name))
                    instanceof legacyconnector.v1_12_2.net.minecraft.potion.PotionType t ? t : null;
            var own = org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.holder(type);
            if (own != null) return Optional.of(own);
            var id = ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(name));
            return id == null ? Optional.empty() : BuiltInRegistries.POTION.getHolder(id).map(h -> h);
        }
    }

    // ------------------------------------------------------------------ block entity data

    /** {@code BlockEntityTag.Items}, of the game's own containers; a mod's block reads its tag itself. */
    private static final class Contents extends TagPart {
        Contents() {
            super(DataComponents.CONTAINER, BLOCK_ENTITY, "Items");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getPrototype().has(DataComponents.CONTAINER) && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft");
        }

        @Override
        protected Tag read(ItemStack stack) {
            ItemContainerContents contents = own(stack, DataComponents.CONTAINER);
            if (contents == null) return null;
            ListTag out = new ListTag();
            for (int slot = 0; slot < contents.getSlots(); slot++) {
                ItemStack held = contents.getStackInSlot(slot);
                if (held.isEmpty()) continue;
                CompoundTag c = Stacks1122.fromModern(held).writeToNBT(new NBTTagCompound()).mcc$modern();
                c.putByte("Slot", (byte) slot);
                out.add(c);
            }
            return out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) return false;
            List<ItemStack> held = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                int slot = list.getCompound(i).getByte("Slot") & 255;
                while (held.size() <= slot) held.add(ItemStack.EMPTY);
                held.set(slot, Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new NBTTagCompound(list.getCompound(i).copy()))));
            }
            set(stack, DataComponents.CONTAINER, ItemContainerContents.fromItems(held));
            return true;
        }

        @Override
        protected boolean same(Tag value, Tag now) {
            return now != null && SavedItems1122.unmarked(value).equals(SavedItems1122.unmarked(now));
        }
    }

    /** {@code BlockEntityTag.Patterns}, of banners and shields. */
    private static final class Patterns extends TagPart {
        Patterns() {
            super(DataComponents.BANNER_PATTERNS, BLOCK_ENTITY, "Patterns");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getItem() instanceof BannerItem || stack.is(Items.SHIELD);
        }

        private static BannerPattern old(BannerPatternLayers.Layer layer) {
            return BannerPattern.mcc$of(layer.pattern());
        }

        @Override
        protected Tag read(ItemStack stack) {
            BannerPatternLayers layers = own(stack, DataComponents.BANNER_PATTERNS);
            if (layers == null) return null;
            ListTag out = new ListTag();
            for (var layer : layers.layers()) {
                BannerPattern pattern = old(layer);
                if (pattern == null) continue;
                CompoundTag c = new CompoundTag();
                c.putString("Pattern", pattern.getHashname());
                c.putInt("Color", 15 - layer.color().getId());
                out.add(c);
            }
            return out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            var registry = MigrateContext.registries().registry(Registries.BANNER_PATTERN).orElse(null);
            if (!(value instanceof ListTag list) || !list.isEmpty() && (registry == null || list.getElementType() != Tag.TAG_COMPOUND)) return false;
            List<BannerPatternLayers.Layer> layers = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                BannerPattern pattern = BannerPattern.byHash(list.getCompound(i).getString("Pattern"));
                if (pattern == null) continue;
                DyeColor colour = DyeColor.byId(15 - (list.getCompound(i).getInt("Color") & 15));
                registry.getHolder(ResourceKey.create(Registries.BANNER_PATTERN, pattern.mcc$id()))
                        .ifPresent(holder -> layers.add(new BannerPatternLayers.Layer(holder, colour)));
            }
            if (layers.isEmpty() && !list.isEmpty()) return false;
            BannerPatternLayers now = own(stack, DataComponents.BANNER_PATTERNS);
            if (now != null) for (var layer : now.layers()) if (old(layer) == null) layers.add(layer); // the list could not show it, so nobody took it away
            set(stack, DataComponents.BANNER_PATTERNS, new BannerPatternLayers(layers));
            return true;
        }
    }

    /** {@code BlockEntityTag.Base}, of shields; a banner's colour is its item. */
    private static final class ShieldBase extends TagPart {
        ShieldBase() {
            super(DataComponents.BASE_COLOR, BLOCK_ENTITY, "Base");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.is(Items.SHIELD);
        }

        @Override
        protected Tag read(ItemStack stack) {
            DyeColor colour = own(stack, DataComponents.BASE_COLOR);
            return colour == null ? null : IntTag.valueOf(15 - colour.getId());
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof NumericTag n)) return false;
            set(stack, DataComponents.BASE_COLOR, DyeColor.byId(15 - (n.getAsInt() & 15)));
            return true;
        }
    }

    // ------------------------------------------------------------------ maps

    /** {@code Decorations}: the icons a map was made with. The type is a number, the order of 1.12.2's icons. */
    private static final class MapIcons extends TagPart {
        private static final List<Holder<MapDecorationType>> TYPES = List.of(MapDecorationTypes.PLAYER, MapDecorationTypes.FRAME, MapDecorationTypes.RED_MARKER,
                MapDecorationTypes.BLUE_MARKER, MapDecorationTypes.TARGET_X, MapDecorationTypes.TARGET_POINT, MapDecorationTypes.PLAYER_OFF_MAP,
                MapDecorationTypes.PLAYER_OFF_LIMITS, MapDecorationTypes.WOODLAND_MANSION, MapDecorationTypes.OCEAN_MONUMENT);

        MapIcons() {
            super(DataComponents.MAP_DECORATIONS, null, "Decorations");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.is(Items.FILLED_MAP);
        }

        @Override
        protected Tag read(ItemStack stack) {
            MapDecorations icons = own(stack, DataComponents.MAP_DECORATIONS);
            if (icons == null) return null;
            ListTag out = new ListTag();
            icons.decorations().forEach((id, icon) -> {
                int type = TYPES.indexOf(icon.type());
                if (type < 0) return;
                CompoundTag c = new CompoundTag();
                c.putByte("type", (byte) type);
                c.putString("id", id);
                c.putDouble("x", icon.x());
                c.putDouble("z", icon.z());
                c.putDouble("rot", icon.rotation());
                out.add(c);
            });
            return out.isEmpty() && !icons.decorations().isEmpty() ? null : out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) return false;
            Map<String, MapDecorations.Entry> icons = new LinkedHashMap<>();
            MapDecorations now = own(stack, DataComponents.MAP_DECORATIONS);
            if (now != null) now.decorations().forEach((id, icon) -> { // the list could not show it, so nobody took it away
                if (!TYPES.contains(icon.type())) icons.put(id, icon);
            });
            for (int i = 0; i < list.size(); i++) {
                CompoundTag c = list.getCompound(i);
                int type = c.getByte("type");
                if (type >= 0 && type < TYPES.size())
                    icons.put(c.getString("id"), new MapDecorations.Entry(TYPES.get(type), c.getDouble("x"), c.getDouble("z"), (float) c.getDouble("rot")));
            }
            if (icons.isEmpty() && !list.isEmpty()) return false;
            set(stack, DataComponents.MAP_DECORATIONS, new MapDecorations(icons));
            return true;
        }
    }

    // ------------------------------------------------------------------ adventure mode

    /** {@code CanDestroy} and {@code CanPlaceOn}: block names. One old name can be several of the game's blocks. */
    private static final class Blocks extends TagPart {
        private static final DynamicOps<Tag> OPS = RegistryOps.create(NbtOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        private static Map<String, List<Block>> byName;
        private final DataComponentType<AdventureModePredicate> kind;

        Blocks(String key, DataComponentType<AdventureModePredicate> kind) {
            super(kind, null, key);
            this.kind = kind;
        }

        private static String name(Block block) {
            if (block instanceof Legacy1122Block b) return b.legacy().getRegistryName() == null ? null : b.legacy().getRegistryName().toString();
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) return null;
            int key = VanillaFlattening.nearestLegacyKey(block.defaultBlockState());
            String name = key < 0 ? null : VanillaFlattening.legacyName(key >> 4);
            return name == null ? null : ResourceLocation.parse(name).toString();
        }

        private static synchronized List<Block> blocks(String name) {
            if (byName == null) {
                Map<String, List<Block>> all = new HashMap<>();
                for (Block block : BuiltInRegistries.BLOCK) {
                    String old = name(block);
                    if (old != null) all.computeIfAbsent(old, k -> new ArrayList<>()).add(block);
                }
                byName = all;
            }
            var id = ResourceLocation.tryParse(name);
            return id == null ? List.of() : byName.getOrDefault(id.toString(), List.of());
        }

        /** The game's predicates in their saved form, which is the only way to look into them. */
        private static ListTag predicates(AdventureModePredicate p) {
            return AdventureModePredicate.CODEC.encodeStart(OPS, p).result().orElse(null) instanceof CompoundTag c && c.get("predicates") instanceof ListTag list ? list : new ListTag();
        }

        /** The old names of a predicate's blocks; none when it asks for more than a block. */
        private static Set<String> names(Tag predicate) {
            Set<String> out = new LinkedHashSet<>();
            if (!(predicate instanceof CompoundTag c) || c.contains("state") || c.contains("nbt")) return out;
            List<String> blocks = new ArrayList<>();
            if (c.get("blocks") instanceof ListTag list) for (int i = 0; i < list.size(); i++) blocks.add(list.getString(i));
            else blocks.add(c.getString("blocks"));
            for (String block : blocks) {
                var id = ResourceLocation.tryParse(block); // null: a tag
                String name = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).map(Blocks::name).orElse(null);
                if (name != null) out.add(name);
            }
            return out;
        }

        @Override
        protected Tag read(ItemStack stack) {
            AdventureModePredicate own = own(stack, kind);
            if (own == null) return null;
            Set<String> names = new LinkedHashSet<>();
            for (Tag predicate : predicates(own)) names.addAll(names(predicate));
            ListTag out = new ListTag();
            for (String name : names) out.add(StringTag.valueOf(name));
            return out.isEmpty() ? null : out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof ListTag list) || list.getElementType() != Tag.TAG_STRING) return false;
            List<BlockPredicate> out = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                List<Block> blocks = blocks(list.getString(i));
                if (!blocks.isEmpty()) out.add(BlockPredicate.Builder.block().of(blocks).build());
            }
            if (out.isEmpty()) return false;
            AdventureModePredicate now = own(stack, kind);
            if (now != null) for (Tag p : predicates(now)) // one the old form has no words for stays
                if (names(p).isEmpty()) BlockPredicate.CODEC.parse(OPS, p).result().ifPresent(out::add);
            set(stack, kind, new AdventureModePredicate(out, now == null || now.showInTooltip()));
            return true;
        }
    }
}
