package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.common.ISpecialArmor;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import testmod1122.SpecialArmour1122.Plate;
import testmod1122.SpecialArmour1122.Wearer;

/** Forge 1.12.2 ended {@code applyArmor} with a loop that wore every {@code ItemArmor} down by a quarter of what the special pieces left (read from its bytecode). */
class SpecialArmorWear1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemArmor plain(EntityEquipmentSlot slot) {
        return new ItemArmor(ItemArmor.ArmorMaterial.IRON, 0, slot);
    }

    private static Wearer wearer(int armor) throws ReflectiveOperationException {
        var wearer = Allocated.of(Wearer.class);
        wearer.armor = armor;
        return wearer;
    }

    private static NonNullList<ItemStack> list(ItemStack... stacks) {
        NonNullList<ItemStack> list = NonNullList.withSize(stacks.length, ItemStack.EMPTY);
        for (int i = 0; i < stacks.length; i++) list.set(i, stacks[i]);
        return list;
    }

    /** A mod's own call, with all it wears: the plain pieces' points are in the wearer's armour value and count once. */
    @Test
    void aModsOwnCall() throws ReflectiveOperationException {
        var plate = new Plate(0.5, EntityEquipmentSlot.CHEST);
        ItemStack chest = new ItemStack(plate), head = new ItemStack(plain(EntityEquipmentSlot.HEAD));
        float left = ISpecialArmor.ArmorProperties.applyArmor(wearer(10), list(chest, head), DamageSource.CACTUS, 20);
        assertEquals(10, plate.paid, "its own share");
        assertEquals(2, chest.getItemDamage(), "a quarter of the 10 left");
        assertEquals(2, head.getItemDamage());
        assertEquals(8.0F, left, 1.0E-5F, "10 points: 5 of them hold against 10");
    }

    @Test
    void nothingWearsWithoutPointsOrWithNothingLeft() throws ReflectiveOperationException {
        for (double share : new double[] {0.5, 1}) {
            var chest = new ItemStack(new Plate(share, EntityEquipmentSlot.CHEST));
            ISpecialArmor.ArmorProperties.applyArmor(wearer(share == 1 ? 10 : 0), list(chest), DamageSource.CACTUS, 20);
            assertEquals(0, chest.getItemDamage(), "share " + share);
        }
        var chest = new ItemStack(new Plate(0, EntityEquipmentSlot.CHEST));
        ISpecialArmor.ArmorProperties.applyArmor(wearer(10), list(chest), DamageSource.CACTUS, 0.5);
        assertEquals(1, chest.getItemDamage(), "one at least");
        ISpecialArmor.ArmorProperties.applyArmor(wearer(10), list(chest), DamageSource.DROWN, 20);
        assertEquals(1, chest.getItemDamage(), "no armour counts against drowning");
    }

    /** Forge before 1.11 had no such loop. */
    @Test
    void sinceWhichVersion() throws ReflectiveOperationException {
        var asked = Arrays.stream(ISpecialArmor.ArmorProperties.class.getDeclaredMethods()).filter(m -> m.getName().equals("wearsAtTheEnd")).findFirst();
        assertTrue(asked.isPresent(), "the version of the piece's mod is asked");
        asked.get().setAccessible(true);
        for (String version : new String[] {"", "1.11", "1.11.2"}) assertEquals(true, asked.get().invoke(null, version), version);
        for (String version : new String[] {"1.8", "1.8.9", "1.9", "1.9.4", "1.10", "1.10.2"}) assertEquals(false, asked.get().invoke(null, version), version);
    }

    /** A player of the game who is nothing but what they wear. */
    private static class Real extends Player implements LegacyEntitySlots {
        private Map<EquipmentSlot, net.minecraft.world.item.ItemStack> worn;
        private Object view;
        private ServerLevel level;
        private int armor;

        private Real() {
            super(null, null, 0, null);
        }

        @Override public Level level() { return level; }
        @Override public net.minecraft.world.item.ItemStack getItemBySlot(EquipmentSlot slot) { return worn.getOrDefault(slot, net.minecraft.world.item.ItemStack.EMPTY); }
        @Override public int getArmorValue() { return armor; }
        @Override public double getAttributeValue(Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) { return 0; }
        @Override public boolean hasInfiniteMaterials() { return false; }
        @Override public void onEquippedItemBroken(net.minecraft.world.item.Item item, EquipmentSlot slot) {}
        @Override public boolean isDeadOrDying() { return false; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public Object legacyconnector$slot1710() { return null; }
        @Override public void legacyconnector$setSlot1710(Object value) {}
        @Override public Object legacyconnector$slot1122() { return view; }
        @Override public void legacyconnector$setSlot1122(Object value) {}
    }

    private static net.minecraft.world.item.ItemStack stack(Item legacy) {
        return new net.minecraft.world.item.ItemStack(Holder.direct(new Legacy1122Item(legacy, 0, Registered1122.properties(legacy))));
    }

    private static String hit(Item helmet, Item chestplate, int armor, float damage) throws ReflectiveOperationException {
        return hit(helmet, chestplate, armor, damage, 0);
    }

    /**
     * A hit of the game on someone hurt by {@code last} a moment ago: its event, what the cooldown and the armour step take, then the event after the damage.
     * @return what the helmet and the chestplate lost, and what is left of the hit
     */
    private static String hit(Item helmet, Item chestplate, int armor, float damage, float last) throws ReflectiveOperationException {
        var registry = OpenItemRegistry.open();
        try (var game = new RunningGame()) {
            var player = Allocated.of(Real.class);
            player.level = Allocated.of(ServerLevel.class);
            player.view = wearer(armor);
            player.armor = armor;
            player.worn = new EnumMap<>(EquipmentSlot.class);
            var head = stack(helmet);
            var chest = stack(chestplate);
            player.worn.put(EquipmentSlot.HEAD, head);
            player.worn.put(EquipmentSlot.CHEST, chest);
            var source = new net.minecraft.world.damagesource.DamageSource(Holder.direct(new DamageType("cactus", 0.0F)));
            var container = new DamageContainer(source, damage);
            var bus = net.neoforged.bus.api.BusBuilder.builder().build();
            ArmorBridge1122.register(bus);
            bus.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(player, container));
            container.setReduction(DamageContainer.Reduction.INVULNERABILITY, last);
            container.setReduction(DamageContainer.Reduction.ARMOR, 0);
            float left = container.getNewDamage();
            bus.post(new LivingDamageEvent.Post(player, container));
            return head.getDamageValue() + " " + chest.getDamageValue() + " " + left;
        } finally {
            registry.restore();
        }
    }

    @Test
    void aHitOfTheGame() throws ReflectiveOperationException {
        assertEquals("5 5 20.0", hit(plain(EntityEquipmentSlot.HEAD), plain(EntityEquipmentSlot.CHEST), 10, 20), "plain armour alone, as before");
        var plate = new Plate(0.5, EntityEquipmentSlot.CHEST);
        assertEquals("2 2 10.0", hit(plain(EntityEquipmentSlot.HEAD), plate, 10, 20), "half is taken: the armour value's share is left to the game");
        assertEquals(10, plate.paid);
        assertEquals("5 5 20.0", hit(plain(EntityEquipmentSlot.HEAD), plain(EntityEquipmentSlot.CHEST), 10, 20), "nothing stays behind");
    }

    @Test
    void aHitThatIsTakenWhole() throws ReflectiveOperationException {
        assertEquals("0 0", hit(plain(EntityEquipmentSlot.HEAD), new Plate(1, EntityEquipmentSlot.CHEST), 10, 20).substring(0, 3));
    }

    /** {@code damageEntity} had what a stronger hit adds to the one before; one that LivingHurtEvent or the cooldown ended wore nothing. */
    @Test
    void whatReachesTheArmour() throws ReflectiveOperationException {
        assertEquals("2 2 10.0", hit(plain(EntityEquipmentSlot.HEAD), plain(EntityEquipmentSlot.CHEST), 10, 30, 20));
        assertEquals("0 0 0.0", hit(plain(EntityEquipmentSlot.HEAD), plain(EntityEquipmentSlot.CHEST), 10, 20, 20));
        assertEquals("0 0 20.0", hit(plain(EntityEquipmentSlot.HEAD), plain(EntityEquipmentSlot.CHEST), 0, 20), "without points nothing wears");
    }
}
