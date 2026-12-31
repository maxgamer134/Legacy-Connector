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
        return SpawnerEntities1710.entity(type, TagParser.parseTag(data));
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
        assertEquals("minecraft:skeleton", out.getString("id"));
        assertEquals("minecraft:bow", out.getList("HandItems", Tag.TAG_COMPOUND).getCompound(0).getString("id"));
        assertEquals(4, out.getList("ArmorItems", Tag.TAG_COMPOUND).size());
        assertEquals("minecraft:iron_helmet", out.getList("ArmorItems", Tag.TAG_COMPOUND).getCompound(3).getString("id"));
        assertEquals("\"Guard\"", out.getString("CustomName"));
        assertFalse(out.contains("Equipment"));
        out = entity(EntityType.SKELETON, "{SkeletonType:1b,HealF:5.5f,DropChances:[1f,.2f,.3f,.4f,.5f],Attributes:[{Name:\"generic.maxHealth\",Base:60d},{Name:\"mod.own\",Base:1d}]}");
        assertEquals("minecraft:wither_skeleton", out.getString("id"));
        assertEquals(5.5F, out.getFloat("Health"));
        assertEquals("[1.0f,0.085f]", out.get("HandDropChances").toString());
        assertEquals("[0.2f,0.3f,0.4f,0.5f]", out.get("ArmorDropChances").toString());
        assertEquals(TagParser.parseTag("{a:[{id:\"minecraft:generic.max_health\",base:60d}]}").get("a"), out.get("attributes"));
        assertEquals("minecraft:donkey", entity(EntityType.HORSE, "{Type:1}").getString("id"));
        assertEquals("{id:\"minecraft:pig\"}", SpawnerEntities1710.entity(EntityType.PIG, null).toString());
    }

    /** SharedMonsterAttributes read the base and the modifiers of each attribute. */
    @Test
    void anAttributeKeepsItsModifiers() throws Exception {
        var id = new java.util.UUID(5, 6);
        CompoundTag attribute = entity(EntityType.ZOMBIE, "{Attributes:[{Name:\"generic.maxHealth\",Base:40d,Modifiers:["
                + "{Name:\"Boss\",Amount:0.5d,Operation:2,UUIDMost:5L,UUIDLeast:6L},{Name:\"Broken\",Amount:1d,Operation:7,UUIDMost:1L,UUIDLeast:1L}]}]}")
                .getList("attributes", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals(40, attribute.getDouble("base"));
        assertEquals(1, attribute.getList("modifiers", Tag.TAG_COMPOUND).size());
        var read = net.minecraft.world.entity.ai.attributes.AttributeModifier.load(attribute.getList("modifiers", Tag.TAG_COMPOUND).getCompound(0));
        assertEquals(new net.minecraft.world.entity.ai.attributes.AttributeModifier(legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier.mcc$id(id),
                0.5, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), read);
    }

    private static String mob(SpawnerBlockEntity block) {
        return block.getSpawner().save(new CompoundTag()).getCompound("SpawnData").getCompound("entity").getString("id");
    }

    /** getEntityNameToSpawn: the entry goes before the name, and the name counts again once the entry is taken away. */
    @Test
    void theEntryGoesBeforeTheName() {
        SpawnerBlockEntity block = new SpawnerBlockEntity(BlockPos.ZERO, Blocks.SPAWNER.defaultBlockState());
        MobSpawnerBaseLogic logic = new MobSpawnerBaseLogic(block);
        logic.setRandomEntity(logic.new WeightedRandomMinecart(armed(), "Skeleton"));
        logic.setEntityName("Zombie");
        assertEquals("Skeleton", logic.getEntityNameToSpawn());
        assertEquals("minecraft:skeleton", mob(block));
        logic.setRandomEntity(null);
        assertEquals("Zombie", logic.getEntityNameToSpawn());
        assertEquals("minecraft:zombie", mob(block));
        logic.setEntityName("Spider");
        assertEquals("minecraft:spider", mob(block));
    }

    @Test
    void theGamesSpawnerIsGivenTheWholeMob() {
        SpawnerBlockEntity block = new SpawnerBlockEntity(BlockPos.ZERO, Blocks.SPAWNER.defaultBlockState());
        MobSpawnerBaseLogic logic = new MobSpawnerBaseLogic(block);
        logic.setEntityName("Skeleton");
        logic.setRandomEntity(logic.new WeightedRandomMinecart(armed(), "Skeleton"));
        CompoundTag spawned = block.getSpawner().save(new CompoundTag()).getCompound("SpawnData").getCompound("entity");
        assertEquals("minecraft:skeleton", spawned.getString("id"));
        assertEquals("minecraft:bow", spawned.getList("HandItems", Tag.TAG_COMPOUND).getCompound(0).getString("id"));

        NBTTagCompound saved = new NBTTagCompound();
        logic.writeToNBT(saved);
        SpawnerBlockEntity other = new SpawnerBlockEntity(BlockPos.ZERO, Blocks.SPAWNER.defaultBlockState());
        new MobSpawnerBaseLogic(other).readFromNBT(saved);
        CompoundTag again = other.getSpawner().save(new CompoundTag());
        assertEquals(spawned, again.getCompound("SpawnData").getCompound("entity"));
        assertEquals(spawned, again.getList("SpawnPotentials", Tag.TAG_COMPOUND).getCompound(0).getCompound("data").getCompound("entity"));
    }
}
