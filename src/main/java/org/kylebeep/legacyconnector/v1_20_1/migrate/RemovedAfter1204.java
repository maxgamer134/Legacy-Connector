package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.PlayPayloadContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** What jars of 1.20.2 to 1.20.4 call that later releases changed (mc-calls rows of the changed- folders). */
public final class RemovedAfter1204 {
    private RemovedAfter1204() {}

    /** {@code JigsawPlacement.addPieces} of 1.20.3 to 1.20.6: no dimension padding and waterlogging applied, as then. */
    public static Optional<net.minecraft.world.level.levelgen.structure.Structure.GenerationStub> addPieces(
            net.minecraft.world.level.levelgen.structure.Structure.GenerationContext context,
            net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool> pool,
            Optional<net.minecraft.resources.ResourceLocation> jigsawName, int depth, BlockPos pos, boolean expansionHack,
            Optional<net.minecraft.world.level.levelgen.Heightmap.Types> heightmap, int maxDistance,
            net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup aliases) {
        return net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement.addPieces(context, pool, jigsawName, depth, pos, expansionHack, heightmap,
                maxDistance, aliases, net.minecraft.world.level.levelgen.structure.pools.DimensionPadding.ZERO,
                net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
    }

    /** {@code entity.getMyRidingOffset(vehicle)} of 20.2 to 20.4: a mod's own answer, or what the game's entities answered then. */
    public static float ridingOffset(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Entity vehicle) {
        return entity instanceof LegacyRidingOffset204 own ? own.getMyRidingOffset(vehicle) : superRidingOffset(entity, vehicle);
    }

    /** {@code super.getMyRidingOffset(vehicle)} in a mod's override. */
    public static float superRidingOffset(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Entity vehicle) {
        return (float) OldBody1201.rider(entity, "1.20.4");
    }

    /** {@code stack.areAttachmentsCompatible(other)}: 1.21.1's stacks carry no attachments. */
    public static boolean attachmentsCompatible(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack other) {
        return true;
    }

    /** {@code INBTSerializable.serializeNBT()} of 20.x. */
    public static net.minecraft.nbt.Tag serializeNbt(net.neoforged.neoforge.common.util.INBTSerializable<?> value) {
        return value.serializeNBT(MigrateContext.provider());
    }

    /** {@code INBTSerializable.deserializeNBT(tag)} of 20.x. */
    @SuppressWarnings("unchecked")
    public static void deserializeNbt(net.neoforged.neoforge.common.util.INBTSerializable<?> value, net.minecraft.nbt.Tag tag) {
        ((net.neoforged.neoforge.common.util.INBTSerializable<net.minecraft.nbt.Tag>) value).deserializeNBT(MigrateContext.provider(), tag);
    }

    /** {@code RecipeManager.fromJson(id, json)} of 20.2 to 20.4. */
    public static net.minecraft.world.item.crafting.RecipeHolder<?> recipeHolderFromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
        return new net.minecraft.world.item.crafting.RecipeHolder<>(id, Round6Compat.recipeFromJson(id, json));
    }

    public static net.minecraft.world.item.crafting.RecipeHolder<?> recipeHolderFromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json,
            net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        return recipeHolderFromJson(id, json);
    }

    /** {@code ArmorTrim.getTrim(registries, stack)}: the trim is a component of the stack now. */
    public static java.util.Optional<net.minecraft.world.item.armortrim.ArmorTrim> armorTrim(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.item.ItemStack stack, boolean warn) {
        return java.util.Optional.ofNullable(stack.get(net.minecraft.core.component.DataComponents.TRIM));
    }

    /** {@code RandomizableContainer.setBlockEntityLootTable} with the table's id. */
    public static void blockEntityLootTable(net.minecraft.world.level.BlockGetter level, net.minecraft.util.RandomSource random,
            net.minecraft.core.BlockPos pos, net.minecraft.resources.ResourceLocation table) {
        net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, random, pos,
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table));
    }

    /** {@code Player.getPickRange(creative)} of 20.4: the block reach. */
    public static float pickRange(net.minecraft.world.entity.player.Player player, boolean creative) {
        return (float) player.blockInteractionRange();
    }

    /** {@code SkullBlockEntity.resolveGameProfile(tag)} of 20.4: a head's profile is a component the game resolves itself. */
    public static void resolveSkullProfile(net.minecraft.nbt.CompoundTag tag) {
    }

    /** {@code new IngredientType<>(codec)} of 20.4. */
    public static <T extends net.neoforged.neoforge.common.crafting.ICustomIngredient> net.neoforged.neoforge.common.crafting.IngredientType<T> ingredientType(
            com.mojang.serialization.Codec<T> codec) {
        return new net.neoforged.neoforge.common.crafting.IngredientType<>(com.mojang.serialization.MapCodec.assumeMapUnsafe(codec));
    }

    /** {@code LootItemConditions.DIRECT_CODEC}. */
    public static com.mojang.serialization.Codec<?> directLootCondition() {
        return net.minecraft.world.level.storage.loot.predicates.LootItemCondition.DIRECT_CODEC;
    }

    /* The attributes NeoForge 20.5 and 20.6 typed Holder. */
    public static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> blockReach() {
        return EntityCompat.blockReach();
    }

    public static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> entityReach() {
        return EntityCompat.entityReach();
    }

    public static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> entityGravity() {
        return EntityCompat.entityGravity();
    }

    public static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> stepHeightAddition() {
        return EntityCompat.stepHeightAddition();
    }

    /** {@code recipe.assemble(container, provider)} of 1.20.5 and 1.20.6. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.item.ItemStack assemble(net.minecraft.world.item.crafting.Recipe recipe, net.minecraft.world.Container container,
            net.minecraft.core.HolderLookup.Provider provider) {
        MigrateContext.remember(provider);
        return recipe.assemble(BridgeHelpers.input(recipe, container), provider);
    }

    /** {@code AddLayers.getSkin(model)} of 20.x, which answered the living entity renderer. */
    public static net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> livingSkinRenderer(
            net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event, net.minecraft.client.resources.PlayerSkin.Model model) {
        return event.getSkin(model) instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> renderer ? renderer : null;
    }

    /** The type registries took a {@code Codec} until 1.20.5; a codec built from a record already is a map codec underneath. */
    public static <A> MapCodec<A> mapCodec(Codec<A> codec) {
        return codec instanceof MapCodec.MapCodecCodec<A> map ? map.codec() : codec.fieldOf("value");
    }

    /** NeoForge 20.x's sleeping time question, answered as Forge 1.20.1's is. */
    public static boolean onSleepingTimeCheck(Player player, Optional<BlockPos> sleepingLocation) {
        return ForgeApiTail1201.fireSleepingTimeCheck(player, sleepingLocation);
    }

    /** 1.20.2's shaped recipe took the size and ingredients that are the pattern since 1.20.3. */
    public static ShapedRecipePattern pattern(int width, int height, NonNullList<Ingredient> ingredients) {
        return new ShapedRecipePattern(width, height, ingredients, Optional.empty());
    }

    /** NeoForge 20.4 had the packet handler and the work handler on every payload context, not only the play one. */
    public static legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPacketHandler packetHandler(IPayloadContext context) {
        return new PlayPayloadContext(context).packetHandler();
    }

    /** NeoForge 20.4's registry was an object; 1.21.1's is static, so there is none to hand out. */
    public static net.neoforged.neoforge.network.registration.NetworkRegistry networkRegistry() {
        return null;
    }

    public static boolean isConnected(net.neoforged.neoforge.network.registration.NetworkRegistry registry,
            net.minecraft.network.protocol.common.ServerCommonPacketListener listener, net.minecraft.resources.ResourceLocation payload) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(listener, payload);
    }

    public static boolean isConnected(net.neoforged.neoforge.network.registration.NetworkRegistry registry,
            net.minecraft.network.protocol.common.ClientCommonPacketListener listener, net.minecraft.resources.ResourceLocation payload) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(listener, payload);
    }

    /** 1.20.5 added whether the player came through a transfer. */
    public static net.minecraft.server.network.CommonListenerCookie createInitial(com.mojang.authlib.GameProfile profile) {
        return net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
    }

    public static legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IReplyHandler replyHandler(IPayloadContext context) {
        return new PlayPayloadContext(context).replyHandler();
    }

    public static legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.ISynchronizedWorkHandler workHandler(IPayloadContext context) {
        return new PlayPayloadContext(context).workHandler();
    }

    /** {@code Screen.hideWidgets}. */
    public static void hideWidgets(net.minecraft.client.gui.components.AbstractWidget[] widgets) {
        for (net.minecraft.client.gui.components.AbstractWidget widget : widgets) widget.visible = false;
    }

    /** The grid a tab bar lays its buttons out in, inside 1.21.1's linear layout. */
    public static net.minecraft.client.gui.layouts.GridLayout tabBarGrid(Object bar) {
        var linear = (net.minecraft.client.gui.layouts.LinearLayout) field(net.minecraft.client.gui.components.tabs.TabNavigationBar.class, "layout",
                net.minecraft.client.gui.layouts.LinearLayout.class, bar);
        return (net.minecraft.client.gui.layouts.GridLayout) field(net.minecraft.client.gui.layouts.LinearLayout.class, "wrapped",
                net.minecraft.client.gui.layouts.GridLayout.class, linear);
    }

    /** {@code ShapedRecipePattern.data()}: the key and rows the pattern was read from, kept in the same record. */
    @SuppressWarnings("unchecked")
    public static Optional<Object> patternData(net.minecraft.world.item.crafting.ShapedRecipePattern pattern) {
        return (Optional<Object>) field(net.minecraft.world.item.crafting.ShapedRecipePattern.class, "data", Optional.class, pattern);
    }

    private static Object field(Class<?> owner, String name, Class<?> type, Object target) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type).get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The result of a 20.4 override of {@code getPassengerAttachmentPoint}. */
    public static net.minecraft.world.phys.Vec3 toVec3(org.joml.Vector3f point) {
        return new net.minecraft.world.phys.Vec3(point);
    }

    /** {@code super.getPassengerAttachmentPoint(...)} of such an override: what the nearest class of the game above the mod's answers. */
    public static org.joml.Vector3f superAttachmentPoint(net.minecraft.world.entity.Entity self, net.minecraft.world.entity.Entity passenger,
            net.minecraft.world.entity.EntityDimensions dimensions, float scale) {
        var type = MethodType.methodType(net.minecraft.world.phys.Vec3.class, net.minecraft.world.entity.Entity.class,
                net.minecraft.world.entity.EntityDimensions.class, float.class);
        for (Class<?> c = self.getClass(); c != null; c = c.getSuperclass()) {
            if (!c.getName().startsWith("net.minecraft.")) continue;
            try {
                var lookup = MethodHandles.privateLookupIn(c, MethodHandles.lookup());
                var point = (net.minecraft.world.phys.Vec3) lookup.findSpecial(c, "getPassengerAttachmentPoint", type, c).invoke(self, passenger, dimensions, scale);
                return point.toVector3f();
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no class of the game above " + self.getClass());
    }

    /** Firework colours, an array before 1.20.5. */
    public static it.unimi.dsi.fastutil.ints.IntList intList(int[] colors) {
        return it.unimi.dsi.fastutil.ints.IntArrayList.wrap(colors);
    }

    /** Forge's {@code CompoundTag.builder()}. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTBuilder.Builder nbtBuilder() {
        return new legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTBuilder() {}.nbt();
    }

    /** The list a 20.4 flower's constructor was given, in the record 1.20.5 made of it. */
    public static net.minecraft.world.item.component.SuspiciousStewEffects stewEffects(java.util.List<net.minecraft.world.item.component.SuspiciousStewEffects.Entry> effects) {
        return new net.minecraft.world.item.component.SuspiciousStewEffects(effects);
    }

    /** {@code EffectEntry.effect()}: the effect itself, a holder of it from 1.20.5 on. */
    public static net.minecraft.world.effect.MobEffect stewEffect(net.minecraft.world.item.component.SuspiciousStewEffects.Entry entry) {
        return entry.effect().value();
    }
}
