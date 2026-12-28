package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Locale;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTException;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.fixes.EntityId;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.commands.NativeCommands;
import org.kylebeep.legacyconnector.core.commands.OldCommandLine;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Command lines 1.12.2 mods run through the command manager, for commands the game or another mod has. */
public final class OldCommands1122 {
    private OldCommands1122() {}

    /** Runs a line (its slash taken off) as the sender; how often it succeeded, 0 without a server. */
    public static int run(ICommandSender sender, String line) {
        return run(sender, line, 0);
    }

    /** The same with at least the permission {@code level}: a mod that called a command's {@code execute} itself was not asked for any. Without a sender it is the server's. */
    public static int run(ICommandSender sender, String line, int atLeast) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0;
        if (sender == null) return atLeast == 0 ? 0 : NativeCommands.run(server.createCommandSourceStack(), translate("/" + line));
        var world = sender.getEntityWorld();
        var level = world != null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel l ? l : server.overworld();
        var entity = sender.getCommandSenderEntity();
        var exact = sender.getPositionVector();
        var block = sender.getPosition();
        Vec3 at = exact != null && (exact.x != 0 || exact.y != 0 || exact.z != 0) || block == null ? exact == null ? Vec3.ZERO : new Vec3(exact.x, exact.y, exact.z)
                : new Vec3(block.getX() == 0 ? 0 : block.getX() + 0.5D, block.getY(), block.getZ() == 0 ? 0 : block.getZ() + 0.5D);
        String translated = translate("/" + line), name = translated.split(" ", 2)[0];
        return NativeCommands.run(NativeCommands.source(server, level, at, entity == null ? null : entity.mcc$modern(),
                NativeCommands.permission(p -> p <= atLeast || sender.canUseCommand(p, name)), sender.getName(), sender.sendCommandFeedback(),
                message -> sender.sendMessage(Texts1122.legacy(message))), translated);
    }

    public static String translate(String line) {
        return OldCommandLine.translate(line, NAMES);
    }

    /** The present id of an entity name of 1.12.2 or, as mods for older versions wrote it, of 1.10.2 ({@code PigZombie}). */
    public static String entityType(String name) {
        EntityType<?> type = PlacedData1122.entityType(name);
        if (type != null) return EntityType.getKey(type).toString();
        String lower = EntityId.OLD_TO_NEW_ID_MAP.getOrDefault(name, name).toLowerCase(Locale.ROOT); // a ResourceLocation of 1.12.2 is in lower case
        String now = Registries1122.modernEntityId(lower);
        return now.indexOf(':') < 0 ? "minecraft:" + now : now;
    }

    private static NBTTag parse(String tag) {
        if (tag.isBlank()) return new NBTTag(new CompoundTag());
        try {
            return new NBTTag(JsonToNBT.getTagFromJson(tag).mcc$modern());
        } catch (NBTException e) {
            return null; // the game's own parser says what is wrong with it
        }
    }

    private record NBTTag(CompoundTag tag) {}

    private static final OldCommandLine.Names NAMES = new OldCommandLine.Names() {
        @Override
        public String entityType(String name) {
            return OldCommands1122.entityType(name);
        }

        @Override
        public String entity(String name, String tag) {
            String id = entityType(name);
            NBTTag data = parse(tag);
            if (data == null) return id + " " + tag;
            CompoundTag old = data.tag();
            if (id.equals("minecraft:item_frame") && org.kylebeep.legacyconnector.core.OldNbt.contains(old, "Facing", 99)) // numbered as the horizontal ones then
                old.putByte("Facing", (byte) Direction.from2DDataValue(old.getIntOr("Facing", 0)).get3DDataValue());
            old.putString("id", id);
            CompoundTag now = PlacedData1122.entity(old);
            String found = now.getStringOr("id", "");
            now.remove("id");
            return now.isEmpty() ? found : found + " " + now;
        }

        private net.minecraft.world.item.ItemStack stack(String name, int damage, String tag) {
            Item item = Item.getByNameOrId(name);
            NBTTag data = parse(tag);
            if (item == null || data == null) return net.minecraft.world.item.ItemStack.EMPTY;
            ItemStack stack = new ItemStack(item, 1, damage);
            if (!data.tag().isEmpty()) stack.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(data.tag()));
            return Stacks1122.toModern(stack);
        }

        @Override
        public String item(String name, int damage, String tag) {
            var stack = stack(name, damage, tag);
            return stack.isEmpty() ? null : new ItemInput(stack.typeHolder(), stack.getComponentsPatch()).serialize(MigrateContext.registries());
        }

        @Override
        public String itemType(String name, int damage) {
            var stack = stack(name, Math.max(damage, 0), "");
            return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }

        @Override
        public String block(String name, String data, String tag) {
            Block block = Block.getBlockFromName(name);
            NBTTag nbt = parse(tag);
            if (block == null || nbt == null || block == Block.getBlockFromName("air") && !name.endsWith("air")) return null; // the registry's answer to any name
            IBlockState legacy;
            try {
                legacy = data.isEmpty() || data.startsWith("-") ? block.getDefaultState()
                        : data.matches("\\d+") ? StatesBridge1122.stateOfMeta(block, Integer.parseInt(data) & 15) : CommandBase.convertArgToBlockState(block, data);
            } catch (CommandException e) {
                return null;
            }
            BlockState state = StatesBridge1122.toModern(legacy);
            CompoundTag now = nbt.tag().isEmpty() ? nbt.tag() : PlacedData1122.blockEntity(state, nbt.tag());
            return BlockStateParser.serialize(state) + (now.isEmpty() ? "" : now);
        }

        @Override
        public String enchantment(int id) {
            var enchantment = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByID(id);
            return enchantment == null || enchantment.getRegistryName() == null ? null : enchantment.getRegistryName().toString();
        }

        @Override
        public String effect(String name) {
            Potion potion = name.matches("\\d+") ? Potion.getPotionById(Integer.parseInt(name)) : Potion.getPotionFromResourceLocation(new ResourceLocation(name).toString());
            var effect = potion == null ? null : new PotionEffect(potion, 1).mcc$toModern();
            return effect == null ? null : effect.getEffect().getRegisteredName();
        }
    };
}
