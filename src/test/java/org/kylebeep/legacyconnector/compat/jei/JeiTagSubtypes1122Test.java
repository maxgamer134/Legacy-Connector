package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Items JEI tells apart by their whole tag: equal tags are the same subtype, in whatever order their keys were written (an energy cell had no recipe, #311). */
class JeiTagSubtypes1122Test {
    private static ItemStack cell(int level, String... order) {
        var tag = new NBTTagCompound();
        for (String key : order) {
            if (key.equals("SideCache")) tag.setByteArray(key, new byte[] {2, 1, 1, 1, 1, 1});
            else tag.setByte(key, (byte) (key.equals("Level") ? level : 0));
        }
        var stack = new ItemStack(Items.STICK);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void theOrderOfTheKeysDoesNotMatter() {
        GameForTests.boot();
        var listed = cell(0, "Facing", "SideCache", "RSControl", "Energy", "Level", "Send", "Recv");
        var made = cell(0, "Energy", "Facing", "Level", "RSControl", "Recv", "Send", "SideCache");
        assertNotEquals(listed.getTagCompound().toString(), made.getTagCompound().toString(), "these two keys share a bucket of the map");
        assertEquals(Jei1122Host.Subtypes.tagText(listed), Jei1122Host.Subtypes.tagText(made));
        assertNotEquals(Jei1122Host.Subtypes.tagText(listed), Jei1122Host.Subtypes.tagText(cell(1, "Level", "Energy")));
        assertEquals(ISubtypeInterpreter.NONE, Jei1122Host.Subtypes.tagText(new ItemStack(Items.STICK)));
    }

    /** A compass that points to a lodestone, as the viewer hands it over. */
    private static net.minecraft.world.item.ItemStack placed() {
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS);
        stack.set(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER, new net.minecraft.world.item.component.LodestoneTracker(java.util.Optional.of(
                net.minecraft.core.GlobalPos.of(net.minecraft.world.level.Level.NETHER, new net.minecraft.core.BlockPos(1, 2, 3))), true));
        return stack;
    }

    private static void noSubtypeOfItsOwn(java.util.function.Consumer<Jei1122Host.Subtypes> register) {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var subtypes = new Jei1122Host.Subtypes();
        register.accept(subtypes);
        var plain = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS);
        assertEquals(subtypes.infoOf(plain), subtypes.infoOf(placed()));
        var tagged = net.minecraft.world.item.component.CustomData.of(cell(1, "Level").getTagCompound().mcc$modern());
        var both = placed();
        plain.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, tagged);
        both.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, tagged);
        assertEquals(subtypes.infoOf(plain), subtypes.infoOf(both));
        assertNotEquals(subtypes.infoOf(placed()), subtypes.infoOf(both), "the mod's own data still does");
        var asked = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(both);
        String before = asked.getTagCompound().toString();
        subtypes.getSubtypeInfo(asked);
        assertEquals(before, asked.getTagCompound().toString(), "the stack that was asked about keeps its parts");
    }

    @Test
    void partsOfTodayMakeNoSubtype() {
        noSubtypeOfItsOwn(s -> s.useNbtForSubtypes(Items.COMPASS));
    }

    @Test
    void norForAnInterpreterOfTheMod() {
        noSubtypeOfItsOwn(s -> s.registerSubtypeInterpreter(Items.COMPASS, stack -> stack.hasTagCompound() ? stack.getTagCompound().toString() : ""));
    }
}
