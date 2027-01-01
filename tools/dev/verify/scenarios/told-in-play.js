// What mods are told in a running game (told-in-play.txt): a listener beside the mods' own writes down what came.
var TP = (function () {
  var T = Java.type, L = 'legacyconnector.v1_12_2.net.minecraftforge.', F = L + 'fml.common.eventhandler.';
  var told = [], MC = T('net.minecraft.client.Minecraft').getInstance(), HAND = T('net.minecraft.world.InteractionHand').MAIN_HAND;
  function named(n) { return T('java.lang.Class').forName(n, true, T(L + 'common.MinecraftForge').class.getClassLoader()); }
  function open(c, n) { var f = c.getDeclaredField(n); f.setAccessible(true); return f; }
  function hear(event, what) {
    var made = named(F + 'ListenerList').getDeclaredConstructor(T('java.lang.Class').class);
    made.setAccessible(true);
    var bus = T(L + 'common.MinecraftForge').EVENT_BUS;
    made.newInstance(named(L + event)).register(open(named(F + 'EventBus'), 'busID').getInt(bus), T(F + 'EventPriority').LOWEST, function (e) {
      try { var said = what(e); if (said != null) told.push(said); } catch (x) { told.push('FAILED ' + x); }
    });
  }
  hear('event.entity.player.AdvancementEvent', function (e) { return e.getAdvancement().getDisplay() == null ? 'without a display ' + e.getAdvancement().getId() : null; });
  hear('event.world.BlockEvent$NeighborNotifyEvent', function (e) { return e.getPos().getY() == 160 ? 'notice ' + e.getState().getBlock().getRegistryName() + ' observers ' + e.getForceRedstoneUpdate() : null; });
  hear('event.entity.player.ArrowLooseEvent', function (e) { var held = e.getEntityPlayer().getHeldItemMainhand(); return 'loose held ' + (e.getBow() === held) + ' ' + e.getBow().getItem().getRegistryName(); });
  hear('client.event.GuiScreenEvent$PotionShiftEvent', function (e) { return 'shift'; });
  function on(run) { return server.submit(new (T('java.util.function.Supplier'))({ get: function () { try { return '' + run(server.getPlayerList().getPlayers().get(0)); } catch (x) { return 'FAILED ' + x; } } })).join(); }
  // a command a mod looks up by name and runs itself
  function said(run) { try { run(); return 'found'; } catch (x) { return x.getMessage ? 'refused ' + x.getMessage() : 'FAILED ' + x; } }
  return {
    clear: function () { told.length = 0; return 'cleared'; },
    told: function (word) { var n = {}, out = []; for (var i = 0; i < told.length; i++) if (told[i].indexOf(word) == 0 || told[i].indexOf('FAILED') == 0) n[told[i]] = (n[told[i]] || 0) + 1; for (var k in n) out.push(k + ' x' + n[k]); return word + ': ' + out.join(', '); },
    on: on,
    test1122: function () {
      return on(function () {
        var s = T(L + 'fml.common.FMLCommonHandler').instance().getMinecraftServerInstance(), c = s.getCommandManager().getCommands().get('testforblock'), A = T('java.lang.String[]');
        return 'same ' + said(function () { c.execute(s, s, Java.to(['0', '150', '0', 'minecraft:gold_block'], A)); }) + ', other ' + said(function () { c.execute(s, s, Java.to(['0', '150', '0', 'minecraft:stone'], A)); });
      });
    },
    test1710: function () {
      return on(function () {
        var s = T('legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer').getServer(), c = s.getCommandManager().getCommands().get('testforblock'), A = T('java.lang.String[]');
        return 'same ' + said(function () { c.processCommand(s, Java.to(['0', '150', '0', 'minecraft:gold_block'], A)); }) + ', other ' + said(function () { c.processCommand(s, Java.to(['0', '150', '0', 'minecraft:stone'], A)); });
      });
    },
    // Ender IO makes grains of infinity where a fire on bedrock went out; it knows of both only from the notices
    grains: function () {
      return on(function (p) {
        var n = 0, all = p.serverLevel().getAllEntities().iterator();
        while (all.hasNext()) { var e = all.next(); if (e instanceof T('net.minecraft.world.entity.item.ItemEntity') && /^enderio:/.test('' + T('net.minecraft.core.registries.BuiltInRegistries').ITEM.getKey(e.getItem().getItem()))) n += e.getItem().getCount(); }
        return 'grains ' + n;
      });
    },
    set: function () { return on(function (p) { return 'set ' + p.serverLevel().setBlock(new (T('net.minecraft.core.BlockPos'))(0, 160, 3), T('net.minecraft.world.level.block.Blocks').STONE.defaultBlockState(), 3); }); },
    inventory: function () { MC.setScreen(new (T('net.minecraft.client.gui.screens.inventory.InventoryScreen'))(MC.player)); return 'open'; }
  };
})();
