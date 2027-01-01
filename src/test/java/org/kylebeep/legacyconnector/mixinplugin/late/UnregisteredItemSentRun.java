package org.kylebeep.legacyconnector.mixinplugin.late;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundAwardStatsPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.core.NonNullList;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** {@link UnregisteredItemSentMixinTest}'s process. Arguments: the file for the lines, whose the item is ({@code old} or {@code present}). */
public final class UnregisteredItemSentRun {
    private static Item never;

    private UnregisteredItemSentRun() {}

    public static void main(String[] args) {
        try {
            GameForTests.living();
            syncAsInAGame();
            OpenItemRegistry open = OpenItemRegistry.open();
            never = new Item(new Item.Properties());
            open.restore();
            if (args[1].equals("old")) {
                var field = LegacyCallers.class.getDeclaredField("BUILT_BY");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                var builtBy = (Map<Object, String>) field.get(null);
                builtBy.put(never, "1.16.5");
            }
            List<String> lines = new ArrayList<>();
            for (var place : places().entrySet()) {
                String found;
                try {
                    found = place.getValue().get();
                } catch (RuntimeException e) { // here the game closes the connection, or stops
                    e.printStackTrace();
                    found = "refused";
                }
                lines.add(place.getKey() + ": " + found);
            }
            Files.write(Path.of(args[0]), lines);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(3);
        }
        System.exit(0);
    }

    /** NeoForge marks the registries whose numbers are sent while a game starts. */
    private static void syncAsInAGame() throws ReflectiveOperationException {
        var synced = Class.forName("net.neoforged.neoforge.registries.NeoForgeRegistriesSetup").getDeclaredField("VANILLA_SYNC_REGISTRIES");
        synced.setAccessible(true);
        var setSync = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredMethod("setSync", boolean.class);
        setSync.setAccessible(true);
        for (Object registry : (java.util.Set<?>) synced.get(null)) setSync.invoke(registry, true);
    }

    private static Map<String, java.util.function.Supplier<String>> places() {
        Map<String, java.util.function.Supplier<String>> out = new LinkedHashMap<>();
        out.put("an apple", () -> name(sent(ItemStack.STREAM_CODEC, good())) + " in " + sent(ClientboundCooldownPacket.STREAM_CODEC, new ClientboundCooldownPacket(Items.APPLE, 20)).duration());
        out.put("asked", () -> {
            var apples = net.minecraft.advancements.critereon.ItemPredicate.Builder.item().of(Items.APPLE).build();
            var fuel = net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS;
            var holders = java.util.Set.of(never.builtInRegistryHolder(), Items.APPLE.builtInRegistryHolder());
            return "an apple " + apples.test(good()) + ", this " + apples.test(bad()) + ", fuel " + never.builtInRegistryHolder().getData(fuel)
                    + ", in a set " + holders.contains(never.builtInRegistryHolder()) + " " + holders.contains(Items.STICK.builtInRegistryHolder());
        });
        out.put("window", () -> {
            var held = NonNullList.of(ItemStack.EMPTY, good(), bad(), good());
            var read = sent(ClientboundContainerSetContentPacket.STREAM_CODEC, new ClientboundContainerSetContentPacket(1, 2, held, bad()));
            return names(read.getItems()) + "; carried " + name(read.getCarriedItem()) + "; the server's own " + (held.get(1).is(never) && held.get(1).getCount() == 2 ? "stays" : "is gone");
        });
        out.put("where an item must be", () -> name(sent(ItemStack.STREAM_CODEC, bad())));
        out.put("shulker box", () -> {
            ItemStack box = new ItemStack(Items.SHULKER_BOX);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(good(), bad(), good())));
            var read = sent(ItemStack.OPTIONAL_STREAM_CODEC, box).get(DataComponents.CONTAINER);
            return java.util.stream.IntStream.range(0, read.getSlots()).mapToObj(i -> name(read.getStackInSlot(i))).collect(Collectors.joining(", "));
        });
        out.put("bundle", () -> {
            ItemStack bundle = new ItemStack(Items.BUNDLE);
            bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(bad(), good())));
            return names(sent(ItemStack.OPTIONAL_STREAM_CODEC, bundle).get(DataComponents.BUNDLE_CONTENTS).itemCopyStream().toList());
        });
        out.put("crossbow", () -> {
            ItemStack crossbow = new ItemStack(Items.CROSSBOW);
            crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(List.of(bad(), good())));
            return names(sent(ItemStack.OPTIONAL_STREAM_CODEC, crossbow).get(DataComponents.CHARGED_PROJECTILES).getItems());
        });
        out.put("cooldown", () -> {
            var read = sent(ClientboundCooldownPacket.STREAM_CODEC, new ClientboundCooldownPacket(never, 20));
            return read.item() + " " + read.duration();
        });
        out.put("statistics", () -> {
            var stats = new Object2IntOpenHashMap<Stat<?>>();
            stats.put(Stats.ITEM_USED.get(never), 3);
            stats.put(Stats.ITEM_USED.get(Items.APPLE), 4);
            var read = sent(ClientboundAwardStatsPacket.STREAM_CODEC, new ClientboundAwardStatsPacket(stats)).stats();
            return "air " + read.getInt(Stats.ITEM_USED.get(Items.AIR)) + ", apple " + read.getInt(Stats.ITEM_USED.get(Items.APPLE));
        });
        out.put("trade", () -> {
            var read = sent(MerchantOffer.STREAM_CODEC, new MerchantOffer(new ItemCost(never, 2), Optional.empty(), bad(), 7, 1, 0.0F));
            return "costs " + name(read.getBaseCostA()) + ", gives " + name(read.getResult()) + ", " + read.getMaxUses() + " times";
        });
        out.put("message", () -> {
            Component said = Component.literal("by a sword").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(bad()))));
            Component read = sent(ComponentSerialization.TRUSTED_STREAM_CODEC, said);
            return read.getString() + ", shows " + name(read.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack());
        });
        return out;
    }

    /** Written and read as between server and player; what is left over would make the player's game refuse the packet. */
    private static <T> T sent(StreamCodec<? super RegistryFriendlyByteBuf, T> codec, T value) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), MigrateContext.registries());
        codec.encode(buffer, value);
        T read = codec.decode(buffer);
        if (buffer.isReadable()) throw new AssertionError(buffer.readableBytes() + " bytes left over");
        return read;
    }

    private static ItemStack bad() {
        return new ItemStack(never, 2);
    }

    private static ItemStack good() {
        return new ItemStack(Items.APPLE, 5);
    }

    private static String names(List<ItemStack> stacks) {
        return stacks.stream().map(UnregisteredItemSentRun::name).collect(Collectors.joining(", "));
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "none" : stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
