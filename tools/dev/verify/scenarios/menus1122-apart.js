// Stacks that differ only in their data, shift-clicked in the game's own menus beside 1.12.2 mods, and a clicked /blockdata (menus1122-apart.txt).
var MA = (function () {
  var T = Java.type, S = T('net.minecraft.world.item.ItemStack'), I = T('net.minecraft.world.item.Items'), D = T('net.minecraft.core.component.DataComponents'), P = T('net.minecraft.core.BlockPos');
  var CHEST = new P(-3, 150, 3), said = 'nothing said';
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.getPlayerList().getPlayers().get(0), server.overworld())); } catch (x) { o = 'failed ' + x; } }); return o; }
  function client(f) { var o = ''; mc.executeBlocking(function () { try { o = String(f()); } catch (x) { o = 'failed ' + x; } }); return o; }
  // the same compass with another target, and the ore of the deep stone: to a recipe of an old mod they are one
  function compass(x, n) {
    var s = new S(I.COMPASS, n | 0);
    s.set(D.LODESTONE_TRACKER, new (T('net.minecraft.world.item.component.LodestoneTracker'))(T('java.util.Optional').of(T('net.minecraft.core.GlobalPos').of(T('net.minecraft.world.level.Level').NETHER, new P(x, 64, 0))), true));
    return s;
  }
  function name(s) {
    if (s.is(I.IRON_ORE)) return 'ore';
    if (s.is(I.DEEPSLATE_IRON_ORE)) return 'deep';
    var t = s.get(D.LODESTONE_TRACKER);
    return t == null ? '' + s.getItem() : 'to' + t.target().get().pos().getX();
  }
  return {
    // in the bag: two other compasses first, then one equal one; two deep ores first, then one ore. Where the clicks go: three equal compasses and three ores
    fill: function (a, b) {
      return on(function (p) {
        var v = p.getInventory(), m = p.containerMenu; v.clearContent();
        v.setItem(9, compass(7, 2)); v.setItem(10, compass(1, 1)); v.setItem(11, new S(I.DEEPSLATE_IRON_ORE, 2)); v.setItem(12, new S(I.IRON_ORE, 1));
        m.getSlot(a | 0).set(compass(1, 3)); m.getSlot(b | 0).set(new S(I.IRON_ORE, 3)); m.broadcastChanges();
        return 'filled ' + m.getClass().getSimpleName();
      });
    },
    open: function (x) { return on(function (p, l) { var at = new P(x | 0, 150, 3); p.openMenu(l.getBlockState(at).getMenuProvider(l, at)); return p.containerMenu.getClass().getSimpleName(); }); },
    bag: function () { return client(function () { mc.setScreen(new (T('net.minecraft.client.gui.screens.inventory.InventoryScreen'))(mc.player)); return 'open'; }); },
    close: function () { return client(function () { mc.player.closeContainer(); return 'closed'; }); },
    click: function (i) { return client(function () { mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, i | 0, 0, T('net.minecraft.world.inventory.ClickType').QUICK_MOVE, mc.player); return 'clicked ' + i; }); },
    // what the server and what the player's own game hold in the bag, and what is left where the clicks were
    bags: function (a, b) {
      function all(p) {
        var o = [], v = p.getInventory(), m = p.containerMenu;
        for (var i = 0; i < 36; i++) if (!v.getItem(i).isEmpty()) o.push(name(v.getItem(i)) + ' ' + v.getItem(i).getCount());
        return o.sort().join(', ') + ' left ' + (m.getSlot(a | 0).getItem().getCount() + m.getSlot(b | 0).getItem().getCount());
      }
      return on(all) + ' | ' + client(function () { return all(mc.player); });
    },
    // a mod's text with the old command, sent the old way
    say: function () {
      return on(function (p) {
        var X = 'legacyconnector.v1_12_2.net.minecraft.util.text.', CE = T(X + 'event.ClickEvent'), CA = T(X + 'event.ClickEvent$Action');
        var t = new (T(X + 'TextComponentString'))('[lock the chest]');
        t.getStyle().setClickEvent(new CE(CA.RUN_COMMAND, '/blockdata -3 150 3 {Lock:"mine"}'));
        T('org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122').wrap(p).sendMessage(t);
        return 'said';
      });
    },
    clickText: function () {
      return client(function () {
        said = 'no such text';
        mc.setScreen(new (T('net.minecraft.client.gui.screens.ChatScreen'))(''));
        mc.gui.getChat().allMessages.forEach(function (m) {
          m.content().toFlatList(T('net.minecraft.network.chat.Style').EMPTY).forEach(function (c) {
            if (c.getString() === '[lock the chest]') said = c.getStyle().getClickEvent().getValue() + ' clicked ' + mc.screen.handleComponentClicked(c.getStyle());
          });
        });
        return said;
      });
    },
    said: function () { return said; },
    lock: function () { return on(function (p, l) { return 'lock ' + l.getBlockEntity(CHEST).saveWithoutMetadata(l.registryAccess()).getString('Lock'); }); }
  };
})();
