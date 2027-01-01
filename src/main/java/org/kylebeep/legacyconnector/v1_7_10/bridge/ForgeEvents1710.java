package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;

/**
 * More NeoForge game events fed into the 1.7.10 Forge bus (see {@link EventBridge1710} for the main set): item expiry,
 * commands, fuel, entity sounds, attacks, harvest checks, entity tracking, name formatting, sleeping, experience
 * pickup, anvils, note blocks, potential spawns, attack targets, despawning, lightning and minecart updates. Legacy
 * results are written back into the modern event; legacy event objects are only built when a legacy listener exists.
 */
public final class ForgeEvents1710 {
    private ForgeEvents1710() {}

    /** The burn time a mod sets in FuelBurnTimeEvent, or -1. */
    static int fuel(net.minecraft.world.item.ItemStack stack) {
        if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.FuelBurnTimeEvent.class)) return -1;
        return legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.getFuelBurnTime(ItemStack.mcc$wrap(stack));
    }

    private static EventBus forge() {
        return MinecraftForge.EVENT_BUS;
    }

    private static boolean wants(Class<? extends Event> type) {
        return forge().mcc$hasListeners(type);
    }

    private static EntityPlayer player(Player p) {
        return EntityBridge.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
    }

    /** 1.7.10 let nobody sleep near an EntityMob of any kind. */
    static boolean keepsAwake(net.minecraft.world.entity.Entity mob) {
        return mob instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost host
                && host.mcc$legacy() instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
    }

    public static void register(IEventBus game) {
        org.kylebeep.legacyconnector.core.HostedBeds.install(game);
        org.kylebeep.legacyconnector.core.HostedBeds.askMobs((mob, sleeper) -> keepsAwake(mob));
        game.addListener((net.neoforged.neoforge.event.entity.item.ItemExpireEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemExpireEvent.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof EntityItem item)) return;
            ItemStack stack = item.getEntityItem();
            int life = stack == null || stack.getItem() == null ? 6000 : stack.getItem().getEntityLifespan(stack, item.mcc$world());
            int before = e.getEntity().lifespan;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemExpireEvent(item, life);
            if (forge().post(legacy)) org.kylebeep.legacyconnector.core.ItemExpiry.keep(e, legacy.extraLife, before);
        });

        org.kylebeep.legacyconnector.core.commands.OldGameRules.add("1.7.10", new legacyconnector.v1_7_10.net.minecraft.command.CommandGameRule.Mcc$Table());
        game.addListener(EventPriority.LOW, (net.neoforged.neoforge.event.CommandEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.CommandEvent.class)) return;
            var parse = e.getParseResults();
            if (parse.getContext().getNodes().isEmpty()) return; // no such command, or not for this player: posted for neither
            String line = parse.getReader().getString();
            if (line.startsWith("/")) line = line.substring(1);
            String[] parts = line.trim().split(" +");
            if (parts.length == 0 || parts[0].isEmpty()) return;
            var source = parse.getContext().getSource();
            String[] args = new String[parts.length - 1];
            System.arraycopy(parts, 1, args, 0, args.length);
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.CommandEvent(command(source.getServer(), parts[0]),
                    CommandBridge1710.sender(source), args);
            if (forge().post(legacy)) {
                e.setCanceled(true);
                if (legacy.exception != null) e.setException(legacy.exception);
                else org.kylebeep.legacyconnector.core.commands.NativeCommands.stopped();
            }
        });

        // FurnaceFuelBurnTimeEvent: FuelBridge.onBurnTime asks the mods' event and their handlers

        GameAsks1710.register(game);
        game.addListener(BrewEvents1710::before);
        game.addListener(BrewEvents1710::after);

        org.kylebeep.legacyconnector.core.EntitySounds.add(EntitySounds1710.LANE);
        game.addListener((net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity e) -> EntitySounds1710.ask(e.getEntity(), e));

        game.addListener((net.neoforged.neoforge.event.entity.player.AttackEntityEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AttackEntityEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            var target = EntityBridge.wrap(e.getTarget());
            if (p == null || target == null) return;
            if (forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AttackEntityEvent(p, target))) e.setCanceled(true);
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerWakeUpEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerWakeUpEvent(p, e.wakeImmediately(), e.updateLevel(),
                    org.kylebeep.legacyconnector.core.HostedBeds.setsSpawn(e.getEntity().level().isClientSide(), e.wakeImmediately())));
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var block = BlockBridge.legacyBlock(e.getTargetBlock());
            if (block != null && block.getMaterial().isToolNotRequired()) return; // ForgeHooks.canHarvestBlock asked nobody about a block any hand harvests
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck(p, block, e.canHarvest());
            forge().post(legacy);
            e.setCanHarvest(legacy.success);
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.class)) return;
            EntityPlayer p = player(e.getEntity());
            var target = EntityBridge.wrap(e.getTarget());
            if (p != null && target != null) forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.StartTracking(p, target));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.StopTracking e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.StopTracking.class)) return;
            EntityPlayer p = player(e.getEntity());
            var target = EntityBridge.wrap(e.getTarget());
            if (p != null && target != null) forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.StopTracking(p, target));
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.NameFormat.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            String current = org.kylebeep.legacyconnector.core.LegacyText.of(e.getDisplayname());
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.NameFormat(p, e.getUsername().getString());
            legacy.displayname = current;
            forge().post(legacy);
            if (legacy.displayname != null && !legacy.displayname.equals(current)) e.setDisplayname(net.minecraft.network.chat.Component.literal(legacy.displayname));
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var pos = e.getPos();
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent(p, pos.getX(), pos.getY(), pos.getZ());
            forge().post(legacy);
            if (legacy.result == null) return;
            // a status a mod added (EnumHelper.addStatus): some other problem
            e.setProblem(legacy.result.ordinal() > legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumStatus.NOT_SAFE.ordinal()
                    ? Player.BedSleepingProblem.OTHER_PROBLEM : switch (legacy.result) {
                case OK -> null;
                case NOT_POSSIBLE_HERE -> Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
                case NOT_POSSIBLE_NOW -> Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
                case TOO_FAR_AWAY -> Player.BedSleepingProblem.TOO_FAR_AWAY;
                case NOT_SAFE -> Player.BedSleepingProblem.NOT_SAFE;
                case OTHER_PROBLEM -> Player.BedSleepingProblem.OTHER_PROBLEM;
            });
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent(p, e.getDistance());
            forge().post(legacy);
            e.setDistance(legacy.distance);
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerXpEvent.PickupXp e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerPickupXpEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null || !(EntityBridge.wrap(e.getOrb()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb orb)) return;
            if (forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerPickupXpEvent(p, orb))) e.setCanceled(true);
        });

        game.addListener((net.neoforged.neoforge.event.entity.player.AnvilRepairEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AnvilRepairEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AnvilRepairEvent(p, ItemStack.mcc$wrap(e.getOutput()),
                    ItemStack.mcc$wrap(e.getLeft()), ItemStack.mcc$wrap(e.getRight()));
            legacy.breakChance = e.getBreakChance();
            forge().post(legacy);
            e.setBreakChance(legacy.breakChance);
        });

        game.addListener((net.neoforged.neoforge.event.level.NoteBlockEvent.Play e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.world.NoteBlockEvent.Play.class)) return;
            if (!(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            var pos = e.getPos();
            int instrument = switch (e.getInstrument()) {
                case BASEDRUM -> 1;
                case SNARE -> 2;
                case HAT -> 3;
                case BASS -> 4;
                default -> 0;
            };
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.world.NoteBlockEvent.Play(World.mcc$wrap(level), pos.getX(), pos.getY(),
                    pos.getZ(), BlockBridge.legacyMeta(e.getState()), e.getVanillaNoteId(), instrument);
            if (forge().post(legacy)) {
                e.setCanceled(true);
                return;
            }
            if (legacy.getVanillaNoteId() != e.getVanillaNoteId()) {
                int id = legacy.getVanillaNoteId();
                e.setNote(net.neoforged.neoforge.event.level.NoteBlockEvent.Note.values()[id % 12],
                        net.neoforged.neoforge.event.level.NoteBlockEvent.Octave.values()[Math.min(id / 12, 2)]);
            }
            if (legacy.instrument != null && legacy.instrument.ordinal() != instrument) {
                e.setInstrument(switch (legacy.instrument) {
                    case BASSDRUM -> net.minecraft.world.level.block.state.properties.NoteBlockInstrument.BASEDRUM;
                    case SNARE -> net.minecraft.world.level.block.state.properties.NoteBlockInstrument.SNARE;
                    case CLICKS -> net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HAT;
                    case BASSGUITAR -> net.minecraft.world.level.block.state.properties.NoteBlockInstrument.BASS;
                    default -> net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HARP;
                });
            }
        });

        // first, so legacy listeners see the dimension generator's entries too
        game.addListener(EventPriority.HIGH, ProviderSpawns1710::onPotentialSpawns);
        LateSpawnEdits1710.register();
        game.addListener(EventPriority.HIGH, LateSpawnEdits1710::onPotentialSpawns);
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.register(game);
        game.addListener((net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns e) -> potentialSpawns(e));

        game.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) -> {
            if (e.isCanceled() || !wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof EntityLivingBase living)) return;
            var target = e.getNewAboutToBeSetTarget() == null ? null : EntityBridge.wrap(e.getNewAboutToBeSetTarget());
            org.kylebeep.legacyconnector.core.AttackTargets.tell(e, () -> forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent(living,
                    target instanceof EntityLivingBase t ? t : null)));
        });

        game.addListener((net.neoforged.neoforge.event.entity.living.MobDespawnEvent e) -> {
            if (!org.kylebeep.legacyconnector.core.DespawnAsk.due(e.getEntity()) || !wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.AllowDespawn.class)) return;
            // 1.7.10 asks only EntityLiving.despawnEntity: an EntityLivingBase subclass hosted as a modern mob never got this event, and handlers cast to EntityLiving
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.AllowDespawn(living);
            forge().post(legacy);
            if (legacy.getResult() == Event.Result.ALLOW) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.ALLOW);
            else if (legacy.getResult() == Event.Result.DENY) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DENY);
        });

        game.addListener((net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent e) -> {
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityStruckByLightningEvent.class)) return;
            var entity = EntityBridge.wrap(e.getEntity());
            if (entity == null || !(EntityBridge.wrap(e.getLightning()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt bolt)) return;
            boolean goneBefore = e.getEntity().isRemoved();
            if (forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityStruckByLightningEvent(entity, bolt)) || org.kylebeep.legacyconnector.core.StruckByLightning.leaveOut(e.getEntity(), goneBefore,
                    e.getEntity() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost, true)) e.setCanceled(true);
        });

        game.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof net.minecraft.world.entity.vehicle.AbstractMinecart cart) || cart.level().isClientSide()) return;
            if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartUpdateEvent.class)) return;
            if (!(EntityBridge.wrap(cart) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart legacy)) return;
            int x = net.minecraft.util.Mth.floor(cart.getX()), y = net.minecraft.util.Mth.floor(cart.getY()), z = net.minecraft.util.Mth.floor(cart.getZ());
            if (net.minecraft.world.level.block.BaseRailBlock.isRail(cart.level(), new net.minecraft.core.BlockPos(x, y - 1, z))) y--;
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartUpdateEvent(legacy, x, y, z));
        });
    }

    /** The legacy command a command line runs: a mod's own, or a stand-in for a modern command. */
    private static legacyconnector.v1_7_10.net.minecraft.command.ICommand command(net.minecraft.server.MinecraftServer server, String name) {
        var manager = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(server).getCommandManager();
        Object found = manager.getCommands().get(name);
        if (found instanceof legacyconnector.v1_7_10.net.minecraft.command.ICommand c) return c;
        return new ModernCommand(name);
    }

    /** A vanilla or modern mod command, as a legacy command (its name; running it runs the modern command). */
    static final class ModernCommand extends legacyconnector.v1_7_10.net.minecraft.command.CommandBase {
        private final String name;

        ModernCommand(String name) {
            this.name = name;
        }

        @Override
        public String getCommandName() {
            return name;
        }

        @Override
        public String getCommandUsage(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender) {
            return "/" + name;
        }

        @Override
        public void processCommand(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender, String[] args) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            String line = name + (args.length == 0 ? "" : " " + String.join(" ", args));
            var source = sender instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e && e.mcc$entity() != null
                    ? e.mcc$entity().createCommandSourceStack() : server.createCommandSourceStack();
            server.getCommands().performPrefixedCommand(source, line);
        }

        @Override
        public int compareTo(Object o) {
            return o instanceof legacyconnector.v1_7_10.net.minecraft.command.ICommand c ? name.compareTo(c.getCommandName()) : 0;
        }
    }

    /** Mobs that may spawn at a position: legacy listeners add and remove entries (Extra Utilities' siege, HBM's pollution). */
    private static void potentialSpawns(net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns e) {
        if (!wants(legacyconnector.v1_7_10.net.minecraftforge.event.world.WorldEvent.PotentialSpawns.class)) return;
        legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type = null;
        for (var t : legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.values()) {
            // the game's own type of the category comes first; the ones mods added after it share its category
            if (type == null && t.mcc$modern() == e.getMobCategory()) type = t;
        }
        if (type == null) return;
        Map<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry, net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> origin = new IdentityHashMap<>();
        List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> list = new ArrayList<>();
        for (var data : e.getSpawnerDataList()) {
            Class<?> cls = SpawnClasses.legacyClass(data.type);
            var entry = new legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry(cls, data.getWeight().asInt(), data.minCount, data.maxCount);
            origin.put(entry, data);
            list.add(entry);
        }
        var pos = e.getPos();
        World world = e.getLevel() instanceof net.minecraft.world.level.LevelAccessor l ? World.mcc$wrap(l) : null;
        var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.world.WorldEvent.PotentialSpawns(world, type, pos.getX(), pos.getY(), pos.getZ(), list);
        if (forge().post(legacy)) {
            e.setCanceled(true);
            return;
        }
        java.util.Set<Object> kept = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object o : legacy.list) {
            if (!(o instanceof legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry entry)) continue;
            var data = origin.get(entry);
            if (data != null && entry.itemWeight == data.getWeight().asInt() && entry.minGroupCount == data.minCount && entry.maxGroupCount == data.maxCount) {
                kept.add(entry);
                continue;
            }
            var modernType = SpawnClasses.modernType(entry.entityClass);
            if (modernType == null || entry.itemWeight <= 0) continue;
            e.addSpawnerData(ProviderSpawns1710.data(modernType, entry.itemWeight, entry.minGroupCount, entry.maxGroupCount));
        }
        for (var o : origin.entrySet()) if (!kept.contains(o.getKey())) e.removeSpawnerData(o.getValue());
    }
}
