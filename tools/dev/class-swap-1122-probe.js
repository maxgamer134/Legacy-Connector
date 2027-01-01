// Class swap of a legacy coremod (docs/wiki/Coremods.md, "Class swaps"): with Galacticraft 1.12.2 in run-*/mods/1.12.2, checks on a server that
//  1. the legacy view of a real ServerPlayer is the coremod's GCEntityPlayerMP,
//  2. Shift does not dismount a lander that answers IIgnoreShift (while it is in the air), and does once it stands,
//  3. a move on the Moon calls the mod's footprint code (GCPlayerHandler.updateFeet through PlayerServer.move).
// Run: ./gradlew runServerSubTest -PsubTestDir=run-swap -PserverTickScript=<abs path of this file> -PserverTickScriptFrom=100 -PautostopTicks=500
// Result lines start with "SWAPTEST".
if (typeof swapState === 'undefined') {
    swapState = { tick: 0, out: [] };
}
(function () {
    var S = swapState;
    S.tick++;
    function say(s) { Java.type('java.lang.System').out.println('SWAPTEST ' + s); }
    function step(name, f) {
        try { say(name + ': ' + f()); } catch (e) { say(name + ': THREW ' + e); if (e.printStackTrace) e.printStackTrace(); }
    }
    var GameProfile = Java.type('com.mojang.authlib.GameProfile'), UUID = Java.type('java.util.UUID');
    var ServerPlayer = Java.type('net.minecraft.server.level.ServerPlayer');
    var ClientInformation = Java.type('net.minecraft.server.level.ClientInformation');
    var Bridge = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122');
    var Runtime = Java.type('org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime');
    var Slot = Java.type('org.kylebeep.legacyconnector.core.swap.SwapSlot');
    var BuiltInRegistries = Java.type('net.minecraft.core.registries.BuiltInRegistries');

    if (S.tick === 1) {
        say('levels: ' + server.getAllLevels().iterator().next().dimension().location());
        var it = server.getAllLevels().iterator();
        S.levels = [];
        while (it.hasNext()) { var l = it.next(); S.levels.push(l); say('level ' + l.dimension().location()); }
        S.overworld = server.overworld();
        S.overworld.setChunkForced(0, 0, true);
        S.moon = null;
        for (var i = 0; i < S.levels.length; i++) if (('' + S.levels[i].dimension().location()).indexOf('moon') >= 0) S.moon = S.levels[i];
        if (S.moon) S.moon.setChunkForced(0, 0, true);
        say('moon level: ' + (S.moon ? S.moon.dimension().location() : 'none'));
        var types = BuiltInRegistries.ENTITY_TYPE.keySet().iterator();
        while (types.hasNext()) { var k = '' + types.next(); if (k.indexOf('lander') >= 0 || k.indexOf('rocket') >= 0) say('entity type ' + k); }
    }
    if (S.tick !== 120) return;

    // a real player needs a connection (teleports and packets): a Connection over an embedded channel
    function connect(pl) {
        var Connection = Java.type('net.minecraft.network.Connection'), PacketFlow = Java.type('net.minecraft.network.protocol.PacketFlow');
        var conn = new Connection(PacketFlow.SERVERBOUND);
        var f = Connection.class.getDeclaredField('channel');
        f.setAccessible(true);
        f.set(conn, new (Java.type('io.netty.channel.embedded.EmbeddedChannel'))());
        var Cookie = Java.type('net.minecraft.server.network.CommonListenerCookie');
        pl.connection = new (Java.type('net.minecraft.server.network.ServerGamePacketListenerImpl'))(server, conn, pl, Cookie.createInitial(pl.getGameProfile(), false));
    }
    var level = S.overworld;
    var p;
    step('real ServerPlayer view', function () {
        p = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), 'SwapTester'), ClientInformation.createDefault());
        p.setPos(4.5, 200, 4.5);
        connect(p);
        var view = Bridge.wrap(p);
        return view.getClass().getName() + ' (EntityPlayerMP subclass: ' + (view instanceof Java.type('legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP')) + ')';
    });
    var lander;
    step('lander', function () {
        var type = BuiltInRegistries.ENTITY_TYPE.get(Java.type('net.minecraft.resources.ResourceLocation').parse('galacticraftcore:lander'));
        lander = type.create(level);
        lander.setPos(4.5, 200, 4.5);
        level.addFreshEntity(lander);
        var ok = p.startRiding(lander, true);
        return 'mounted=' + ok + ' vehicle=' + p.getVehicle() + ' onGround=' + lander.onGround();
    });
    step('Shift in the air (lander ignores it)', function () {
        lander.setOnGround(false);
        var before = Runtime.dispatched(Slot.DISMOUNT), rides = Runtime.dispatched(Slot.RIDE);
        p.setShiftKeyDown(true);
        p.rideTick();
        return 'still riding=' + (p.getVehicle() !== null) + ' (expected true); RIDE dispatches +' + (Runtime.dispatched(Slot.RIDE) - rides)
            + ' DISMOUNT dispatches +' + (Runtime.dispatched(Slot.DISMOUNT) - before);
    });
    step('Shift on the ground (lander lets go)', function () {
        lander.setOnGround(true);
        p.setShiftKeyDown(true);
        p.rideTick();
        return 'still riding=' + (p.getVehicle() !== null) + ' (expected false)';
    });
    step('move in the overworld (override runs, no footprint)', function () {
        var n = Runtime.dispatched(Slot.MOVE);
        p.move(Java.type('net.minecraft.world.entity.MoverType').SELF, new (Java.type('net.minecraft.world.phys.Vec3'))(0.1, 0, 0.1));
        return 'MOVE dispatches +' + (Runtime.dispatched(Slot.MOVE) - n);
    });
    step('hurt goes through the override', function () {
        var n = Runtime.dispatched(Slot.HURT);
        var r = p.hurt(level.damageSources().generic(), 1.0);
        return 'HURT dispatches +' + (Runtime.dispatched(Slot.HURT) - n) + ' result=' + r;
    });
    step('spectator question goes through the override', function () {
        var n = Runtime.dispatched(Slot.SPECTATOR);
        var r = p.isSpectator();
        return 'SPECTATOR dispatches +' + (Runtime.dispatched(Slot.SPECTATOR) - n) + ' result=' + r;
    });
    step('knockback goes through the override', function () {
        var n = Runtime.dispatched(Slot.KNOCKBACK);
        p.knockback(0.4, 1.0, 0.0);
        return 'KNOCKBACK dispatches +' + (Runtime.dispatched(Slot.KNOCKBACK) - n);
    });
    step('Moon footprints', function () {
        if (!S.moon) return 'no Moon level in this server';
        var Vec3 = Java.type('net.minecraft.world.phys.Vec3'), MoverType = Java.type('net.minecraft.world.entity.MoverType');
        var Blocks = Java.type('micdoodle8.mods.galacticraft.core.GCBlocks');
        var moonBlock = Blocks.blockMoon;
        var BlockBasicMoon = Java.type('micdoodle8.mods.galacticraft.core.blocks.BlockBasicMoon');
        var turf = null;
        for (var m = 0; m < 16 && turf === null; m++) {
            var st = moonBlock.getStateFromMeta(m);
            if (('' + st.getValue(BlockBasicMoon.BASIC_TYPE_MOON)).toLowerCase().indexOf('turf') >= 0) turf = st;
        }
        if (turf === null) return 'no turf state';
        var q = new ServerPlayer(server, S.moon, new GameProfile(UUID.randomUUID(), 'MoonWalker'), ClientInformation.createDefault());
        connect(q);
        var legacyWorld = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(S.moon);
        var BlockPos = Java.type('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos');
        for (var x = 0; x < 6; x++) for (var z = 0; z < 6; z++) {
            legacyWorld.setBlockState(new BlockPos(x, 80, z), turf);
            legacyWorld.setBlockState(new BlockPos(x, 81, z), Java.type('legacyconnector.v1_12_2.net.minecraft.init.Blocks').AIR.getDefaultState());
        }
        q.setPos(1.5, 81.0, 1.5);
        q.setOnGround(true);
        var Tick = Java.type('micdoodle8.mods.galacticraft.core.tick.TickHandlerServer');
        var before = Tick.serverFootprintMap.size(), moves = Runtime.dispatched(Slot.MOVE);
        var view = Bridge.wrap(q);
        for (var i = 0; i < 12; i++) {
            q.setPos(1.5 + i * 0.3, 81.0, 1.5);
            q.setOnGround(true);
            q.move(MoverType.SELF, new Vec3(0.3, 0, 0));
        }
        var total = 0, it2 = Tick.serverFootprintMap.values().iterator();
        while (it2.hasNext()) { var byChunk = it2.next().values().iterator(); while (byChunk.hasNext()) total += byChunk.next().size(); }
        return 'view=' + view.getClass().getSimpleName() + ' MOVE dispatches +' + (Runtime.dispatched(Slot.MOVE) - moves) + ' footprint dimensions ' + before + ' -> ' + Tick.serverFootprintMap.size() + ', footprints ' + total;
    });
    var names = [];
    var vals = Slot.values();
    for (var j = 0; j < vals.length; j++) names.push(vals[j] + '=' + Runtime.dispatched(vals[j]));
    say('dispatch totals ' + names.join(' '));
})();
