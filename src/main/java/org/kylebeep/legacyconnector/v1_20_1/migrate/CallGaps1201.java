package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** 1.20.1 calls of members 1.21.1 removed or reshaped, answered with the 1.21.1 equivalent (forward/1.20.1/mc-calls.tsv). */
public final class CallGaps1201 {
    private CallGaps1201() {}

    private static final DynamicCommandExceptionType UNKNOWN_ITEM_MODIFIER = new DynamicCommandExceptionType(
            id -> Component.translatableWithFallback("argument.item_modifier.id.unknown", "Unknown item modifier '" + id + "'", id));

    /**
     * {@code ResourceLocationArgument.getItemModifier(context, name)}: the item modifier named by an id argument. 1.20.1 looked it up in the server's
     * loot data; 1.21.1 keeps item modifiers in the reloadable registry {@code ITEM_MODIFIER}. Unknown ids fail the command, as they did.
     */
    public static LootItemFunction getItemModifier(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(context, name);
        return context.getSource().getServer().reloadableRegistries().lookup().lookup(Registries.ITEM_MODIFIER)
                .flatMap(r -> r.get(ResourceKey.create(Registries.ITEM_MODIFIER, id)))
                .map(Holder::value)
                .orElseThrow(() -> UNKNOWN_ITEM_MODIFIER.create(id));
    }

    /**
     * {@code Painting.loadVariant(tag)}: the variant a painting's saved data names under {@code variant}. Painting variants are a data-driven registry in
     * 1.21.1; the tag is read through {@code Painting.VARIANT_MAP_CODEC} with the current registries.
     */
    public static Optional<Holder<PaintingVariant>> loadVariant(CompoundTag tag) {
        if (tag == null) return Optional.empty();
        var ops = MigrateContext.registries().createSerializationContext(NbtOps.INSTANCE);
        return Painting.VARIANT_MAP_CODEC.codec().parse(ops, tag).result();
    }

    /**
     * {@code Advancement.getChildren()}: the advancements whose parent it is. 1.21.1 keeps the links in the tree of nodes (the server's advancement
     * manager, else the connected client's).
     */
    public static Iterable<AdvancementHolder> getChildren(AdvancementHolder holder) {
        AdvancementNode node = node(holder);
        if (node == null) return List.of();
        List<AdvancementHolder> out = new ArrayList<>();
        for (AdvancementNode child : node.children()) out.add(child.holder());
        return out;
    }

    /** {@code Advancement.addChild(child)}: links the child's node under this one's in the same tree, when both are there. */
    public static void addChild(AdvancementHolder holder, AdvancementHolder child) {
        AdvancementTree tree = tree();
        if (tree == null || child == null) return;
        AdvancementNode node = tree.get(holder);
        AdvancementNode childNode = tree.get(child);
        if (node != null && childNode != null && node != childNode) node.addChild(childNode);
    }

    @Nullable
    private static AdvancementNode node(AdvancementHolder holder) {
        AdvancementTree tree = tree();
        return tree == null ? null : tree.get(holder);
    }

    @Nullable
    private static AdvancementTree tree() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getAdvancements().tree();
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? Client.tree() : null;
    }

    /**
     * 1.20.1 {@code BeehiveBlockEntity.storeBee(CompoundTag, int, boolean)}: a bee's saved data enters the hive with the time it has spent there
     * and a minimum stay of 2400 ticks with nectar, 600 without (1.20.1's values). 1.21.1 takes that as an {@code Occupant}.
     */
    public static void storeBee(net.minecraft.world.level.block.entity.BeehiveBlockEntity hive, net.minecraft.nbt.CompoundTag entityData, int ticksInHive,
                                boolean hasNectar) {
        hive.storeBee(new net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant(
                net.minecraft.world.item.component.CustomData.of(entityData), ticksInHive, hasNectar ? 2400 : 600));
    }

    /**
     * 1.20.1 {@code Style.FORMATTING_CODEC}: the style codec (colour, the format flags, insertion, font). 1.21.1's style codec also carries
     * click and hover events; a style without them reads and writes the same fields.
     */
    public static com.mojang.serialization.Codec<net.minecraft.network.chat.Style> styleFormattingCodec() {
        return net.minecraft.network.chat.Style.Serializer.CODEC;
    }

    /** 1.20.1 {@code EntitySelector.predicate}: every condition of the selector that needs no command source, as one predicate (1.21.1 keeps the list). */
    public static java.util.function.Predicate<net.minecraft.world.entity.Entity> selectorPredicate(
            net.minecraft.commands.arguments.selector.EntitySelector selector) {
        return net.minecraft.Util.allOf(selector.contextFreePredicates);
    }

    /** 1.20.1 {@code MinecraftServer.getAverageTickTime()}: milliseconds per tick (1.21.1 keeps nanoseconds). */
    public static float averageTickTime(net.minecraft.server.MinecraftServer server) {
        return server.getAverageTickTimeNanos() / 1_000_000.0F;
    }

    /** 1.20.1 {@code CrashReport.getSaveFile()} answered a {@code File}; 1.21.1 a {@code Path}. */
    @Nullable
    public static java.io.File crashSaveFile(net.minecraft.CrashReport report) {
        java.nio.file.Path path = report.getSaveFile();
        return path == null ? null : path.toFile();
    }

    /** 1.20.1 {@code CrashReport.saveToFile(File)}: written as a crash report (1.21.1 asks for the report type). */
    public static boolean crashSaveToFile(net.minecraft.CrashReport report, java.io.File file) {
        return report.saveToFile(file.toPath(), net.minecraft.ReportType.CRASH);
    }

    /**
     * A mod's {@code super.tickLeash()} (1.20.1 {@code Mob}/{@code PathfinderMob.tickLeash}: restore a saved lead, drop it when either end died, then
     * the distance behaviour): 1.21.1's leash tick, which does the same through the mob's {@code Leashable} methods.
     */
    public static void superTickLeash(net.minecraft.world.entity.Mob mob) {
        LegacyLeash.tick(mob);
    }

    /** 1.20.1's {@code Mob.leashHolder} field, read as it was (no lookup of a holder that is only known by id yet). */
    @Nullable
    public static net.minecraft.world.entity.Entity leashHolder(net.minecraft.world.entity.Mob mob) {
        net.minecraft.world.entity.Leashable.LeashData data = mob.getLeashData();
        return data == null ? null : data.leashHolder;
    }

    /**
     * 1.20.1's {@code Mob.leashInfoTag}: the saved lead not yet tied again ({@code {UUID}} of the holder or {@code {X,Y,Z}} of the fence knot), null when
     * there is none. 1.21.1 keeps it as the leash data's delayed info.
     */
    @Nullable
    public static net.minecraft.nbt.CompoundTag leashInfoTag(net.minecraft.world.entity.Mob mob) {
        net.minecraft.world.entity.Leashable.LeashData data = mob.getLeashData();
        if (data == null || data.delayedLeashInfo == null) return null;
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        data.delayedLeashInfo.ifLeft(uuid -> tag.putUUID("UUID", uuid)).ifRight(pos -> {
            tag.putInt("X", pos.getX());
            tag.putInt("Y", pos.getY());
            tag.putInt("Z", pos.getZ());
        });
        return tag;
    }

    /**
     * 1.20.1's {@code Mob.restoreLeashFromSave()} (1.21.1: private in {@code Leashable}): tie the saved lead to its holder or fence knot once it is
     * loaded; after 100 ticks without it the lead drops as an item.
     */
    public static void restoreLeashFromSave(net.minecraft.world.entity.Mob mob) {
        net.minecraft.world.entity.Leashable.LeashData data = mob.getLeashData();
        if (data == null || data.delayedLeashInfo == null || !(mob.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        java.util.Optional<java.util.UUID> uuid = data.delayedLeashInfo.left();
        java.util.Optional<net.minecraft.core.BlockPos> pos = data.delayedLeashInfo.right();
        if (uuid.isPresent()) {
            net.minecraft.world.entity.Entity holder = level.getEntity(uuid.get());
            if (holder != null) {
                mob.setLeashedTo(holder, true);
                return;
            }
        } else if (pos.isPresent()) {
            mob.setLeashedTo(net.minecraft.world.entity.decoration.LeashFenceKnotEntity.getOrCreateKnot(level, pos.get()), true);
            return;
        }
        if (mob.tickCount > 100) {
            mob.spawnAtLocation(net.minecraft.world.item.Items.LEAD);
            mob.setLeashData(null);
        }
    }

    /** A call of 1.20.1's {@code Mob.onLeashDistance(float)}: the mob's own override, else nothing (1.20.1's was empty). */
    public static void onLeashDistance(net.minecraft.world.entity.Mob mob, float distance) {
        if (mob instanceof LegacyLeashDistance legacy) legacy.onLeashDistance(distance);
    }

    /**
     * {@code super.onLeashDistance(f)}: the pathfinder mob's was empty; what a horse's (stops eating) and a camel's (stands up) did, 1.21.1's
     * {@code handleLeashAtDistance} of those classes has done before the mod's method is called.
     */
    public static void superOnLeashDistance(net.minecraft.world.entity.Mob mob, float distance) {
    }

    /** Kept apart so the dedicated server never loads the client classes. */
    private static final class Client {
        @Nullable
        static AdvancementTree tree() {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            return connection == null ? null : connection.getAdvancements().getTree();
        }
    }

    /**
     * 1.20.1's {@code ServerPlayer.fudgeSpawnLocation(level)} (moves the player to a spot near the world spawn; gone in 1.21.1): what 1.21.1's
     * player constructor does for the same purpose, a move to the spawn spot {@code adjustSpawnLocation} picks.
     */
    public static void fudgeSpawnLocation(net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        if (player instanceof SpawnFudge f) f.fudgeSpawnLocation(level); // through the put-back method, where mods hook it
        else moveToSpawn(player, level);
    }

    /** What the layer's mixin gives {@code ServerPlayer}: the put-back method. */
    public interface SpawnFudge {
        void fudgeSpawnLocation(net.minecraft.server.level.ServerLevel level);
    }

    private static void moveToSpawn(net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        player.moveTo(player.adjustSpawnLocation(level, level.getSharedSpawnPos()).getBottomCenter(), 0.0F, 0.0F);
    }

    /** Whether a trim pattern of 1.20.1 is a decal: the flag came later, and every pattern was drawn without it. */
    public static boolean noDecal(net.minecraft.network.chat.Component description) {
        return false;
    }

    /** What {@code PlayerList.placeNewPlayer(connection, player)} needs since 1.20.2: a player who just joined, by their profile. */
    public static net.minecraft.server.network.CommonListenerCookie joinCookie(net.minecraft.server.level.ServerPlayer player) {
        return net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
    }
}
