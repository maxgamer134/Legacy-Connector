package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.7.10's share tag: an item whose getShareTag answers false (and that is not damageable) sends its stacks without their tag, so the
 * components holding what the tag held are left out of the sent patch; damage and removals stay.
 */
class ShareTags1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    static class Plain extends Item {}

    static class Secret extends Item {
        @Override
        public boolean getShareTag() {
            return false;
        }
    }

    /** 1.7.10 sent the tag of a damageable item whatever getShareTag said. */
    static class SecretTool extends Secret {
        SecretTool() {
            setMaxDamage(100);
        }
    }

    static class Broken extends Item {
        @Override
        public boolean getShareTag() {
            throw new IllegalStateException("boom");
        }
    }

    @Test
    void onlyAnItemThatRefusesAndIsNotDamageableHidesItsTag() {
        assertFalse(ShareTags1710.hidesTag(new Plain()));
        assertTrue(ShareTags1710.hidesTag(new Secret()));
        assertFalse(ShareTags1710.hidesTag(new SecretTool()));
        assertFalse(ShareTags1710.hidesTag(new Broken()), "a failing getShareTag sends the stack whole");
        assertFalse(ShareTags1710.hidesTag(null));
    }

    /** Mods' own packets (Packet.writeItemStack, PacketBuffer) follow the same rule. */
    @Test
    void aModsOwnPacketLeavesTheHiddenTagOut() throws ReflectiveOperationException {
        assertEquals("someone", ShareTags1710.sentTag(stack(new Plain())).getString("owner"));
        assertNull(ShareTags1710.sentTag(stack(new Secret())));
    }

    /** A stack of an item that is not registered (the constructor would ask for its modern item). */
    static class Loose extends legacyconnector.v1_7_10.net.minecraft.item.ItemStack {
        Item item;

        Loose() {
            super((Item) null);
        }

        @Override
        public Item getItem() {
            return item;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound getTagCompound() {
            var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            tag.setString("owner", "someone");
            return tag;
        }
    }

    private static Loose stack(Item item) throws ReflectiveOperationException {
        Loose stack = org.kylebeep.legacyconnector.Allocated.of(Loose.class);
        stack.item = item;
        return stack;
    }

    @Test
    void theTagComponentsAreLeftOutAndTheRestStays() {
        CompoundTag tag = new CompoundTag();
        tag.putString("owner", "someone");
        DataComponentPatch patch = DataComponentPatch.builder()
                .set(DataComponents.CUSTOM_DATA, CustomData.of(tag))
                .set(DataComponents.CUSTOM_NAME, Component.literal("Named"))
                .set(DataComponents.REPAIR_COST, 3)
                .set(DataComponents.DAMAGE, 7)
                .remove(DataComponents.LORE)
                .build();
        DataComponentPatch sent = ShareTags1710.withoutTag(patch);
        assertNull(sent.getPatch(DataComponents.CUSTOM_DATA));
        assertNull(sent.getPatch(DataComponents.CUSTOM_NAME));
        assertNull(sent.getPatch(DataComponents.REPAIR_COST));
        assertEquals(java.util.Optional.of(7), sent.getPatch(DataComponents.DAMAGE));
        assertEquals(java.util.Optional.empty(), sent.getPatch(DataComponents.LORE), "a removal is kept");
        assertEquals(2, sent.size());
    }

    @Test
    void aPatchWithoutTagComponentsIsSentAsIs() {
        DataComponentPatch patch = DataComponentPatch.builder().set(DataComponents.DAMAGE, 2).build();
        assertSame(patch, ShareTags1710.withoutTag(patch));
    }
}
