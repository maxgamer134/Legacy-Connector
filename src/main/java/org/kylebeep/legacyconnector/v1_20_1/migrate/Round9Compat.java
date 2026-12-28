package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Common-side helpers of gap round 9 (1.20.1 mods on 1.21.1): overrides the bridges turn around ({@code dropCustomDeathLoot}, {@code onArmorTick}), the
 * banner pattern API, the cauldron interaction result and the effect blend data. Reached from {@code mc-calls.tsv} and {@code mc-bridges.tsv}.
 */
public final class Round9Compat {
    private Round9Compat() {}

    // ---- dropCustomDeathLoot(DamageSource, int looting, boolean recentlyHit) -------------------------------------------------------------

    /** The level the new {@code dropCustomDeathLoot(ServerLevel, ...)} needs for a super call of the old shape. */
    public static ServerLevel serverLevelOf(LivingEntity entity) {
        return (ServerLevel) entity.level();
    }

    /** The old {@code looting} argument: the looting level of what the damage source's attacker holds (the new method has no such argument). */
    public static int looting(DamageSource source) {
        if (source != null && source.getEntity() instanceof LivingEntity killer && MigrateContext.registries() != null) {
            Holder<Enchantment> looting = MigrateContext.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
            return killer.getMainHandItem().getEnchantmentLevel(looting);
        }
        return 0;
    }

    // ---- onArmorTick(ItemStack, Level, Player) ---------------------------------------------------------------------------------------------

    /**
     * The player wearing {@code stack} when {@code Item.inventoryTick} runs for one of the four armour slots, else null. 1.21.1's inventory ticks the armour
     * list with the index inside that list, so an armour slot is told from a hotbar slot by the identity of the stack there.
     */
    public static Player wornBy(Entity entity, int slot, ItemStack stack) {
        if (entity instanceof Player player && slot >= 0 && slot < 4 && player.getInventory().armor.get(slot) == stack) return player;
        return null;
    }

    /** {@code super.onArmorTick(...)} of Forge's {@code IForgeItem}: a no-op default. */
    public static void noArmorTick(Item item, ItemStack stack, Level level, Player player) {}

    /**
     * {@code stack.onArmorTick(level, player)}: Forge's inventory ran it for the worn armour. APPROXIMATION: nothing here, the item's own override already
     * runs every tick through the {@code inventoryTick} bridge, a second call from a mod's own hook would tick twice.
     */
    public static void stackArmorTick(ItemStack stack, Level level, Player player) {}

    /** {@code new Pack.Info(description, format, features)}: the pack is taken as compatible with this version (APPROXIMATION: the format is not compared). */
    public static net.minecraft.server.packs.repository.Pack.Metadata newPackInfo(net.minecraft.network.chat.Component description, int format,
            net.minecraft.world.flag.FeatureFlagSet features) {
        return new net.minecraft.server.packs.repository.Pack.Metadata(description, net.minecraft.server.packs.repository.PackCompatibility.COMPATIBLE, features, List.of());
    }

    // ---- banners -------------------------------------------------------------------------------------------------------------------------------

    private static final Map<String, String> PATTERN_CODES = Map.ofEntries(
            Map.entry("b", "base"), Map.entry("bl", "square_bottom_left"), Map.entry("br", "square_bottom_right"), Map.entry("tl", "square_top_left"),
            Map.entry("tr", "square_top_right"), Map.entry("bs", "stripe_bottom"), Map.entry("ts", "stripe_top"), Map.entry("ls", "stripe_left"),
            Map.entry("rs", "stripe_right"), Map.entry("cs", "stripe_center"), Map.entry("ms", "stripe_middle"), Map.entry("drs", "stripe_downright"),
            Map.entry("dls", "stripe_downleft"), Map.entry("ss", "small_stripes"), Map.entry("cr", "cross"), Map.entry("sc", "straight_cross"),
            Map.entry("bt", "triangle_bottom"), Map.entry("tt", "triangle_top"), Map.entry("bts", "triangles_bottom"), Map.entry("tts", "triangles_top"),
            Map.entry("ld", "diagonal_left"), Map.entry("rd", "diagonal_right"), Map.entry("lud", "diagonal_up_left"), Map.entry("rud", "diagonal_up_right"),
            Map.entry("mc", "circle"), Map.entry("mr", "rhombus"), Map.entry("vh", "half_vertical"), Map.entry("hh", "half_horizontal"),
            Map.entry("vhr", "half_vertical_right"), Map.entry("hhb", "half_horizontal_bottom"), Map.entry("bo", "border"), Map.entry("cbo", "curly_border"),
            Map.entry("gra", "gradient"), Map.entry("gru", "gradient_up"), Map.entry("bri", "bricks"), Map.entry("glb", "globe"), Map.entry("cre", "creeper"),
            Map.entry("sku", "skull"), Map.entry("flo", "flower"), Map.entry("moj", "mojang"), Map.entry("pig", "piglin"));

    /** The pattern id path of a pre-1.20.5 short code ({@code "bs"} -> {@code stripe_bottom}), or null for a code the old list never had. */
    public static String patternPath(String code) {
        return PATTERN_CODES.get(code);
    }

    /** The pattern of an old code, or of the id {@link #code} gives one the old list never had; null when there is none (any more). */
    static Holder<BannerPattern> pattern(String code) {
        String path = PATTERN_CODES.getOrDefault(code, code);
        Identifier id = Identifier.tryParse(path);
        var patterns = id == null ? null : MigrateContext.registries().lookup(Registries.BANNER_PATTERN).orElse(null);
        return patterns == null ? null : patterns.get(ResourceKey.create(Registries.BANNER_PATTERN, id)).orElse(null);
    }

    private static String code(Holder<BannerPattern> pattern) {
        Identifier id = pattern.unwrapKey().map(ResourceKey::identifier).orElse(Identifier.withDefaultNamespace("base"));
        if (!id.getNamespace().equals("minecraft")) return id.toString(); // a mod's or data pack's pattern: found again by its whole id
        for (Map.Entry<String, String> e : PATTERN_CODES.entrySet()) if (e.getValue().equals(id.getPath())) return e.getKey();
        return id.getPath();
    }

    /** {@code BannerPattern.getHashname()}: the short code of the pattern ({@code "bs"}); the asset's path for a pattern the old list never had. */
    public static String hashname(BannerPattern pattern) {
        String path = pattern.assetId().getPath();
        for (Map.Entry<String, String> e : PATTERN_CODES.entrySet()) if (e.getValue().equals(path)) return e.getKey();
        return path;
    }

    /** {@code BannerPattern.location(key, banner)} (removed in 1.20.5): {@code entity/banner/<path>} or {@code entity/shield/<path>}. */
    public static Identifier bannerPatternLocation(ResourceKey<?> pattern, boolean banner) {
        String prefix = banner ? "entity/banner/" : "entity/shield/";
        return pattern.identifier().withPrefix(prefix);
    }

    /** {@code BannerBlockEntity.createPatterns(base, listTag)}: the layers of the old {@code [{Pattern, Color}]} list, the base colour first. */
    public static List<Pair<Holder<BannerPattern>, DyeColor>> createPatterns(DyeColor base, ListTag tags) {
        List<Pair<Holder<BannerPattern>, DyeColor>> out = new ArrayList<>();
        Holder<BannerPattern> baseHolder = pattern("b");
        if (baseHolder != null) out.add(Pair.of(baseHolder, base == null ? DyeColor.WHITE : base));
        if (tags != null) {
            for (int i = 0; i < tags.size(); i++) {
                CompoundTag layer = tags.getCompoundOrEmpty(i);
                Holder<BannerPattern> holder = pattern(layer.getStringOr("Pattern", ""));
                if (holder != null) out.add(Pair.of(holder, DyeColor.byId(layer.getIntOr("Color", 0))));
            }
        }
        return out;
    }

    /** {@code BannerBlockEntity.getItemPatterns(stack)}: the layers of the banner item as the old {@code [{Pattern, Color}]} list (or null without layers). */
    public static ListTag getItemPatterns(ItemStack stack) {
        return layersTag(stack.get(DataComponents.BANNER_PATTERNS));
    }

    /** {@code bannerBlockEntity.itemPatterns}: the entity's layers as the old {@code [{Pattern, Color}]} list (null without layers, as an entity loaded none). */
    public static ListTag bannerItemPatterns(BannerBlockEntity banner) {
        return layersTag(banner.getPatterns());
    }

    static ListTag layersTag(BannerPatternLayers layers) {
        if (layers == null || layers.layers().isEmpty()) return null;
        ListTag out = new ListTag();
        for (BannerPatternLayers.Layer layer : layers.layers()) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Pattern", code(layer.pattern()));
            tag.putInt("Color", layer.color().getId());
            out.add((Tag) tag);
        }
        return out;
    }

    /**
     * {@code BlockItem.setBlockEntityData(stack, type, tag)}: the {@code BlockEntityTag} of the stack, whose parts 1.21.1 keeps in components of
     * their own (a banner's {@code Patterns}, a chest's {@code Items}) go there ({@link ItemTagKeys}); the rest is the block entity data.
     */
    public static void setBlockEntityData(ItemStack stack, net.minecraft.world.level.block.entity.BlockEntityType<?> type, CompoundTag tag) {
        if (stack.isEmpty()) return;
        CompoundTag data = tag == null ? new CompoundTag() : tag.copy();
        if (data.isEmpty()) {
            ItemStackNbt.removeTagKey(stack, "BlockEntityTag");
            return;
        }
        Identifier id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
        if (id != null) data.putString("id", id.toString());
        ItemStackNbt.addTagElement(stack, "BlockEntityTag", data);
    }

    /** {@code BannerBlockEntity.getPatternCount(stack)}. */
    public static int getPatternCount(ItemStack stack) {
        BannerPatternLayers layers = stack.get(DataComponents.BANNER_PATTERNS);
        return layers == null ? 0 : layers.layers().size();
    }

    /** {@code BannerBlockEntity.removeLastPattern(stack)}. */
    public static void removeLastPattern(ItemStack stack) {
        BannerPatternLayers layers = stack.get(DataComponents.BANNER_PATTERNS);
        if (layers == null || layers.layers().isEmpty()) return;
        BannerPatternLayers rest = layers.removeLast();
        if (rest.layers().isEmpty()) stack.remove(DataComponents.BANNER_PATTERNS);
        else stack.set(DataComponents.BANNER_PATTERNS, rest);
    }

    /** {@code bannerBlockEntity.getPatterns()}: the old list of (pattern, colour) pairs, the base colour as the first layer. */
    public static List<Pair<Holder<BannerPattern>, DyeColor>> getPatternsList(BannerBlockEntity banner) {
        List<Pair<Holder<BannerPattern>, DyeColor>> out = new ArrayList<>();
        Holder<BannerPattern> base = pattern("b");
        if (base != null) out.add(Pair.of(base, banner.getBaseColor()));
        for (BannerPatternLayers.Layer layer : banner.getPatterns().layers()) out.add(Pair.of(layer.pattern(), layer.color()));
        return out;
    }

    // ---- cauldron ---------------------------------------------------------------------------------------------------------------------------

    /**
     * {@code CauldronInteraction.interact(...)} answered an {@code InteractionResult}; 1.21.1 answers an {@code ItemInteractionResult}. APPROXIMATION: the
     * item-only results ({@code PASS_TO_DEFAULT_BLOCK_INTERACTION}, {@code SKIP_DEFAULT_BLOCK_INTERACTION}) become PASS and FAIL. An interaction a MOD implements
     * with the 1.20.1 return type is not bridged here (the interface method changed its return type).
     */
    public static InteractionResult cauldronInteract(net.minecraft.core.cauldron.CauldronInteraction interaction, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, ItemStack stack) {
        return cauldronResult(interaction.interact(state, level, pos, player, hand, stack));
    }

    /** The 1.21.1 cauldron result as the 1.20.1 {@code InteractionResult}. */
    public static InteractionResult cauldronResult(ItemInteractionResult result) {
        return switch (result) {
            case SUCCESS -> InteractionResult.SUCCESS;
            case CONSUME -> InteractionResult.CONSUME;
            case CONSUME_PARTIAL -> InteractionResult.CONSUME;
            case FAIL -> InteractionResult.FAIL;
            default -> InteractionResult.PASS;
        };
    }

    /** A mod's own {@code CauldronInteraction} (1.20.1 return type) as the 1.21.1 interface wants it: the inverse of {@link #cauldronInteract}. PASS lets the block's default interaction run. */
    public static ItemInteractionResult itemResult(InteractionResult result) {
        if (result == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return switch (result) {
            case SUCCESS -> ItemInteractionResult.SUCCESS;
            case CONSUME -> ItemInteractionResult.CONSUME;
            case CONSUME -> ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> ItemInteractionResult.FAIL;
            default -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        };
    }

    // ---- effect blend data ------------------------------------------------------------------------------------------------------------------

    /** {@code MobEffectInstance.getFactorData()}: 1.21.1 blends through {@code getBlendFactor}; the 1.20.1 data object is not kept (empty). */
    public static Optional<LegacyFactorData> getFactorData(MobEffectInstance instance) {
        return Optional.empty();
    }

    /** {@code MobEffect.createFactorData()}. */
    public static Optional<LegacyFactorData> createFactorData(MobEffect effect) {
        return Optional.empty();
    }

    // ---- Forge API leftovers ----------------------------------------------------------------------------------------------------------------

    /** {@code CommonHooks.hasNoElements(ingredient)}: no item of the ingredient is a real stack. */
    public static boolean hasNoElements(net.minecraft.world.item.crafting.Ingredient ingredient) {
        for (ItemStack stack : ingredient.getItems()) if (!stack.isEmpty()) return false;
        return true;
    }

    /**
     * {@code ModConfig.getHandler()}: FML 4 reads the files itself; the handler reads a file only when a mod asks it to (a config loaded by hand). The receiver is
     * an {@code Object}: a mod's own config subclass (moved to {@code LegacyModConfig}) answers with its own handler, an override included.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler configHandler(Object config) {
        if (config instanceof legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig l) return l.getHandler();
        return new legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler();
    }
}
