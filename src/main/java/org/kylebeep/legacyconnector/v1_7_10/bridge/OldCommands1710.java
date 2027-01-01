package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.command.server.CommandBlockLogic;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTException;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.commands.NativeCommands;
import org.kylebeep.legacyconnector.core.commands.OldCommandLine;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Command lines 1.7.10 mods (and older ones on its shim) run through the command manager, for commands the game or another mod has. */
public final class OldCommands1710 {
    private OldCommands1710() {}

    /** Runs a line (its slash taken off) as the sender; how often it succeeded. */
    public static int run(net.minecraft.server.MinecraftServer server, ICommandSender sender, String line) {
        return run(server, sender, line, 0);
    }

    /** The same with at least the permission of a level: a mod that called a command's {@code processCommand} itself was not asked for any. Without a sender it is the server's. */
    public static int run(net.minecraft.server.MinecraftServer server, ICommandSender sender, String line, int atLeast) {
        if (server == null) return 0;
        if (sender != null && line.startsWith("playsound ") && (atLeast >= 2 || sender.canCommandSenderUseCommand(2, "playsound"))) {
            var each = forEachHearer(line, token -> legacyconnector.v1_7_10.net.minecraft.command.PlayerSelector.matchPlayers(sender, token));
            if (each != null) {
                int runs = 0;
                for (String one : each) runs += run(server, sender, one, atLeast);
                return runs;
            }
        }
        boolean raining = server.overworld().getLevelData().isRaining();
        if (sender == null) return atLeast == 0 ? 0 : NativeCommands.run(server.createCommandSourceStack(), NativeCommands.downfall(translate("/" + line), raining));
        var world = sender.getEntityWorld();
        var level = world != null && world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel l ? l : server.overworld();
        var entity = sender instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e ? e.mcc$entity() : null;
        var block = sender.getPlayerCoordinates();
        Vec3 at = place(line, entity == null ? null : entity.position(), block, name -> hearer(sender, name));
        // a player typed what a command block holds
        String now = NativeCommands.downfall(atLeast == 0 && sender instanceof CommandBlockLogic ? line : translate("/" + line), raining), name = now.split(" ", 2)[0];
        boolean feedback = !(entity instanceof net.minecraft.world.entity.player.Player) || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_SENDCOMMANDFEEDBACK);
        var answers = new OldAnswers1710(line);
        boolean read = OldAnswers1710.read(sender);
        var source = NativeCommands.source(server, level, at, entity, NativeCommands.permission(p -> p <= atLeast || sender.canCommandSenderUseCommand(p, name)),
                sender.getCommandSenderName(), feedback, message -> {
                    var old = read ? IChatComponent.mcc$fromModern(message) : answers.old(message);
                    if (old != null) sender.addChatMessage(old);
                });
        answers.runs(server.getCommands().getDispatcher(), source, now);
        var command = server.getCommands().getDispatcher().getRoot().getChild(name);
        String refused = read ? null : command == null ? "commands.generic.notFound" : command.canUse(source) ? null : "commands.generic.permission";
        if (refused == null) return NativeCommands.run(source, now);
        sender.addChatMessage(answers.text(refused, true));
        return 0;
    }

    /** Commands that counted {@code ~} from the sender's block ({@code getPlayerCoordinates}); the others, like tp, from where an entity is. */
    private static final java.util.Set<String> BY_BLOCK = java.util.Set.of("setblock", "testforblock", "playsound", "spawnpoint", "setworldspawn");

    /** The block of the one player a command names; null when there is none, and the command says so itself. */
    private static legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates hearer(ICommandSender sender, String name) {
        try {
            return legacyconnector.v1_7_10.net.minecraft.command.CommandBase.getPlayer(sender, name).getPlayerCoordinates();
        } catch (legacyconnector.v1_7_10.net.minecraft.command.CommandException e) {
            return null;
        }
    }

    /**
     * {@code CommandHandler.executeCommand} found the players of a selector once and ran the command for each, under its name; null for a line that names one.
     */
    static List<String> forEachHearer(String line, java.util.function.Function<String, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP[]> selector) {
        String[] words = line.trim().split(" +");
        if (words.length < 3 || !words[2].startsWith("@")) return null;
        var players = selector.apply(words[2]);
        if (players == null) return null;
        List<String> out = new ArrayList<>();
        for (var player : players) {
            words[2] = player.getCommandSenderName();
            out.add(String.join(" ", words));
        }
        return out;
    }

    /** Where the line counts from. {@code summon} went from the middle of the block, {@code playsound} from the block of the player who hears it. */
    static Vec3 place(String line, Vec3 entity, legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates block,
            java.util.function.Function<String, legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates> players) {
        String[] words = line.trim().split(" +");
        String name = words[0];
        if (name.equals("playsound") && words.length > 2) {
            var hears = players.apply(words[2]);
            if (hears != null) return new Vec3(hears.posX, hears.posY, hears.posZ);
        }
        if (block != null && BY_BLOCK.contains(name)) return new Vec3(block.posX, block.posY, block.posZ);
        if (entity != null && (block == null || !name.equals("summon"))) return entity;
        return block == null ? Vec3.ZERO : new Vec3(block.posX + 0.5D, block.posY, block.posZ + 0.5D);
    }

    public static String translate(String line) {
        return OldCommandLine.translate(line, NAMES);
    }

    private static CompoundTag parse(String tag) {
        if (tag.isBlank()) return new CompoundTag();
        try {
            return JsonToNBT.func_150315_a(tag) instanceof NBTTagCompound c ? c.mcc$modern() : null;
        } catch (NBTException e) {
            return null; // the game's own parser says what is wrong with it
        }
    }

    /** The entity with what it rode ({@code Riding}, one in the other): now the lowest one is the entity, and carries the others. */
    static CompoundTag entity(String name, CompoundTag tag) {
        List<CompoundTag> up = new ArrayList<>();
        CompoundTag data = tag;
        for (String id = name; ; id = data.getString("id")) {
            CompoundTag mount = data.contains("Riding", Tag.TAG_COMPOUND) ? data.getCompound("Riding") : null;
            EntityType<?> type = MobSpawnerBaseLogic.typeFor(id);
            if (type == null) {
                if (up.isEmpty()) return null;
                break; // a mount nobody knows: without it
            }
            CompoundTag own = data.copy();
            own.remove("Riding");
            up.add(SpawnerEntities1710.entity(type, own));
            if (mount == null) break;
            data = mount;
        }
        CompoundTag out = up.get(0);
        for (CompoundTag mount : up.subList(1, up.size())) {
            ListTag rider = new ListTag();
            rider.add(out);
            mount.put("Passengers", rider);
            out = mount;
        }
        return out;
    }

    private static final OldCommandLine.Names NAMES = new OldCommandLine.Names() {
        @Override
        public String entityType(String name) {
            EntityType<?> type = MobSpawnerBaseLogic.typeFor(name);
            return type == null ? null : EntityType.getKey(type).toString();
        }

        @Override
        public String entity(String name, String tag) {
            CompoundTag old = parse(tag), now = old == null ? null : OldCommands1710.entity(name, old);
            if (now == null) return entityType(name) == null ? null : entityType(name) + " " + tag;
            String id = now.getString("id");
            now.remove("id");
            return now.isEmpty() ? id : id + " " + now;
        }

        private net.minecraft.world.item.ItemStack stack(String name, int damage, String tag) {
            Object item = Item.itemRegistry.getObject(name);
            if (item == null && name.matches("\\d+")) item = Item.itemRegistry.getObjectById(Integer.parseInt(name));
            CompoundTag data = parse(tag);
            if (!(item instanceof Item legacy) || data == null) return net.minecraft.world.item.ItemStack.EMPTY;
            ItemStack stack = new ItemStack(legacy, 1, damage);
            if (!data.isEmpty()) stack.setTagCompound(new NBTTagCompound(data));
            return ItemStack.mcc$toModern(stack);
        }

        @Override
        public String item(String name, int damage, String tag) {
            var stack = stack(name, damage, tag);
            return stack.isEmpty() ? null : new ItemInput(stack.getItemHolder(), stack.getComponentsPatch()).serialize(MigrateContext.registries());
        }

        @Override
        public String itemType(String name, int damage) {
            var stack = stack(name, Math.max(damage, 0), "");
            return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }

        @Override
        public String block(String name, String data, String tag) {
            Block block = Block.getBlockFromName(name);
            if (block == null || block == Block.getBlockFromName("air") && !name.endsWith("air") && !name.equals("0") || !data.isEmpty() && !data.matches("-?\\d{1,3}")) return null;
            BlockState state = BlockBridge.toModern(block, data.isEmpty() || data.startsWith("-") ? 0 : Integer.parseInt(data) & 15);
            return BlockStateParser.serialize(state) + tag;
        }

        @Override
        public String enchantment(int id) {
            var known = EnchantmentTags.vanillaId(id);
            return known == null ? null : known.toString();
        }

        @Override
        public String effect(String name) {
            if (!name.matches("\\d{1,3}")) return null;
            int id = Integer.parseInt(name);
            var potions = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes;
            return id >= potions.length || potions[id] == null ? null
                    : new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(id, 1).mcc$modern().getEffect().getRegisteredName();
        }
    };
}
