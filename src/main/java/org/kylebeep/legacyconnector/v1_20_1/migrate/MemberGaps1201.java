package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundPlaceGhostRecipePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.animal.FrogVariant;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/** Members 1.20.1 (and the older in-place versions) had and 1.21.1 removed or reshaped, found by the weekly link probe (forward/1.20.1/mc-calls.tsv). */
public final class MemberGaps1201 {
    private MemberGaps1201() {}

    /** Read on first use: the helper class itself must not load the block entity. */
    private static final class BrushableLoot {
        static final Field FIELD = find();

        private static Field find() {
            try {
                Field f = BrushableBlockEntity.class.getDeclaredField("lootTable");
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    /** {@code new ClientboundForgetLevelChunkPacket(x, z)}. */
    public static ClientboundForgetLevelChunkPacket newForgetChunk(int x, int z) {
        return new ClientboundForgetLevelChunkPacket(new ChunkPos(x, z));
    }

    /** {@code new ClientboundPlaceGhostRecipePacket(containerId, recipe)}: only the recipe's id is sent. */
    public static ClientboundPlaceGhostRecipePacket newGhostRecipe(int container, Recipe<?> recipe) {
        ResourceLocation id = RecipeCompat.getId(recipe);
        if (id == null) id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown");
        return new ClientboundPlaceGhostRecipePacket(container, new RecipeHolder<>(id, recipe));
    }

    /** {@code AttributeMap.hasModifier(Attribute, UUID)}. */
    public static boolean hasModifier(AttributeMap map, Attribute attribute, UUID id) {
        return map.hasModifier(HolderCompat.holder(attribute), HolderCompat.modifierId(id));
    }

    /** {@code AttributeMap.hasModifier(Holder, UUID)}. */
    public static boolean hasModifier(AttributeMap map, Holder<Attribute> attribute, UUID id) {
        return map.hasModifier(attribute, HolderCompat.modifierId(id));
    }

    /** {@code Scoreboard.resetPlayerScore(name, objective)}: every score of the name for a null objective. */
    public static void resetPlayerScore(Scoreboard scoreboard, String name, Objective objective) {
        ScoreHolder holder = ScoreHolder.forNameOnly(name);
        if (objective == null) scoreboard.resetAllPlayerScores(holder);
        else scoreboard.resetSinglePlayerScore(holder, objective);
    }

    /** {@code Scoreboard.forAllObjectives(criterion, name, action)}: the name's score in every objective of the criterion, made where it has none. */
    public static void forAllObjectives(Scoreboard scoreboard, net.minecraft.world.scores.criteria.ObjectiveCriteria criterion, String name,
            java.util.function.Consumer<LegacyScore> action) {
        for (Objective objective : java.util.List.copyOf(scoreboard.getObjectives())) {
            if (objective.getCriteria() == criterion) action.accept(MiddleCompat.playerScore(scoreboard, name, objective));
        }
    }

    /** {@code ThrownTrident.isChanneling()}: the enchantment of the thrown stack. */
    public static boolean isChanneling(ThrownTrident trident) {
        var own = AskedOverrides1201.own(trident, AskedOverrides1201.Channeling.class, "isChanneling()Z");
        return own != null ? own.isChanneling() : MiddleCompat.hasChanneling(trident.getWeaponItem());
    }

    /** {@code Entity.getBoundingBoxForPose(pose)}. */
    public static AABB boundingBoxForPose(Entity entity, Pose pose) {
        return entity.getDimensions(pose).makeBoundingBox(entity.position());
    }

    /** {@code BannerPattern.byHash(code)} of 1.19 to 1.20.1: the pattern of a short code ({@code "bs"}), null for an unknown one. */
    public static Holder<BannerPattern> bannerByHash(String code) {
        String path = code == null ? null : Round9Compat.patternPath(code);
        ResourceLocation id = path != null ? ResourceLocation.withDefaultNamespace(path) : BannerCodes1201.id(code);
        if (id == null) return null;
        ResourceKey<BannerPattern> key = ResourceKey.create(Registries.BANNER_PATTERN, id);
        return MigrateContext.registries().lookupOrThrow(Registries.BANNER_PATTERN).get(key).orElse(null);
    }

    /** The private field {@code BrushableBlockEntity.lootTable} (read through an access transformer): the table's id, null when it has none (left). */
    public static ResourceLocation brushableLootTable(BrushableBlockEntity block) {
        try {
            return BrushableLoot.FIELD != null && BrushableLoot.FIELD.get(block) instanceof ResourceKey<?> key ? key.location() : null;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    public static void setBrushableLootTable(BrushableBlockEntity block, ResourceLocation id) {
        if (BrushableLoot.FIELD == null) return;
        try {
            ResourceKey<LootTable> key = id == null ? null : ResourceKey.create(Registries.LOOT_TABLE, id);
            BrushableLoot.FIELD.set(block, key);
        } catch (IllegalAccessException e) {
            // unreadable: the block keeps its table
        }
    }

    /** {@code FrogVariant.COLD} and the others: registry keys since 1.20.5, the variant itself before. */
    public static FrogVariant frogVariant(ResourceKey<FrogVariant> key) {
        return BuiltInRegistries.FROG_VARIANT.get(key);
    }

    /** {@code CatVariant.ALL_BLACK} and the others, keys like the frogs'. */
    public static net.minecraft.world.entity.animal.CatVariant catVariantOf(ResourceKey<net.minecraft.world.entity.animal.CatVariant> key) {
        return BuiltInRegistries.CAT_VARIANT.get(key);
    }

    /** {@code BossHealthOverlay.GUI_BARS_LOCATION}: the sheet 1.20.2 split into sprites, composed when it is first bound ({@code LegacyGuiSheets}). */
    public static ResourceLocation guiBars() {
        return ResourceLocation.withDefaultNamespace("textures/gui/bars.png");
    }

    /** {@code ForgeRegistry.getKey(int)}, which answers a resource key: null for a free number. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceKey registryKeyById(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, int id) {
        ResourceLocation name = registry.getKey(id);
        return name == null ? null : ResourceKey.create(registry.getRegistryKey(), name);
    }

    /** {@code LivingEntity.onSoulSpeedBlock()}: whether the block it stands on is one Soul Speed works on. */
    public static boolean onSoulSpeedBlock(net.minecraft.world.entity.LivingEntity entity) {
        return entity.level().getBlockState(entity.getBlockPosBelowThatAffectsMyMovement()).is(net.minecraft.tags.BlockTags.SOUL_SPEED_BLOCKS);
    }

    /** {@code data.getBlockForcedChunks()} and {@code getEntityForcedChunks()} with Forge's tracker. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.TicketTracker<net.minecraft.core.BlockPos> blockForcedChunks(net.minecraft.world.level.ForcedChunksSavedData data) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.TicketTracker.mcc$of(data.getBlockForcedChunks());
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.TicketTracker<java.util.UUID> entityForcedChunks(net.minecraft.world.level.ForcedChunksSavedData data) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.TicketTracker.mcc$of(data.getEntityForcedChunks());
    }

    /** {@code ForcedChunksSavedData.load(tag)}: 1.20.5 hands the registries along, which forced chunks do not use. */
    public static net.minecraft.world.level.ForcedChunksSavedData loadForcedChunks(net.minecraft.nbt.CompoundTag tag) {
        return net.minecraft.world.level.ForcedChunksSavedData.load(tag, MigrateContext.registries());
    }

    /** {@code AdvancementRewards.Builder.loot(id)}: a table was named by its id. */
    public static net.minecraft.advancements.AdvancementRewards.Builder rewardLoot(ResourceLocation table) {
        return net.minecraft.advancements.AdvancementRewards.Builder.loot(ResourceKey.create(Registries.LOOT_TABLE, table));
    }

    public static net.minecraft.advancements.AdvancementRewards.Builder addRewardLoot(net.minecraft.advancements.AdvancementRewards.Builder builder, ResourceLocation table) {
        return builder.addLootTable(ResourceKey.create(Registries.LOOT_TABLE, table));
    }

    /** Forge's {@code PlayerList.addPlayer(player)} / {@code removePlayer(player)}: the list of players itself, nothing else is told. */
    public static boolean addPlayer(net.minecraft.server.players.PlayerList list, net.minecraft.server.level.ServerPlayer player) {
        return list.players.add(player);
    }

    public static boolean removePlayer(net.minecraft.server.players.PlayerList list, net.minecraft.server.level.ServerPlayer player) {
        return list.players.remove(player);
    }

    /** {@code CompoundTag.entries()} (reached through a mixin invoker): the tags by name, not to be changed; a set of entries in 1.21.1. */
    public static java.util.Map<String, net.minecraft.nbt.Tag> tagEntries(net.minecraft.nbt.CompoundTag tag) {
        return java.util.Collections.unmodifiableMap(tag.tags);
    }

    /** {@code Frog.setVariant(variant)}: 1.21.1 takes its holder. */
    public static void setFrogVariant(net.minecraft.world.entity.animal.frog.Frog frog, net.minecraft.world.entity.animal.FrogVariant variant) {
        frog.setVariant(net.minecraft.core.registries.BuiltInRegistries.FROG_VARIANT.wrapAsHolder(variant));
    }

    /** The grower a {@code new MangrovePropaguleBlock(properties)} had built in. */
    public static net.minecraft.world.level.block.grower.TreeGrower mangroveGrower() {
        return net.minecraft.world.level.block.grower.TreeGrower.MANGROVE;
    }

    /** Forge's private {@code ItemStack.capNBT}: the capability data a stack was made with ({@code Caps1201.capNbt}). */
    public static net.minecraft.nbt.CompoundTag stackCapabilityData(net.minecraft.world.item.ItemStack stack) {
        return legacyconnector.v1_20_1.Caps1201.capNbt(stack);
    }

    public static void setStackCapabilityData(net.minecraft.world.item.ItemStack stack, net.minecraft.nbt.CompoundTag data) {
        legacyconnector.v1_20_1.Caps1201.capNbt(stack, data);
    }

    /** {@code EnchantmentHelper.runIterationOnItem(visitor, stack)} (private until 1.20.1): the arguments changed places and the visitor gets holders now. */
    public static void visitEnchantments(LegacyEnchantmentVisitor visitor, net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) return;
        net.minecraft.world.item.enchantment.EnchantmentHelper.runIterationOnItem(stack, (holder, level) -> visitor.accept(LegacyEnchantments.legacy(holder), level));
    }

    /** {@code EnchantmentHelper.runIterationOnInventory(visitor, stacks)} (private until 1.20.1, gone since). */
    public static void visitEnchantments(LegacyEnchantmentVisitor visitor, Iterable<net.minecraft.world.item.ItemStack> stacks) {
        for (net.minecraft.world.item.ItemStack stack : stacks) visitEnchantments(visitor, stack);
    }

    /** The number format of an objective built as in 1.20.1: none, the display slot's own. */
    public static net.minecraft.network.chat.numbers.NumberFormat noNumberFormat() {
        return null;
    }
}
