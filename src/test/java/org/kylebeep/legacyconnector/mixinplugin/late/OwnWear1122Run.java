package org.kylebeep.legacyconnector.mixinplugin.late;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import testmod1122.OwnWear1122;

/**
 * Hits with the tools of {@link OwnWear1122} through the game's {@code ItemStack.hurtAndBreak}, 300 times at most, and prints for each the hits it took, how
 * often the game was told that it broke, what is left of the stack and its damage. In a JVM of its own, with the {@code ItemStack} the class path has first.
 */
public final class OwnWear1122Run {
    private OwnWear1122Run() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        var registry = OpenItemRegistry.open();
        // the enchantments of a stack are looked up in the level of the client, when there is no server
        try (var game = new RunningGame()) {
            wear("plain", item(new OwnWear1122.Tool()));
            wear("stopping", item(new OwnWear1122.Stopping()));
            var empty = new OwnWear1122.Powered();
            wear("empty", item(empty));
            System.out.println("empty asked=" + empty.asked);
            var charged = new OwnWear1122.Powered();
            charged.energy = 40;
            wear("charged", item(charged));
            System.out.println("charged energy=" + charged.energy);
            wear("tagged", item(new OwnWear1122.Tagged()));
            wear("perStackPlain", item(new OwnWear1122.PerStack()));
            wear("perStackStopping", item(new OwnWear1122.PerStackStopping()));
            wear("perStackWearing", item(new OwnWear1122.PerStackWearing()));
            wear("block", block(new OwnWear1122.StoppingBlock(new Block(Material.ROCK))));
            wear("perStackBlock", block(new OwnWear1122.PerStackBlock(new Block(Material.ROCK))));
            var unbreakable = new ItemStack(Holder.direct(item(new OwnWear1122.PerStack())));
            unbreakable.set(net.minecraft.core.component.DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(true));
            unbreakable.hurtAndBreak(500, null, null, broken -> {});
            System.out.println("unbreakable left=" + unbreakable.getCount() + " damage=" + unbreakable.getDamageValue());
            // one hit far past the maximum
            for (Item tool : new Item[] {new OwnWear1122.Tool(), new OwnWear1122.Stopping(), new OwnWear1122.Tagged()}) {
                var stack = new ItemStack(Holder.direct(item(tool)));
                stack.hurtAndBreak(Integer.MAX_VALUE, null, null, broken -> {});
                System.out.println("huge " + tool.getClass().getSimpleName() + " left=" + stack.getCount());
            }
            byLegacyCode();
            StackNumbers1122.print();
            StoredWear1122.print();
        } finally {
            registry.restore();
        }
    }

    /** {@code damageItem} of the legacy stack, as a mod calls it: held by a mob, and not. */
    private static void byLegacyCode() throws Exception {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withDrops(Blocks.STONE, net.minecraft.world.item.Items.STICK);
        for (boolean held : new boolean[] {true, false}) {
            String how = held ? "held " : "stored ";
            var one = new Hits(level, item(new OwnWear1122.PerStack()), 1, 0, held);
            int hits = 0;
            while (hits < 300 && !one.stack.isEmpty()) {
                hits++;
                one.hit(1);
            }
            System.out.println(how + "perStack hits=" + hits + " told=" + one.told[0]);
            var five = new Hits(level, item(new OwnWear1122.PerStack()), 5, 0, held);
            for (int i = 0; i < 101; i++) five.hit(1);
            System.out.println(how + "five " + five);
            System.out.println(how + "past " + new Hits(level, item(new OwnWear1122.PerStack()), 1, 0, held).hit(99).hit(2));
            System.out.println(how + "repaired " + new Hits(level, item(new OwnWear1122.Tool()), 1, 0, held).hit(50).hit(-20));
            // the tag keeps what the hit left: 1.12.2 cleared only the stack's own number
            System.out.println(how + "tagged " + new Hits(level, item(new OwnWear1122.Tagged()), 2, 0, held).hit(500));
            var paying = new OwnWear1122.Paying();
            new Hits(level, item(paying), 1, 0, held).hit(5000);
            System.out.println(how + "paid=" + paying.paid);
            paying.paid = 0;
            new Hits(level, item(paying), 1, 0, held).hit(Integer.MAX_VALUE);
            System.out.println(how + "paid all=" + paying.paid);
            // a hit that breaks the tool whatever the enchantment spares: about 3900 points of a million
            System.out.println(how + "level 255 " + new Hits(level, item(new OwnWear1122.Tool()), 1, 255, held).hit(1_000_000));
            share(how + "share", paying, () -> paying.paid, level, 3, 20_000, held);
            share(how + "share of all", paying, () -> paying.paid, level, 3, Integer.MAX_VALUE, held);
            // damage the stack has already: the sum is past what an int holds
            System.out.println(how + "wrapped " + new Hits(level, item(new OwnWear1122.Tool()), 1, 0, held).hit(50).hit(Integer.MAX_VALUE));
        }
        var armor = new OwnWear1122.PayingArmor();
        share("stored armor share", armor, () -> armor.paid, level, 3, 20_000, false);
        // an item of the game in a mod's hands
        System.out.println("game's " + new Hits(level, net.minecraft.world.item.Items.DIAMOND_PICKAXE, 1, 3, true).hit(Integer.MAX_VALUE));
    }

    /** Prints the share of a hit, in tenths, that an item with that much unbreaking pays for. */
    private static void share(String name, Item legacy, java.util.function.LongSupplier paid, net.minecraft.world.level.Level level, int unbreaking, int amount, boolean held) throws Exception {
        long before = paid.getAsLong();
        new Hits(level, item(legacy), 1, unbreaking, held).hit(amount);
        System.out.println(name + "=" + Math.round(20.0 * (paid.getAsLong() - before) / amount) + "/20");
    }

    private static final class Stand extends net.minecraft.world.entity.decoration.ArmorStand implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;
        private final int[] told;

        Stand(net.minecraft.world.level.Level level, int[] told) {
            super(net.minecraft.world.entity.EntityType.ARMOR_STAND, level);
            this.told = told;
        }

        @Override
        public void onEquippedItemBroken(net.minecraft.world.item.Item item, net.minecraft.world.entity.EquipmentSlot slot) {
            told[0]++;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    /** A stack that a mod damages through its live legacy view. */
    private static final class Hits {
        final int[] told = {0};
        final ItemStack stack;
        private final legacyconnector.v1_12_2.net.minecraft.item.ItemStack view;
        private final legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase by;

        Hits(net.minecraft.world.level.Level level, net.minecraft.world.item.Item item, int count, int unbreaking, boolean held) {
            stack = new ItemStack(Holder.direct(item), count);
            if (unbreaking > 0) stack.enchant(unbreaking(), unbreaking);
            var stand = new Stand(level, told);
            if (held) stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
            if (held != (stand.getMainHandItem() == stack)) throw new IllegalStateException("not in its hand");
            by = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityArmorStand(stand) {};
            view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack);
            if (view.mcc$backing() != stack) throw new IllegalStateException("no live view");
        }

        Hits hit(int amount) {
            view.damageItem(amount, by);
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
            return this;
        }

        @Override
        public String toString() {
            return "left=" + stack.getCount() + " damage=" + (stack.isEmpty() ? "-" : stack.getDamageValue());
        }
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

    /** As registering it makes it. */
    private static Legacy1122Item item(Item legacy) {
        return new Legacy1122Item(legacy, 0, org.kylebeep.legacyconnector.v1_12_2.bridge.Registered1122.properties(legacy));
    }

    private static Legacy1122BlockItem block(legacyconnector.v1_12_2.net.minecraft.item.ItemBlock legacy) {
        return new Legacy1122BlockItem(legacy, Blocks.STONE, org.kylebeep.legacyconnector.v1_12_2.bridge.Registered1122.properties(legacy));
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
        System.out.println(name + " hits=" + hits + " broken=" + broken[0] + " left=" + stack.getCount() + " damage=" + (stack.isEmpty() ? "-" : stack.getDamageValue()));
    }
}
