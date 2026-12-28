package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** What a 1.7.10 mod's spawner entry says of its mob (Roguelike Dungeons' armed skeletons, named mobs) reaches the game's spawner. */
class SpawnerEntities1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        TestComponents.bindLegacyMeta();
    }

    private static CompoundTag entity(EntityType<?> type, String data) throws Exception {
        return SpawnerEntities1710.entity(type, TagParser.parseCompoundFully(data));
    }

    private static NBTTagCompound armed() {
        NBTTagCompound data = new NBTTagCompound();
        NBTTagList equipment = new NBTTagList();
        equipment.appendTag(new ItemStack(Items.bow).writeToNBT(new NBTTagCompound()));
        for (int i = 0; i < 3; i++) equipment.appendTag(new NBTTagCompound());
        equipment.appendTag(new ItemStack(Items.iron_helmet).writeToNBT(new NBTTagCompound()));
        data.setTag("Equipment", equipment);
        data.setString("CustomName", "Guard");
        return data;
    }

    @Test
    void itemsNameHealthAndKindTakeTheirNewForm() throws Exception {
        CompoundTag out = SpawnerEntities1710.entity(EntityType.SKELETON, armed().mcc$modern());
        assertEquals("minecraft:skeleton", out.getStringOr("id", ""));
        assertEquals("minecraft:bow", org.kylebeep.legacyconnector.core.OldNbt.list(out, "HandItems", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("id", ""));
        assertEquals(4, org.kylebeep.legacyconnector.core.OldNbt.list(out, "ArmorItems", Tag.TAG_COMPOUND).size());
        assertEquals("minecraft:iron_helmet", org.kylebeep.legacyconnector.core.OldNbt.list(out, "ArmorItems", Tag.TAG_COMPOUND).getCompoundOrEmpty(3).getStringOr("id", ""));
        assertEquals("\"Guard\"", out.getStringOr("CustomName", ""));
        assertFalse(out.contains("Equipment"));
        out = entity(EntityType.SKELETON, "{SkeletonType:1b,HealF:5.5f,DropChances:[1f,.2f,.3f,.4f,.5f],Attributes:[{Name:\"generic.maxHealth\",Base:60d},{Name:\"mod.own\",Base:1d}]}");
        assertEquals("minecraft:wither_skeleton", out.getStringOr("id", ""));
        assertEquals(5.5F, out.getFloatOr("Health", 0.0F));
        assertEquals("[1.0f,0.085f]", out.get("HandDropChances").toString());
        assertEquals("[0.2f,0.3f,0.4f,0.5f]", out.get("ArmorDropChances").toString());
        assertEquals(TagParser.parseCompoundFully("{a:[{id:\"minecraft:generic.max_health\",base:60d}]}").get("a"), out.get("attributes"));
        assertEquals("minecraft:donkey", entity(EntityType.HORSE, "{Type:1}").getStringOr("id", ""));
        assertEquals("{id:\"minecraft:pig\"}", SpawnerEntities1710.entity(EntityType.PIG, null).toString());
    }

    /** SharedMonsterAttributes read the base and the modifiers of each attribute. */
    @Test
    void anAttributeKeepsItsModifiers() throws Exception {
        var id = new java.util.UUID(5, 6);
        CompoundTag attribute = org.kylebeep.legacyconnector.core.OldNbt.list(entity(EntityType.ZOMBIE, "{Attributes:[{Name:\"generic.maxHealth\",Base:40d,Modifiers:["
                + "{Name:\"Boss\",Amount:0.5d,Operation:2,UUIDMost:5L,UUIDLeast:6L},{Name:\"Broken\",Amount:1d,Operation:7,UUIDMost:1L,UUIDLeast:1L}]}]}"), "attributes", Tag.TAG_COMPOUND).getCompoundOrEmpty(0);
        assertEquals(40, attribute.getDoubleOr("base", 0.0));
        assertEquals(1, org.kylebeep.legacyconnector.core.OldNbt.list(attribute, "modifiers", Tag.TAG_COMPOUND).size());
        var read = net.minecraft.world.entity.ai.attributes.AttributeModifier.load(org.kylebeep.legacyconnector.core.OldNbt.list(attribute, "modifiers", Tag.TAG_COMPOUND).getCompoundOrEmpty(0));
        assertEquals(new net.minecraft.world.entity.ai.attributes.AttributeModifier(legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier.mcc$id(id),
                0.5, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), read);
    }

    @Test
    void theGamesSpawnerIsGivenTheWholeMob() {
        SpawnerBlockEntity block = new SpawnerBlockEntity(BlockPos.ZERO, Blocks.SPAWNER.defaultBlockState());
        MobSpawnerBaseLogic logic = new MobSpawnerBaseLogic(block);
        logic.setEntityName("Skeleton");
        logic.setRandomEntity(logic.new WeightedRandomMinecart(armed(), "Skeleton"));
        CompoundTag spawned = block.getSpawner().save(new CompoundTag()).getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity");
        assertEquals("minecraft:skeleton", spawned.getStringOr("id", ""));
        assertEquals("minecraft:bow", org.kylebeep.legacyconnector.core.OldNbt.list(spawned, "HandItems", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("id", ""));

        NBTTagCompound saved = new NBTTagCompound();
        logic.writeToNBT(saved);
        SpawnerBlockEntity other = new SpawnerBlockEntity(BlockPos.ZERO, Blocks.SPAWNER.defaultBlockState());
        new MobSpawnerBaseLogic(other).readFromNBT(saved);
        CompoundTag again = other.getSpawner().save(new CompoundTag());
        assertEquals(spawned, again.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity"));
        assertEquals(spawned, org.kylebeep.legacyconnector.core.OldNbt.list(again, "SpawnPotentials", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getCompoundOrEmpty("data").getCompoundOrEmpty("entity"));
    }
}
