package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.core.commands.ParsedLines;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Lines a local 1.7.10 mod runs (Chance Cubes' rewards), against the game's own commands. */
class OldCommands1710Test {
    private ParsedLines game;

    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:protection", "minecraft:sharpness").join();
        game = new ParsedLines(MigrateContext.registries());
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** {@code ~} of setblock is the sender's block ({@code getPlayerCoordinates}), which a mod's sender answers itself; tp goes by where the entity is. */
    @Test
    void whatTheLineCountsFrom() {
        var entity = new net.minecraft.world.phys.Vec3(10.7, 64.5, -3.2);
        var block = new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(20, 70, -9);
        for (String line : new String[] {"setblock ~ ~1 ~ stone", "testforblock ~ ~ ~ stone", "playsound random.pop @a", "spawnpoint", "setworldspawn"}) {
            assertEquals(new net.minecraft.world.phys.Vec3(20, 70, -9), OldCommands1710.place(line, entity, block, name -> null), line);
        }
        assertEquals(new net.minecraft.world.phys.Vec3(20.5, 70, -8.5), OldCommands1710.place("summon Pig", entity, block, name -> null));
        assertEquals(entity, OldCommands1710.place("tp ~ ~5 ~", entity, block, name -> null));
        assertEquals(entity, OldCommands1710.place("setblock ~ ~ ~ stone", entity, null, name -> null));
        assertEquals(new net.minecraft.world.phys.Vec3(20.5, 70, -8.5), OldCommands1710.place("say hi", null, block, name -> null));
    }

    /** CommandPlaySound takes getPlayerCoordinates of the player it names, with and without numbers behind it. */
    @Test
    void aSoundCountsFromTheOneWhoHearsIt() {
        var entity = new net.minecraft.world.phys.Vec3(10.7, 64.5, -3.2);
        var block = new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(20, 70, -9);
        java.util.function.Function<String, legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates> players =
                name -> name.equals("Other") ? new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(-300, 12, 5) : null;
        for (String line : new String[] {"playsound random.pop Other", "playsound random.pop Other ~ ~1 ~", "playsound  random.pop  Other 1 2 3"}) {
            assertEquals(new net.minecraft.world.phys.Vec3(-300, 12, 5), OldCommands1710.place(line, entity, block, players), line);
        }
        assertEquals(new net.minecraft.world.phys.Vec3(20, 70, -9), OldCommands1710.place("playsound random.pop Nobody ~ ~ ~", entity, block, players));
        assertEquals(new net.minecraft.world.phys.Vec3(20, 70, -9), OldCommands1710.place("setblock ~ ~ Other stone", entity, block, players));
    }

    /** The handler asked for the players once and put each one's name into the line. */
    @Test
    void aSelectorsPlayersAreFoundOnce() throws Exception {
        var one = named("One");
        var two = named("Two");
        int[] asked = new int[1];
        java.util.function.Function<String, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP[]> selector = token -> {
            asked[0]++;
            return token.equals("@r") ? new legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP[] {two}
                    : token.equals("@a") ? new legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP[] {one, two}
                    : token.equals("@p") ? new legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP[0] : null;
        };
        assertEquals(java.util.List.of("playsound random.pop Two ~ ~1 ~"), OldCommands1710.forEachHearer("playsound random.pop @r ~ ~1 ~", selector));
        assertEquals(1, asked[0]);
        assertEquals(java.util.List.of("playsound random.pop One", "playsound random.pop Two"), OldCommands1710.forEachHearer("playsound  random.pop  @a", selector));
        assertEquals(java.util.List.of(), OldCommands1710.forEachHearer("playsound random.pop @p", selector));
        assertNull(OldCommands1710.forEachHearer("playsound random.pop Two", selector));
        assertNull(OldCommands1710.forEachHearer("playsound random.pop @x", selector), "the command says itself what is wrong with it");
        assertNull(OldCommands1710.forEachHearer("playsound random.pop", selector));
    }

    private static legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP named(String name) throws Exception {
        return org.kylebeep.legacyconnector.Allocated.of(Named.class).as(name);
    }

    public static class Named extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP {
        private String name;

        private Named() {
            super((net.minecraft.server.level.ServerPlayer) null);
        }

        Named as(String name) {
            this.name = name;
            return this;
        }

        @Override
        public String getCommandSenderName() {
            return name;
        }
    }

    private String now(String old) {
        String line = OldCommands1710.translate(old);
        assertNull(game.error(line));
        return line;
    }

    private CompoundTag data(String old) throws Exception {
        String line = now(old);
        return TagParser.parseTag(line.substring(line.indexOf('{')));
    }

    @Test
    void anArmedZombie() throws Exception {
        CompoundTag zombie = data("/summon Zombie ~ ~ ~ {CustomName:\"Herobrine\",CustomNameVisible:1,IsVillager:0,Equipment:[{id:276,Count:1,tag:{ench:[{id:16,lvl:10}]}},"
                + "{id:313,Count:1,tag:{ench:[{id:0,lvl:10}]}},{},{},{}],DropChances:[0.0F,0.0F,0.0F,0.0F,0.0F],Attributes:[{Name:generic.maxHealth,Base:500}],HealF:500}");
        CompoundTag sword = zombie.getList("HandItems", 10).getCompound(0);
        assertEquals("minecraft:diamond_sword", sword.getString("id"));
        assertTrue(sword.getCompound("components").contains("minecraft:enchantments"), sword.toString());
        assertEquals("minecraft:diamond_boots", zombie.getList("ArmorItems", 10).getCompound(0).getString("id"));
        assertEquals(500, zombie.getFloat("Health"));
        assertEquals("minecraft:generic.max_health", zombie.getList("attributes", 10).getCompound(0).getString("id"));
    }

    @Test
    void whatWasRiddenIsTheEntityNow() throws Exception {
        String line = now("/summon Slime ~ ~ ~ {CustomName:\"SlimeMan\",CustomNameVisible:1,Size:1,Riding:{id:\"Slime\",Size:2,Riding:{id:\"LavaSlime\",Size:3}}}");
        assertTrue(line.startsWith("summon minecraft:magma_cube "), line);
        CompoundTag lowest = TagParser.parseTag(line.substring(line.indexOf('{')));
        assertEquals(3, lowest.getInt("Size"));
        CompoundTag middle = lowest.getList("Passengers", 10).getCompound(0);
        assertEquals("minecraft:slime", middle.getString("id"));
        assertEquals("\"SlimeMan\"", middle.getList("Passengers", 10).getCompound(0).getString("CustomName"));
        assertEquals(80, data("/summon PrimedTnt ~ ~ ~ {Fuse:80,Riding:{id:\"Bat\"}}").getList("Passengers", 10).getCompound(0).getShort("fuse"));
    }

    @Test
    void namesOfEveryKind() throws Exception {
        assertEquals("summon minecraft:boat 1 2 3", now("/summon Boat 1 2 3"));
        assertEquals("minecraft:cleric", data("/summon Villager 1 2 3 {Profession:2}").getCompound("VillagerData").getString("profession"));
        assertEquals("minecraft:firework_rocket", data("/summon FireworksRocketEntity ~0 ~0 ~0 {LifeTime:5,Motion:[0.00,0.10,0.00],FireworksItem:{id:401,Count:1,"
                + "tag:{Fireworks:{Explosions:[{Type:1,Flicker:0,Trail:1,Colors:[16711680],FadeColors:[16777215]}]}}}}").getCompound("FireworksItem").getString("id"));
    }

    @Test
    void numbersAndDamage() {
        assertEquals("give @p minecraft:red_wool 2", now("/give @p 35 2 14"));
        assertEquals("give @p[distance=..5] minecraft:red_wool 2", now("/give @p[r=5] minecraft:wool 2 14"));
        assertEquals("setblock 1 2 3 minecraft:red_wool", now("setblock 1 2 3 wool 14"));
        assertEquals("effect give @p minecraft:speed 30 1", now("effect @p 1 30 1"));
        assertEquals("time set day", OldCommands1710.translate("/time set day"));
        assertEquals("setblock 1 2 3 no_such_block 4", OldCommands1710.translate("setblock 1 2 3 no_such_block 4"));
        now("/weather thunder 20000");
        now("/gamemode 1 @p");
    }

    private legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation answered(net.minecraft.world.item.ItemStack held, String line, net.minecraft.network.chat.Component said) throws Exception {
        var answers = new OldAnswers1710(line);
        answers.runs(game.dispatcher(), org.kylebeep.legacyconnector.core.commands.HoldingBob.source(held), OldCommands1710.translate("/" + line));
        return (legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation) answers.old(net.minecraft.network.chat.Component.empty().append(said).withStyle(net.minecraft.ChatFormatting.RED));
    }

    /** Today one message says that an item does not take the enchantment and that it has another it does not go with; the old game had two. */
    @Test
    void whyAnItemIsNotEnchanted() throws Exception {
        var world = new EnchantmentWorld(net.minecraft.core.HolderSet.direct(net.minecraft.world.item.Items.DIAMOND_BOOTS.builtInRegistryHolder()), "minecraft:protection").join();
        game = new ParsedLines(MigrateContext.registries());
        var said = net.minecraft.network.chat.Component.translatable("commands.enchant.failed.incompatible", "Boots");
        var stick = answered(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), "enchant @s 0 1", said);
        assertEquals("commands.enchant.cantEnchant", stick.getKey());
        assertEquals(0, stick.getFormatArgs().length);
        var boots = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS);
        world.enchant(boots, net.minecraft.core.component.DataComponents.ENCHANTMENTS, "minecraft:protection", 3);
        var both = answered(boots, "enchant @s 0 2", said);
        assertEquals("commands.enchant.cantCombine", both.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {named(2), named(3)}, both.getFormatArgs());
        var high = net.minecraft.network.chat.Component.translatable("commands.enchant.failed.level", 9, 5);
        var tooBig = answered(boots, "enchant @s 0 9", high);
        assertEquals("commands.generic.num.tooBig", tooBig.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {9, 5}, tooBig.getFormatArgs());
        assertEquals("commands.enchant.cantEnchant", answered(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), "enchant @s 0 9", high).getKey());
    }

    private static String named(int level) {
        return "minecraft:protection " + net.minecraft.network.chat.Component.translatable("enchantment.level." + level).getString();
    }

    /** By the name of whom the line meant. */
    @Test
    void whoHasNoEffect() throws Exception {
        var none = answered(net.minecraft.world.item.ItemStack.EMPTY, "effect @s clear", net.minecraft.network.chat.Component.translatable("commands.effect.clear.everything.failed"));
        assertEquals("commands.effect.failure.notActive.all", none.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {"Bob"}, none.getFormatArgs());
        var one = answered(net.minecraft.world.item.ItemStack.EMPTY, "effect @s 1 0", net.minecraft.network.chat.Component.translatable("commands.effect.clear.specific.failed"));
        assertEquals("commands.effect.failure.notActive", one.getKey());
        assertEquals("Bob", one.getFormatArgs()[1]);
    }
}
