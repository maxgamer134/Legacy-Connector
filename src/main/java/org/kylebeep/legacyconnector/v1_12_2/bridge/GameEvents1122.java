package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Arrays;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.command.server.ServerCommandDelegate;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.item.ItemExpireEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.SaplingGrowTreeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.TerrainGen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.core.ItemExpiry;
import org.kylebeep.legacyconnector.core.Saplings;

/** Forge 1.12.2's events for what the game itself does: a dropped item expires, a sapling grows, a command of the game or of a modern mod runs. */
final class GameEvents1122 {
    private GameEvents1122() {}

    /** A sapling of the modern game grows a tree: through Forge's own method, which a coremod may have put code into, so also when nobody listens. */
    static void saplings(IEventBus bus) {
        Runnable saplings = () -> bus.addListener((net.neoforged.neoforge.event.level.BlockGrowFeatureEvent e) -> {
            if (!(e.getLevel() instanceof net.minecraft.world.level.Level level) || !Saplings.growsTree(level.getBlockState(e.getPos()))) return;
            var at = e.getPos();
            if (!TerrainGen.saplingGrowTree(WorldBridge1122.wrap(level), new java.util.Random(e.getRandom().nextLong()),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()))) e.setCanceled(true);
        });
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.lists("net/minecraftforge/event/terraingen/TerrainGen.saplingGrowTree(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;)")) saplings.run();
        else MinecraftForge.TERRAIN_GEN_BUS.mcc$whenListened(SaplingGrowTreeEvent.class, saplings);
    }

    static void register(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.item.ItemExpireEvent e) -> {
            if (!EventBridge1122.wants(ItemExpireEvent.class)) return;
            // a hosted item posted it itself (ForgeEventFactory.onItemExpire)
            if (!(EntityBridge1122.wrap(e.getEntity()) instanceof EntityItem item) || item.mcc$hosted()) return;
            var stack = item.getItem();
            if (stack.isEmpty()) return;
            int before = e.getEntity().lifespan;
            var event = new ItemExpireEvent(item, stack.getItem().getEntityLifespan(stack, item.getEntityWorld()));
            if (EventBridge1122.post(event) && event.getExtraLife() >= 0) ItemExpiry.keep(e, event.getExtraLife(), before);
        });
        saplings(bus);
        bus.addListener(EventPriority.LOW, (net.neoforged.neoforge.event.CommandEvent e) -> {
            if (!EventBridge1122.wants(CommandEvent.class)) return;
            var parse = e.getParseResults();
            if (parse.getContext().getNodes().isEmpty()) return; // no such command, or not for this player: 1.12.2 posted it for neither
            String line = parse.getReader().getString().trim();
            if (line.startsWith("/")) line = line.substring(1);
            var source = parse.getContext().getSource();
            String name = line.split(" ", 2)[0];
            if (CommandBridge1122.ours(name)) return; // a 1.12.2 mod's: posted when it runs
            ICommand command = MinecraftServer.mcc$instance().getCommandManager().getCommands().get(name);
            // a mod's command of the same name runs as modid:name, this is the game's
            if (command != null && !command.getClass().getName().startsWith("legacyconnector.")) command = null;
            Answer answer = ask(command, CommandBridge1122.sender(source), line);
            if (answer.canceled) {
                e.setCanceled(true);
                org.kylebeep.legacyconnector.core.commands.NativeCommands.stopped();
                if (answer.exception != null) e.setException(answer.exception);
            } else if (!answer.line.equals(line)) e.setParseResults(source.getServer().getCommands().getDispatcher().parse(answer.line, source));
        });
    }

    /** What the handlers say about a command line: {@code line} holds the arguments they left. */
    record Answer(boolean canceled, Throwable exception, String line) {}

    static Answer ask(ICommand command, ICommandSender sender, String line) {
        String[] parts = line.split(" ");
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);
        var event = new CommandEvent(command != null ? command : new ServerCommandDelegate(parts[0], 0) {}, sender, args.clone());
        boolean canceled = EventBridge1122.post(event);
        String[] now = event.getParameters();
        return new Answer(canceled, event.getException(), now == null || Arrays.equals(now, args) ? line : now.length == 0 ? parts[0] : parts[0] + " " + String.join(" ", now));
    }
}
