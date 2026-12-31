package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** A legacy renderer's armour layer is all the armour its mob shows; over a modern renderer the game's own pieces are drawn already. */
class LegacyMobArmour1122Test {
    abstract static class Mob extends EntityLivingBase {
        ItemStack chest;

        Mob() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
            return slot == EntityEquipmentSlot.CHEST ? chest : ItemStack.EMPTY;
        }
    }

    static class Body extends Mob {}

    /** Records the pieces the layer goes on to draw (no model: it stops there). */
    static class Asked extends LayerBipedArmor {
        final List<EntityEquipmentSlot> slots = new ArrayList<>();

        Asked() {
            super(null);
        }

        @Override
        public ModelBiped getArmorModelHook(EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot, ModelBiped model) {
            slots.add(slot);
            return null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void nobodyElseDraws() {
        overModern(null);
    }

    /** By name, so that this class compiles against a layer without the field. */
    private static void overModern(EntityLivingBase wearer) {
        try {
            LayerArmorBase.class.getField("mcc$armoredByTheGame").set(null, wearer);
        } catch (NoSuchFieldException e) {
            // nothing to tell
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static List<EntityEquipmentSlot> drawn(Mob mob) {
        Asked layer = new Asked();
        layer.doRenderLayer(mob, 0, 0, 0, 0, 0, 0, 0.0625F);
        return layer.slots;
    }

    private static ItemStack netherite() {
        return Stacks1122.view(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
    }

    @Test
    void laterArmourShowsOnAMobALegacyRendererDraws() throws ReflectiveOperationException {
        Mob mob = Allocated.of(Body.class);
        mob.chest = netherite();
        assertEquals(List.of(EntityEquipmentSlot.CHEST), drawn(mob), "nothing else draws it");
    }

    @Test
    void theGamesArmourIsNotDrawnTwiceOverAModernRenderer() throws ReflectiveOperationException {
        Mob mob = Allocated.of(Body.class);
        mob.chest = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(List.of(EntityEquipmentSlot.CHEST), drawn(mob));
        overModern(mob);
        assertEquals(List.of(), drawn(mob), "the modern armour layer drew it");
    }

    /** A modern mod's piece without layers was drawn as the 1.12 material that stands in for its numbers: diamond. */
    @Test
    void armourWithoutLayersIsLeftOut() throws ReflectiveOperationException {
        var iron = net.minecraft.world.item.ArmorMaterials.IRON.value();
        var bare = new net.minecraft.world.item.ArmorMaterial(iron.defense(), iron.enchantmentValue(), iron.equipSound(), iron.repairIngredient(), List.of(), 0, 0);
        var worn = Allocated.of(net.minecraft.world.item.ArmorItem.class);
        Allocated.set(worn, net.minecraft.world.item.ArmorItem.class, "material", net.minecraft.core.Holder.direct(bare));
        ItemStack stack = netherite();
        Mob mob = Allocated.of(Body.class);
        mob.chest = stack;
        var piece = (org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.VanillaArmor) stack.getItem();
        Object before = piece.mcc$worn();
        Allocated.set(piece, org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.VanillaArmor.class, "worn", worn);
        try {
            assertEquals(List.of(), drawn(mob));
        } finally {
            Allocated.set(piece, org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.VanillaArmor.class, "worn", before);
        }
        assertEquals(List.of(EntityEquipmentSlot.CHEST), drawn(mob));
    }

    /** Both layers that run over a modern renderer say whose armour is drawn already, before the first layer, and take it back. */
    @Test
    void theLayersOverAModernRendererSaySo() throws java.io.IOException {
        for (Class<?> layer : List.of(LegacyMobLayer1122.class, LegacyPlayerLayer1122.class)) {
            var order = new ArrayList<String>();
            var node = new org.objectweb.asm.tree.ClassNode();
            try (var in = layer.getResourceAsStream(layer.getSimpleName() + ".class")) {
                new org.objectweb.asm.ClassReader(in).accept(node, 0);
            }
            for (var method : node.methods) {
                if (!method.name.equals("render")) continue;
                for (var insn : method.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC && f.name.equals("mcc$armoredByTheGame")) order.add("mark");
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode m && m.name.equals("doRenderLayer")) order.add("draw");
                }
            }
            assertEquals(List.of("mark", "draw", "mark"), order.stream().limit(3).toList(), layer.getSimpleName());
        }
    }

    @Test
    void laterArmourKeepsItsOwnTexture() {
        ItemStack stack = netherite();
        assertEquals("minecraft:textures/models/armor/netherite_layer_1.png",
                new Asked().getArmorResource(null, stack, EntityEquipmentSlot.CHEST, null).toString());
    }
}
