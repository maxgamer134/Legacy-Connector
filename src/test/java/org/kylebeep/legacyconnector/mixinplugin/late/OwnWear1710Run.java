package org.kylebeep.legacyconnector.mixinplugin.late;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import testmod1710.OwnWear1710;

/**
 * Hits with the tools of {@link OwnWear1710} through the game's {@code ItemStack.hurtAndBreak}, 300 times at most, and prints for each the hits it took, how
 * often the game was told that it broke, what is left of the stack and its damage. In a JVM of its own, with the {@code ItemStack} the class path has first.
 */
public final class OwnWear1710Run {
    private OwnWear1710Run() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var registry = OpenItemRegistry.open();
        // the enchantments of a stack are looked up in the level of the client, when there is no server
        try (var game = new RunningGame()) {
            wear("vanilla", net.minecraft.world.item.Items.WOODEN_SWORD);
            wear("plain", item(new OwnWear1710.Tool()));
            wear("stopping", item(new OwnWear1710.Stopping()));
            wear("modest", item(new OwnWear1710.Modest()));
            var empty = new OwnWear1710.Powered();
            wear("empty", item(empty));
            System.out.println("empty asked=" + empty.asked);
            var charged = new OwnWear1710.Powered();
            charged.energy = 40;
            wear("charged", item(charged));
            System.out.println("charged energy=" + charged.energy);
            wear("tagged", item(new OwnWear1710.Tagged()));
            wear("perStack", item(new OwnWear1710.PerStack()));
            wear("perStackKinds", item(new OwnWear1710.PerStackKinds()));
            wear("taggedKinds", item(new OwnWear1710.TaggedKinds()));
            wear("kinds", item(new OwnWear1710.Kinds()));
            var kinds = item(new OwnWear1710.Kinds());
            var turning = new ItemStack(Holder.direct(item(new OwnWear1710.Turning((Item) kinds.legacyItem()))));
            turning.hurtAndBreak(101, null, null, broken -> System.out.println("turning broke"));
            System.out.println("turning left=" + turning.getCount() + " turned=" + (turning.getItem() == kinds));
            wear("block", blockItem());
            // one hit far past the maximum, also on a tool that has some damage already
            for (Item tool : new Item[] {new OwnWear1710.Tool(), new OwnWear1710.Stopping(), new OwnWear1710.Tagged()}) {
                var stack = new ItemStack(Holder.direct(item(tool)));
                if (!(tool instanceof OwnWear1710.Tagged)) stack.setDamageValue(5);
                else stack.hurtAndBreak(5, null, null, broken -> {});
                stack.hurtAndBreak(tool.getClass() == OwnWear1710.Tool.class ? 5000 : Integer.MAX_VALUE, null, null, broken -> {});
                System.out.println("huge " + tool.getClass().getSimpleName() + " left=" + stack.getCount());
            }
            var two = new ItemStack(Holder.direct(item(new OwnWear1710.PerStack())), 2);
            two.hurtAndBreak(101, null, null, broken -> {});
            System.out.println("two left=" + two.getCount() + " damage="
                    + legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(two).getItemDamage());
            var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withDrops(Blocks.STONE, net.minecraft.world.item.Items.STICK);
            var unbreaking = unbreaking();
            // a hit that breaks the tool whatever the enchantment spares: about 3900 points of a million
            var spared = new ItemStack(Holder.direct(item(new OwnWear1710.Tool())));
            spared.enchant(unbreaking, 255);
            spared.hurtAndBreak(1_000_000, level, null, broken -> {});
            System.out.println("level 255 left=" + spared.getCount());
            var paying = new OwnWear1710.Paying();
            for (int amount : new int[] {5000, 20_000, Integer.MAX_VALUE}) {
                for (int points : new int[] {0, 3}) {
                    var stack = new ItemStack(Holder.direct(item(paying)));
                    if (points > 0) stack.enchant(unbreaking, points);
                    paying.paid = 0;
                    stack.hurtAndBreak(amount, level, null, broken -> {});
                    System.out.println("paid " + amount + " at " + points + "=" + (points == 0 ? paying.paid + "" : Math.round(20.0 * paying.paid / amount) + "/20"));
                }
            }
            var worn = new ItemStack(Holder.direct(item(new OwnWear1710.Tool())));
            worn.setDamageValue(50);
            worn.hurtAndBreak(Integer.MAX_VALUE, level, null, broken -> {});
            System.out.println("wrapped left=" + worn.getCount());
        } finally {
            registry.restore();
        }
    }

    private static net.minecraft.world.item.Item.Properties properties(int durability) {
        return new net.minecraft.world.item.Item.Properties().durability(durability);
    }

    /** Hosted as the layer registers it: with durability only where the item itself has a maximum and no subtypes. */
    private static LegacyItemAdapter item(Item legacy) {
        var host = new LegacyItemAdapter(legacy, 0, legacy.isDamageable() ? properties(legacy.getMaxDamage() + 1) : new net.minecraft.world.item.Item.Properties());
        legacy.mcc$variants.put(0, host);
        return host;
    }

    /** The game's unbreaking for tools: each point is spared with a chance of level / (level + 1). */
    private static Holder<net.minecraft.world.item.enchantment.Enchantment> unbreaking() {
        var registry = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        var definition = net.minecraft.world.item.enchantment.Enchantment.definition(net.minecraft.core.HolderSet.empty(), 1, 255,
                net.minecraft.world.item.enchantment.Enchantment.constantCost(1), net.minecraft.world.item.enchantment.Enchantment.constantCost(2), 1);
        var spares = new net.minecraft.world.item.enchantment.effects.RemoveBinomial(new net.minecraft.world.item.enchantment.LevelBasedValue.Fraction(
                net.minecraft.world.item.enchantment.LevelBasedValue.perLevel(1.0F), net.minecraft.world.item.enchantment.LevelBasedValue.perLevel(2.0F, 1.0F)));
        var effects = net.minecraft.core.component.DataComponentMap.builder().set(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.ITEM_DAMAGE,
                java.util.List.of(new net.minecraft.world.item.enchantment.ConditionalEffect<net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect>(spares, java.util.Optional.empty()))).build();
        return registry.register(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, new net.minecraft.world.item.enchantment.Enchantment(
                net.minecraft.network.chat.Component.literal("unbreaking"), definition, net.minecraft.core.HolderSet.empty(), effects), net.minecraft.core.RegistrationInfo.BUILT_IN);
    }

    private static LegacyBlockItemAdapter blockItem() {
        var block = (LegacyBlockAdapter) java.lang.reflect.Proxy.newProxyInstance(OwnWear1710Run.class.getClassLoader(), new Class<?>[] {LegacyBlockAdapter.class},
                (proxy, method, arguments) -> method.getName().equals("block") ? Blocks.STONE : null);
        var legacy = new OwnWear1710.StoppingBlock(new Block(Material.rock) {});
        var host = new LegacyBlockItemAdapter(block, legacy, 0, properties(101));
        legacy.mcc$variants.put(0, host);
        return host;
    }

    private static void wear(String name, net.minecraft.world.item.Item item) {
        var stack = new ItemStack(Holder.direct(item));
        int hits = 0;
        int[] broken = {0};
        while (hits < 300 && !stack.isEmpty()) {
            hits++;
            stack.hurtAndBreak(1, null, null, i -> {
                if (i == item) broken[0]++;
            });
        }
        var view = stack.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        System.out.println(name + " hits=" + hits + " broken=" + broken[0] + " left=" + stack.getCount() + " damage=" + (view == null ? "-" : view.getItemDamage()));
    }
}
