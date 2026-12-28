package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mob's own writeEntityToNBT and readEntityFromNBT, called by a mod with a tag of its own. */
class OwnSave1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Viewed extends Pig implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Viewed(net.minecraft.world.level.Level level) {
            super(EntityType.PIG, level);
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

    private static final class Mob extends EntityCreature {
        final Pig pig;

        Mob(Pig pig) {
            super(pig);
            this.pig = pig;
        }

        static Mob make() throws ReflectiveOperationException {
            return new Mob(new Viewed(BlocksLevel.of(Map.of())));
        }
    }

    /** The name is plain text for the old mods and JSON in the present game's save. */
    @Test
    void aNameStaysAsItWas() throws Exception {
        for (String name : new String[] {"Bob", "Bob the 2nd", "\u00a7cRed", "[Guard]", "\"Q\""}) {
            var mob = Mob.make();
            mob.setCustomNameTag(name);
            var tag = new NBTTagCompound();
            mob.writeToNBT(tag);
            assertEquals(name, tag.getString("CustomName"), "what a mod reads");
            var back = Mob.make();
            back.readFromNBT(tag);
            assertEquals(name, back.getCustomNameTag());
            var own = Mob.make();
            own.readEntityFromNBT(tag);
            assertEquals(name, own.getCustomNameTag(), "read by the mod itself");
            // a mod's own mob: its host reads the save and hands it on
            var save = new CompoundTag();
            mob.pig.saveWithoutId(save);
            var hosted = Mob.make();
            hosted.pig.load(save);
            hosted.mcc$readEntityFromNBT(new NBTTagCompound(save));
            assertEquals(name, hosted.getCustomNameTag(), "a mod's own mob");
        }
    }

    /** A mod that writes another name into the tag means it; one that saves again into the same tag gets the name of then. */
    @Test
    void aNameAModChangesInTheTagCounts() throws Exception {
        var mob = Mob.make();
        mob.pig.setCustomName(net.minecraft.network.chat.Component.literal("Old Guard").withStyle(net.minecraft.ChatFormatting.RED));
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        assertEquals("Old Guard", tag.getString("CustomName"));
        tag.setString("CustomName", "New Guard");
        var back = Mob.make();
        back.readFromNBT(tag);
        assertEquals(net.minecraft.network.chat.Component.literal("New Guard"), back.pig.getCustomName());
        mob.pig.setCustomName(null);
        mob.writeToNBT(tag);
        var third = Mob.make();
        third.readFromNBT(tag);
        assertNull(third.pig.getCustomName());
    }

    /** Mods read a mob's health, equipment and effects from the tag of writeToNBT where 1.7.10 had them. */
    @Test
    void theTagHasTheOldKeysToo() throws Exception {
        var mob = full();
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        assertEquals(25F, tag.getFloat("HealF"));
        assertEquals(25, tag.getShort("Health"));
        assertEquals(5, tag.getTagList("DropChances", 5).tagCount());
        assertEquals(5, tag.getTagList("Equipment", 10).tagCount());
        assertSame(Items.iron_sword, ItemStack.loadItemStackFromNBT(tag.getTagList("Equipment", 10).getCompoundTagAt(0)).getItem());
        assertEquals(1, tag.getTagList("ActiveEffects", 10).tagCount());
        assertTrue(tag.getTagList("Attributes", 10).tagCount() > 0);
        assertTrue(tag.hasKey("CustomName", 8), "empty for none");
        var back = Mob.make();
        back.readFromNBT(tag);
        same(back);
        assertNull(back.pig.getCustomName());
    }

    /** The old form of a stack has no place for all the present one holds: untouched, the present one is read. */
    @Test
    void anOldKeyCountsOnlyWhenAModChangedIt() throws Exception {
        var mob = full();
        var rare = net.minecraft.core.component.DataComponents.RARITY;
        mob.pig.getMainHandItem().set(rare, net.minecraft.world.item.Rarity.EPIC);
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        var loaded = Mob.make();
        loaded.readFromNBT(tag);
        assertEquals(net.minecraft.world.item.Rarity.EPIC, loaded.pig.getMainHandItem().get(rare));
        var own = Mob.make();
        own.readEntityFromNBT(tag);
        assertEquals(net.minecraft.world.item.Rarity.EPIC, own.pig.getMainHandItem().get(rare), "read by the mod itself");

        tag.setFloat("HealF", 7);
        tag.setString("CustomName", "[Guard]");
        new ItemStack(Items.diamond).writeToNBT(tag.getTagList("Equipment", 10).getCompoundTagAt(0));
        var changed = Mob.make();
        changed.readFromNBT(tag);
        assertEquals(7F, changed.pig.getHealth());
        assertEquals("[Guard]", changed.getCustomNameTag());
        assertSame(net.minecraft.world.item.Items.DIAMOND, changed.pig.getMainHandItem().getItem());

        mob.pig.setHealth(3);
        mob.writeToNBT(tag);
        assertEquals(3F, tag.getFloat("HealF"), "the same tag used again");
        var again = Mob.make();
        again.readFromNBT(tag);
        assertEquals(3F, again.pig.getHealth());
        assertNull(again.pig.getCustomName());
    }

    private interface Change {
        void on(NBTTagCompound tag);
    }

    private interface Look {
        void at(Mob mob, String how) throws Exception;
    }

    /** Both ways a mod reads the tag back. */
    private static void after(Mob from, Change change, Look look) throws Exception {
        for (boolean own : new boolean[] {false, true}) {
            var tag = new NBTTagCompound();
            from.writeToNBT(tag);
            change.on(tag);
            assertTrue(org.kylebeep.legacyconnector.core.OldKeys.changed(tag.mcc$modern()));
            var back = Mob.make();
            if (own) back.readEntityFromNBT(tag);
            else back.readFromNBT(tag);
            look.at(back, own ? "readEntityFromNBT" : "readFromNBT");
        }
    }

    /** 1.7.10 read its own keys only, so what a mod takes out of them is gone. */
    @Test
    void whatAModTakesAwayIsGone() throws Exception {
        after(full(), tag -> tag.removeTag("Equipment"), (mob, how) -> assertTrue(mob.pig.getMainHandItem().isEmpty(), how));
        after(full(), tag -> tag.removeTag("ActiveEffects"), (mob, how) -> assertTrue(mob.pig.getActiveEffectsMap().isEmpty(), how));
        after(full(), tag -> tag.removeTag("Attributes"),
                (mob, how) -> assertEquals(Mob.make().pig.getAttribute(Attributes.MAX_HEALTH).getBaseValue(), mob.pig.getAttribute(Attributes.MAX_HEALTH).getBaseValue(), how));
        var two = full();
        two.pig.getActiveEffectsMap().put(MobEffects.SPEED, new MobEffectInstance(MobEffects.SPEED, 200, 0));
        after(two, tag -> {
            var list = tag.getTagList("ActiveEffects", 10);
            var left = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
            left.appendTag(list.getCompoundTagAt(0));
            tag.setTag("ActiveEffects", left);
        }, (mob, how) -> assertEquals(1, mob.pig.getActiveEffectsMap().size(), how));
        var led = full();
        org.kylebeep.legacyconnector.core.SavedLiving.leash(led.pig, null, new BlockPos(1, 2, 3));
        after(led, tag -> {
            assertTrue(tag.getBoolean("Leashed"));
            tag.setBoolean("Leashed", false);
        }, (mob, how) -> assertNull(mob.pig.getLeashData(), how));
    }

    /** A mob that is there already keeps what the tag does not name, as EntityLiving.readEntityFromNBT asked hasKey first. */
    @Test
    void aMobThatIsThereKeepsWhatTheTagDoesNotName() throws Exception {
        for (boolean own : new boolean[] {false, true}) {
            var tag = new NBTTagCompound();
            full().writeToNBT(tag);
            tag.removeTag("Equipment");
            tag.removeTag("DropChances");
            var there = Mob.make();
            there.setCurrentItemOrArmor(0, new ItemStack(Items.diamond));
            there.setCurrentItemOrArmor(4, new ItemStack(Items.iron_helmet));
            there.setEquipmentDropChance(0, 2F);
            there.setEquipmentDropChance(4, 1F);
            if (own) there.readEntityFromNBT(tag);
            else there.readFromNBT(tag);
            assertSame(Items.diamond, there.getEquipmentInSlot(0).getItem());
            assertSame(Items.iron_helmet, there.getEquipmentInSlot(4).getItem());
            assertEquals(2F, there.pig.handDropChances[0]);
            assertEquals(1F, there.pig.armorDropChances[3]);
        }
    }

    /** An effect 1.7.10 has no number for is not in its list: no mod can have taken it away. */
    @Test
    void anEffectTheOldListCannotNameStays() throws Exception {
        for (boolean first : new boolean[] {true, false}) {
            var mob = full();
            mob.pig.getActiveEffectsMap().clear();
            if (first) mob.pig.getActiveEffectsMap().put(MobEffects.SLOW_FALLING, new MobEffectInstance(MobEffects.SLOW_FALLING, 500, 0));
            mob.pig.getActiveEffectsMap().put(MobEffects.POISON, new MobEffectInstance(MobEffects.POISON, 300, 1));
            mob.pig.getActiveEffectsMap().put(MobEffects.SPEED, new MobEffectInstance(MobEffects.SPEED, 200, 0));
            if (!first) mob.pig.getActiveEffectsMap().put(MobEffects.SLOW_FALLING, new MobEffectInstance(MobEffects.SLOW_FALLING, 500, 0));
            after(mob, tag -> {
                var list = tag.getTagList("ActiveEffects", 10);
                assertEquals(2, list.tagCount());
                var left = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
                for (int i = 0; i < 2; i++) if (list.getCompoundTagAt(i).getByte("Id") != legacyconnector.v1_7_10.net.minecraft.potion.Potion.poison.id) left.appendTag(list.getCompoundTagAt(i));
                assertEquals(1, left.tagCount());
                tag.setTag("ActiveEffects", left);
            }, (back, how) -> assertEquals(java.util.Set.of(MobEffects.SLOW_FALLING, MobEffects.SPEED), back.pig.getActiveEffectsMap().keySet(), how));
            after(mob, tag -> tag.removeTag("ActiveEffects"), (back, how) -> assertEquals(java.util.Set.of(MobEffects.SLOW_FALLING), back.pig.getActiveEffectsMap().keySet(), how));
        }
    }

    /** Nothing changed in the tag: the places are no change either. */
    @Test
    void anEffectTheOldListCannotNameIsNoChange() throws Exception {
        var mob = full();
        mob.pig.getActiveEffectsMap().put(MobEffects.SLOW_FALLING, new MobEffectInstance(MobEffects.SLOW_FALLING, 500, 0));
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        assertFalse(org.kylebeep.legacyconnector.core.OldKeys.changed(tag.mcc$modern()));
    }

    /** Effects given to a mob without any, more health than it could have, the time to its next attack. */
    @Test
    void whatAModAddsIsThere() throws Exception {
        var mob = full();
        mob.pig.getActiveEffectsMap().clear();
        var effects = new NBTTagCompound();
        full().writeToNBT(effects);
        after(mob, tag -> tag.setTag("ActiveEffects", effects.getTag("ActiveEffects")), (back, how) -> assertNotNull(back.pig.getEffect(MobEffects.POISON), how));
        after(full(), tag -> {
            var list = tag.getTagList("Attributes", 10);
            for (int i = 0; i < list.tagCount(); i++) if (list.getCompoundTagAt(i).getString("Name").equals("generic.maxHealth")) list.getCompoundTagAt(i).setDouble("Base", 80);
            tag.setFloat("HealF", 60);
        }, (back, how) -> assertEquals(60F, back.pig.getHealth(), how));
        after(full(), tag -> tag.setShort("AttackTime", (short) 13), (back, how) -> assertEquals(13, back.attackTime, how));
    }

    /** A mod that changes one slot leaves the others, and the off hand, as the present game saved them. */
    @Test
    void oneChangedSlotLeavesTheOthersAlone() throws Exception {
        var rare = net.minecraft.core.component.DataComponents.RARITY;
        var mob = full();
        var helmet = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET);
        helmet.set(rare, net.minecraft.world.item.Rarity.EPIC);
        mob.pig.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
        mob.pig.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
        after(mob, tag -> new ItemStack(Items.diamond).writeToNBT(tag.getTagList("Equipment", 10).getCompoundTagAt(0)), (back, how) -> {
            assertSame(net.minecraft.world.item.Items.DIAMOND, back.pig.getMainHandItem().getItem(), how);
            assertEquals(net.minecraft.world.item.Rarity.EPIC, back.pig.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).get(rare), how);
            if (how.equals("readFromNBT")) assertSame(net.minecraft.world.item.Items.SHIELD, back.pig.getOffhandItem().getItem(), how);
        });
    }

    private static Mob full() throws ReflectiveOperationException {
        var mob = Mob.make();
        mob.pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        mob.pig.setHealth(25);
        mob.pig.setPersistenceRequired();
        mob.pig.setCanPickUpLoot(true);
        mob.pig.getActiveEffectsMap().put(MobEffects.POISON, new MobEffectInstance(MobEffects.POISON, 300, 1));
        mob.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
        return mob;
    }

    private static void same(Mob back) {
        assertEquals(30, back.pig.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
        assertEquals(25, back.pig.getHealth());
        assertTrue(back.pig.persistenceRequired);
        assertTrue(back.pig.canPickUpLoot());
        var poison = back.pig.getEffect(MobEffects.POISON);
        assertNotNull(poison);
        assertEquals(300, poison.getDuration());
        assertEquals(1, poison.getAmplifier());
        assertSame(Items.iron_sword, back.getEquipmentInSlot(0).getItem());
    }

    /** A mod's mob may write an "Equipment" of its own: the present game's name stays a JSON text and must not gain quotes with every load. */
    @Test
    void theNameIsReadAsTheGameThatWroteItMeantIt() throws ReflectiveOperationException {
        var tag = new NBTTagCompound();
        tag.setString("CustomName", "\"Guard\"");
        tag.setInteger("Equipment", 3);
        tag.setInteger("HurtByTimestamp", 0);
        var mob = Mob.make();
        mob.readEntityFromNBT(tag);
        assertEquals("Guard", mob.getCustomNameTag());
        tag = new NBTTagCompound();
        tag.setString("CustomName", "[Guard]");
        tag.setFloat("HealF", 5);
        mob.readEntityFromNBT(tag);
        assertEquals("[Guard]", mob.getCustomNameTag());
    }

    @Test
    void aModsTagHoldsTheOldKeys() throws ReflectiveOperationException {
        var tag = new NBTTagCompound();
        full().writeEntityToNBT(tag);
        assertEquals(25, tag.getFloat("HealF"));
        assertTrue(tag.getBoolean("PersistenceRequired"));
        assertTrue(tag.getBoolean("CanPickUpLoot"));
        assertFalse(tag.getBoolean("Leashed"));
        assertEquals(1, tag.getTagList("ActiveEffects", 10).tagCount());
        var attributes = tag.getTagList("Attributes", 10);
        double health = 0;
        for (int i = 0; i < attributes.tagCount(); i++) {
            if (attributes.getCompoundTagAt(i).getString("Name").equals("generic.maxHealth")) health = attributes.getCompoundTagAt(i).getDouble("Base");
        }
        assertEquals(30, health);
        assertEquals(25, tag.getShort("Health"));
        assertEquals(5, tag.getTagList("Equipment", 10).tagCount());
        assertEquals(5, tag.getTagList("DropChances", 5).tagCount());
        var back = Mob.make();
        back.readEntityFromNBT(tag);
        same(back);
    }

    @Test
    void aTagOfThePresentGameIsReadToo() throws ReflectiveOperationException {
        var saved = new CompoundTag();
        full().pig.addAdditionalSaveData(saved);
        var back = Mob.make();
        back.readEntityFromNBT(new NBTTagCompound(saved));
        same(back);
    }

    @Test
    void theLayersOwnSaveHoldsNothingTwice() throws ReflectiveOperationException {
        var mob = full();
        var tag = new NBTTagCompound();
        mob.mcc$writeEntityToNBT(tag);
        assertEquals(new CompoundTag(), tag.mcc$modern());
        mob.mcc$readEntityFromNBT(tag);
        same(mob);
    }

    @Test
    void aLeadIsLookedForAgain() throws ReflectiveOperationException {
        var tag = new NBTTagCompound();
        Mob.make().writeEntityToNBT(tag);
        tag.setBoolean("Leashed", true);
        var leash = new NBTTagCompound();
        leash.setInteger("X", 4);
        leash.setInteger("Y", 70);
        leash.setInteger("Z", -9);
        tag.setTag("Leash", leash);
        var back = Mob.make();
        back.readEntityFromNBT(tag);
        var saved = new CompoundTag();
        back.pig.writeLeashData(saved, back.pig.getLeashData());
        assertEquals(net.minecraft.nbt.NbtUtils.writeBlockPos(new BlockPos(4, 70, -9)), saved.get("leash"));
        var id = new UUID(5, 6);
        leash = new NBTTagCompound();
        leash.setLong("UUIDMost", 5);
        leash.setLong("UUIDLeast", 6);
        tag.setTag("Leash", leash);
        back = Mob.make();
        back.readEntityFromNBT(tag);
        saved = new CompoundTag();
        back.pig.writeLeashData(saved, back.pig.getLeashData());
        assertEquals(id, org.kylebeep.legacyconnector.core.OldNbt.uuid(saved.getCompoundOrEmpty("leash"), "UUID"));
        tag.setBoolean("Leashed", false);
        back.readEntityFromNBT(tag);
        assertNull(back.pig.getLeashData());
    }

    /** A mod loads the whole mob from a tag 1.7.10 would have written: the present game knows none of these keys. */
    @Test
    void anOldTagGivesTheMobItsGear() throws Exception {
        var sword = new ItemStack(Items.iron_sword, 1, 7);
        var helmet = new ItemStack(Items.iron_helmet, 1, 9);
        var tag = new NBTTagCompound(net.minecraft.nbt.TagParser.parseCompoundFully(
                "{HealF:7.5f,Health:8s,CustomName:\"Old Guard\",DropChances:[1f,.2f,.3f,.4f,.5f],Leashed:1b,Leash:{X:4,Y:70,Z:-9}}"));
        var gear = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        gear.appendTag(sword.writeToNBT(new NBTTagCompound()));
        for (int i = 0; i < 3; i++) gear.appendTag(new NBTTagCompound());
        gear.appendTag(helmet.writeToNBT(new NBTTagCompound()));
        tag.setTag("Equipment", gear);
        var back = Mob.make();
        back.readFromNBT(tag);
        assertSame(Items.iron_sword, back.getEquipmentInSlot(0).getItem());
        assertEquals(7, back.getEquipmentInSlot(0).getItemDamage());
        assertNull(back.getEquipmentInSlot(1));
        assertEquals(9, back.getEquipmentInSlot(4).getItemDamage());
        assertEquals(7.5F, back.pig.getHealth());
        assertEquals("Old Guard", back.pig.getCustomName().getString());
        var saved = new CompoundTag();
        back.pig.addAdditionalSaveData(saved);
        assertEquals(1F, org.kylebeep.legacyconnector.core.OldNbt.list(saved, "HandDropChances", 5).getFloatOr(0, 0.0F));
        assertEquals("[0.2f,0.3f,0.4f,0.5f]", saved.get("ArmorDropChances").toString());
        assertEquals(net.minecraft.nbt.NbtUtils.writeBlockPos(new BlockPos(4, 70, -9)), saved.get("leash"));
    }

    @Test
    void theLayersOwnSaveComesBackAsItWas() throws ReflectiveOperationException {
        var mob = full();
        mob.pig.setCustomName(net.minecraft.network.chat.Component.literal("Old Guard").withStyle(net.minecraft.ChatFormatting.RED));
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        var back = Mob.make();
        back.readFromNBT(tag);
        same(back);
        assertEquals(mob.pig.getCustomName(), back.pig.getCustomName(), "with its colour");
    }

    /** The original fills its arrays; a mod's setters (a sound, a refusal) are not asked. */
    @Test
    void loadingDoesNotAskAModsSetters() throws Exception {
        var asked = new java.util.ArrayList<String>();
        class Picky extends EntityCreature {
            Picky() throws ReflectiveOperationException {
                super(new Viewed(BlocksLevel.of(Map.of())));
            }

            @Override
            public void setCurrentItemOrArmor(int slot, ItemStack stack) {
                asked.add("item " + slot);
            }

            @Override
            public void setEquipmentDropChance(int slot, float chance) {
                asked.add("chance " + slot);
            }
        }
        var tag = new NBTTagCompound();
        full().writeEntityToNBT(tag);
        var whole = new Picky();
        whole.readFromNBT(tag);
        assertSame(Items.iron_sword, whole.getEquipmentInSlot(0).getItem());
        var part = new Picky();
        part.readEntityFromNBT(tag);
        assertSame(Items.iron_sword, part.getEquipmentInSlot(0).getItem());
        var saved = new CompoundTag();
        full().pig.addAdditionalSaveData(saved);
        var present = new Picky();
        present.readEntityFromNBT(new NBTTagCompound(saved));
        assertSame(Items.iron_sword, present.getEquipmentInSlot(0).getItem());
        assertEquals(java.util.List.of(), asked);
    }

    /** A mod's class right under EntityLivingBase, which is what read HealF. */
    @Test
    void healthOfALivingEntityThatIsNoMob() throws Exception {
        class Living extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase {
            Living(Pig pig) {
                super(pig);
            }
        }
        var pig = new Viewed(BlocksLevel.of(Map.of()));
        new Living(pig).readFromNBT(new NBTTagCompound(net.minecraft.nbt.TagParser.parseCompoundFully("{HealF:7.5f,Health:8s}")));
        assertEquals(7.5F, pig.getHealth());
    }

    private static String named(String text) throws Exception {
        var tag = net.minecraft.nbt.TagParser.parseCompoundFully(text);
        var back = Mob.make();
        // in the game the present attributes are added to an old tag before anyone reads it
        if (tag.contains("Attributes")) tag = org.kylebeep.legacyconnector.v1_20_1.migrate.OldEntityTags.present(tag);
        back.readFromNBT(new NBTTagCompound(tag));
        return back.pig.getCustomName().getString();
    }

    @Test
    void anOldNameThatLooksLikeATextStays() throws Exception {
        String old = "HealF:10f,Attributes:[{Name:\"generic.maxHealth\",Base:20d}]";
        assertEquals("[Guard]", named("{CustomName:\"[Guard]\"," + old + "}"));
        assertEquals("[Guard]", named("{CustomName:\"[Guard]\"}"));
        assertEquals("\"Bob\"", named("{CustomName:'\"Bob\"'," + old + "}"));
        assertEquals("12", named("{CustomName:\"12\"}"));
        assertEquals("Boss", named("{CustomName:'{\"text\":\"Boss\"}'}"), "a command of the present game");
        assertEquals("Boss", named("{CustomName:'\"Boss\"'}"));
    }
}
