package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2 drew a head worn by a mob with the skull renderer, not with the item's model. */
class WornSkull1122Test {
    abstract static class Mob extends EntityLivingBase {
        ItemStack head;

        Mob() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
            return slot == EntityEquipmentSlot.HEAD ? head : ItemStack.EMPTY;
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public boolean isChild() {
            return false;
        }
    }

    static class Body extends Mob {}

    static class Skulls extends TileEntitySkullRenderer {
        final List<Integer> types = new ArrayList<>();
        final List<org.joml.Matrix4f> at = new ArrayList<>();

        @Override
        public void renderSkull(float x, float y, float z, EnumFacing facing, float rotation, int type, GameProfile profile, int destroyStage, float ticks) {
            types.add(type);
            at.add(new org.joml.Matrix4f(RenderContext.pose().last().pose()));
        }
    }

    static class Villager extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager {
        boolean child;

        Villager() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
            return new ItemStack(Items.SKULL, 1, 2);
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public boolean isChild() {
            return child;
        }
    }

    private static TileEntitySkullRenderer before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        before = TileEntitySkullRenderer.instance;
    }

    @AfterEach
    void close() {
        TileEntitySkullRenderer.instance = before;
        RenderContext.resetState();
        if (RenderContext.pose() != null) RenderContext.end();
    }

    /** A child's head is drawn lower and smaller, a villager child's is not: its model does that itself. */
    @Test
    void aVillagerChildsHeadStaysWhereItsModelHasIt() throws ReflectiveOperationException {
        Skulls skulls = new Skulls();
        TileEntitySkullRenderer.instance = skulls;
        Villager villager = Allocated.of(Villager.class);
        for (boolean child : new boolean[] {false, true}) {
            villager.child = child;
            RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
            new LayerCustomHead(new ModelRenderer(new ModelBase() {})).doRenderLayer(villager, 0, 0, 0, 0, 0, 0, 0.0625F);
            RenderContext.end();
        }
        assertEquals(skulls.at.get(0), skulls.at.get(1));
    }

    @Test
    void anItemOnAVillagersHeadIsHigher() {
        List<Float> y = new ArrayList<>();
        for (boolean villager : new boolean[] {false, true}) {
            RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
            LayerCustomHead.mcc$placeItem(villager);
            y.add(RenderContext.pose().last().pose().m31());
            RenderContext.end();
        }
        assertEquals(-0.25F, y.get(0), 1.0E-6F);
        assertEquals(-0.25F - 0.625F * 0.1875F, y.get(1), 1.0E-6F, "up, where y points down");
    }

    /** The one profile asked for is filled when the answer arrives, and then kept in the stack. */
    @Test
    void aHeadKnownByNameGetsItsSkin() {
        ItemStack stack = new ItemStack(Items.SKULL, 1, 3);
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setString("SkullOwner", "Somebody");
        stack.setTagCompound(tag);
        GameProfile owner = LayerCustomHead.mcc$owner(stack);
        org.junit.jupiter.api.Assertions.assertSame(owner, LayerCustomHead.mcc$owner(stack));
        owner.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", "a skin"));
        LayerCustomHead.mcc$owner(stack);
        org.junit.jupiter.api.Assertions.assertTrue(stack.getTagCompound().hasKey("SkullOwner", 10));
        assertEquals(1, LayerCustomHead.mcc$owner(stack).getProperties().get("textures").size());
    }

    @Test
    void aWornHeadIsDrawnAsASkull() throws ReflectiveOperationException {
        Skulls skulls = new Skulls();
        TileEntitySkullRenderer.instance = skulls;
        Mob mob = Allocated.of(Body.class);
        mob.head = new ItemStack(Items.SKULL, 1, 2);
        RenderContext.beginWorld(new PoseStack(), type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            new LayerCustomHead(new ModelRenderer(new ModelBase() {})).doRenderLayer(mob, 0, 0, 0, 0, 0, 0, 0.0625F);
        } catch (LinkageError drawnAsAnItem) {
            // the item renderer needs a running game: the skull renderer was not asked
        }
        assertEquals(List.of(2), skulls.types, "the zombie head, by the skull renderer");
    }
}
