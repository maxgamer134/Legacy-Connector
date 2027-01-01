package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartContainer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.vehicle.MinecartChest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.OldStackTags;

/** The stacks of the game's own entities, when a mod saves one into a tag and loads it, or loads one from a tag its version wrote. */
class OldStacks1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindTradeRule();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Viewed extends MinecartChest implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Viewed(net.minecraft.world.level.Level level) {
            super(EntityType.CHEST_MINECART, level);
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

    /** What the layer shows a mod for the game's chest cart. */
    private static final class Cart extends EntityMinecartContainer {
        final MinecartChest chest;

        Cart(MinecartChest chest) {
            super(chest);
            this.chest = chest;
        }

        @Override
        public int getSizeInventory() {
            return 27;
        }

        @Override
        public int getMinecartType() {
            return 1;
        }

        static Cart make() throws ReflectiveOperationException {
            return new Cart(new Viewed(BlocksLevel.of(Map.of())));
        }
    }

    private static net.minecraft.world.item.ItemStack modernSword(int damage) {
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        sword.setDamageValue(damage);
        return sword;
    }

    private static void isFull(Cart cart) {
        var sword = cart.chest.getItem(0);
        assertSame(net.minecraft.world.item.Items.IRON_SWORD, sword.getItem());
        assertEquals(7, sword.getDamageValue());
        var diamonds = cart.chest.getItem(26);
        assertSame(net.minecraft.world.item.Items.DIAMOND, diamonds.getItem());
        assertEquals(33, diamonds.getCount());
        assertEquals("mine", diamonds.get(DataComponents.CUSTOM_NAME) == null ? null : diamonds.get(DataComponents.CUSTOM_NAME).getString());
        int stacks = 0;
        for (int i = 0; i < 27; i++) if (!cart.chest.getItem(i).isEmpty()) stacks++;
        assertEquals(2, stacks);
    }

    /** A mod that carries a cart away (a crane, a jar, a dimension of its own) writes it into a tag and makes it again from there. */
    @Test
    void aChestCartKeepsItsContents() throws Exception {
        var cart = Cart.make();
        cart.chest.setItem(0, modernSword(7));
        var diamonds = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 33);
        diamonds.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("mine"));
        cart.chest.setItem(26, diamonds);
        var tag = new NBTTagCompound();
        cart.writeToNBT(tag);
        isFull(cart);
        assertEquals(2, tag.getTagList("Items", 10).tagCount());
        var entry = tag.getTagList("Items", 10).getCompoundTagAt(1);
        assertEquals(26, entry.getByte("Slot"));
        ItemStack read = ItemStack.loadItemStackFromNBT(entry);
        assertSame(Items.diamond, read.getItem(), "a mod reads the entry itself");
        assertEquals(33, ItemStack.mcc$get$stackSize(read));
        var back = Cart.make();
        back.readFromNBT(tag);
        isFull(back);
    }

    private static NBTTagCompound old(ItemStack stack, int slot) {
        var tag = stack.writeToNBT(new NBTTagCompound());
        assertTrue(tag.hasKey("Count") && tag.hasKey("Damage"), "the shape of the old version: " + tag);
        if (slot >= 0) tag.setByte("Slot", (byte) slot);
        return tag;
    }

    private static NBTTagList list(NBTTagCompound... entries) {
        var list = new NBTTagList();
        for (var entry : entries) list.appendTag(entry);
        return list;
    }

    @Test
    void aCartFromATagOfTheOldVersion() throws Exception {
        var diamonds = new ItemStack(Items.diamond, 33);
        diamonds.setStackDisplayName("mine");
        var tag = new NBTTagCompound();
        tag.setTag("Items", list(old(new ItemStack(Items.iron_sword, 1, 7), 0), old(diamonds, 26)));
        var back = Cart.make();
        back.readFromNBT(tag);
        isFull(back);
        assertTrue(tag.getTagList("Items", 10).getCompoundTagAt(0).hasKey("Count"), "the mod's tag is not changed");
    }

    private static final class Framed extends net.minecraft.world.entity.decoration.ItemFrame implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Framed(net.minecraft.world.level.Level level) {
            super(level, net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH);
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

    private static Framed frame() throws ReflectiveOperationException {
        return new Framed(BlocksLevel.of(Map.of()));
    }

    /** 1.7.10 counted quarters, the present game eighths, both under "ItemRotation". */
    @Test
    void aTurnedFrameKeepsItsQuarter() throws Exception {
        for (int quarter = 0; quarter < 4; quarter++) {
            var frame = frame();
            frame.setItem(modernSword(7), false);
            frame.setRotation(quarter * 2);
            var tag = new NBTTagCompound();
            new EntityItemFrame(frame).writeToNBT(tag);
            assertEquals(quarter, tag.getByte("ItemRotation"), "what a mod reads");
            var back = frame();
            new EntityItemFrame(back).readFromNBT(tag);
            assertEquals(quarter * 2, back.getRotation());
            assertEquals(7, back.getItem().getDamageValue());
            tag.setByte("ItemRotation", (byte) ((quarter + 1) % 4));
            new EntityItemFrame(back).readFromNBT(tag);
            assertEquals((quarter + 1) % 4 * 2, back.getRotation(), "a mod turned it in the tag");
            frame.setRotation(quarter * 2 + 1);
            tag = new NBTTagCompound();
            new EntityItemFrame(frame).writeToNBT(tag);
            assertEquals(quarter, tag.getByte("ItemRotation"));
            new EntityItemFrame(back).readFromNBT(tag);
            assertEquals(quarter * 2 + 1, back.getRotation(), "between two quarters");
            tag.removeTag("LegacyConnectorTurn");
            new EntityItemFrame(back).readFromNBT(tag);
            assertEquals(quarter * 2, back.getRotation(), "a tag written by 0.6.3, which has the quarter alone");

            var old = new NBTTagCompound();
            old.setTag("Item", old(new ItemStack(Items.iron_sword, 1, 7), -1));
            old.setByte("ItemRotation", (byte) quarter);
            var made = frame();
            new EntityItemFrame(made).readFromNBT(old);
            assertEquals(quarter * 2, made.getRotation(), "from a tag of the old version");
            assertEquals(7, made.getItem().getDamageValue());
        }
    }

    /** 1.7.10 saved the bottle under "Potion", before that its number under "potionValue". */
    @Test
    void aThrownPotionKeepsItsKind() {
        var tag = new NBTTagCompound();
        new EntityPotion((legacyconnector.v1_7_10.net.minecraft.world.World) null, 0, 0, 0, 16388).writeEntityToNBT(tag);
        assertEquals(16388, tag.getCompoundTag("Potion").getShort("Damage"));
        var back = new EntityPotion(null);
        back.readEntityFromNBT(tag);
        assertEquals(16388, back.getPotionDamage());
        tag = new NBTTagCompound();
        tag.setInteger("potionValue", 16385);
        back = new EntityPotion(null);
        back.readEntityFromNBT(tag);
        assertEquals(16385, back.getPotionDamage());
    }

    private static CompoundTag present(net.minecraft.world.entity.Entity entity, NBTTagCompound tag) {
        return OldStackTags.present(entity, tag.mcc$modern(), old -> ItemStack.mcc$toModern(ItemStack.loadItemStackFromNBT(new NBTTagCompound(old))), old -> org.kylebeep.legacyconnector.v1_7_10.bridge.MerchantBridge.offers(new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList(new NBTTagCompound(old))));
    }

    private static net.minecraft.world.item.ItemStack stack(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        return net.minecraft.world.item.ItemStack.parseOptional(entity.registryAccess(), tag);
    }

    /** The old versions counted the saddle and the armour as the first two slots of a horse. */
    @Test
    void aDonkeyKeepsItsChestAndAHorseItsGear() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var tag = new NBTTagCompound();
        tag.setBoolean("ChestedHorse", true);
        tag.setBoolean("Tame", true);
        tag.setTag("Items", list(old(new ItemStack(Items.iron_sword, 1, 7), 2), old(new ItemStack(Items.diamond, 33), 16)));
        tag.setTag("SaddleItem", old(new ItemStack(Items.saddle), -1));
        var donkey = new Donkey(EntityType.DONKEY, level);
        donkey.readAdditionalSaveData(present(donkey, tag));
        var saved = new CompoundTag();
        donkey.addAdditionalSaveData(saved);
        var items = saved.getList("Items", 10);
        assertEquals(2, items.size());
        assertEquals(0, items.getCompound(0).getByte("Slot"));
        assertEquals(7, stack(donkey, items.getCompound(0)).getDamageValue());
        assertEquals(14, items.getCompound(1).getByte("Slot"));
        assertEquals(33, stack(donkey, items.getCompound(1)).getCount());
        assertTrue(donkey.isSaddled());

        tag = new NBTTagCompound();
        tag.setBoolean("Tame", true);
        tag.setTag("ArmorItem", old(new ItemStack(Items.diamond_horse_armor), -1));
        var horse = new Horse(EntityType.HORSE, level);
        var now = present(horse, tag);
        assertSame(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR, stack(horse, now.getCompound("body_armor_item")).getItem());
        assertEquals(2F, now.getFloat("body_armor_drop_chance"));
    }

    @Test
    void aVillagerKeepsItsTrades() throws Exception {
        var villager = new Villager(EntityType.VILLAGER, BlocksLevel.of(Map.of()).withWorldData());
        var recipe = new NBTTagCompound();
        recipe.setTag("buy", old(new ItemStack(Items.emerald, 5), -1));
        recipe.setTag("sell", old(new ItemStack(Items.iron_sword, 1, 7), -1));
        recipe.setInteger("uses", 2);
        recipe.setInteger("maxUses", 9);
        var offers = new NBTTagCompound();
        offers.setTag("Recipes", list(recipe));
        var tag = new NBTTagCompound();
        tag.setTag("Offers", offers);
        var read = net.minecraft.world.item.trading.MerchantOffers.CODEC.parse(villager.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                present(villager, tag).get("Offers")).getOrThrow();
        assertEquals(1, read.size());
        assertEquals(5, read.get(0).getCostA().getCount());
        var price = read.get(0).getItemCostA();
        var named = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 5);
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("x"));
        assertTrue(org.kylebeep.legacyconnector.core.OldTradeCosts.takes(price, named, false), "still 1.7.10's rule: any emerald");
        assertEquals(7, read.get(0).getResult().getDamageValue());
        assertEquals(2, read.get(0).getUses());
        assertEquals(9, read.get(0).getMaxUses());
    }

    @Test
    void whatIsNotOldIsLeftAlone() throws Exception {
        var cart = Cart.make();
        var tag = new CompoundTag();
        tag.putString("other", "x");
        assertSame(tag, present(cart.chest, new NBTTagCompound(tag)));
        var frame = new NBTTagCompound();
        frame.setTag("Item", old(new ItemStack(Items.iron_sword, 1, 7), -1));
        frame.setInteger("ItemRotation", 3);
        var now = present(cart.chest, frame);
        assertEquals(7, stack(cart.chest, now.getCompound("Item")).getDamageValue());
        assertEquals(3, now.getInt("ItemRotation"));
        assertSame(now, present(cart.chest, new NBTTagCompound(now)), "converted once");
    }
}
