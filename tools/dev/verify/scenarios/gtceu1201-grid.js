// GregTech CEu 1.20.1's strict shapes (StrictShapedRecipe: the whole grid is compared slot by slot, tools stay in their corner) in every place that crafts
// (gtceu1201-grid.txt). Needs gtceu1201-drops.js for the list of recipes.
var GG = (function () {
  var T = Java.type, RL = T('net.minecraft.resources.ResourceLocation'), BP = T('net.minecraft.core.BlockPos'), BR = T('net.minecraft.core.registries.BuiltInRegistries');
  var S = T('net.minecraft.world.item.ItemStack'), CLICK = T('net.minecraft.world.inventory.ClickType'), BL = T('net.minecraft.world.level.block.Blocks');
  var TABLE = new BP(0, 149, 2), CRAFTER = new BP(4, 149, 2), ENDER = new BP(-3, 149, 2), strictId = null;
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.overworld(), server.getPlayerList().getPlayers().get(0))); } catch (x) { o = 'failed ' + x; } }); return o; }
  function onClient(f) { var o = ''; mc.executeBlocking(function () { try { o = String(f()); } catch (x) { o = 'failed ' + x; } }); return o; }
  function name(s) { return s.isEmpty() ? '-' : String(BR.ITEM.getKey(s.getItem())).replace('gtceu:', ''); }
  function holder(manager, id) {
    var out = null;
    manager.getRecipes().forEach(function (h) { var p = String(h.id()); if (out == null && p.indexOf('gtceu:') === 0 && p.endsWith('/' + id)) out = h; });
    if (out == null) throw 'no recipe ' + id;
    return out;
  }
  function strict(h) { return String(h.value().getClass().getName()).indexOf('StrictShapedRecipe') >= 0; }
  function laid(h) {
    var r = h.value(), w = r.getWidth(), t = r.getHeight(), g = r.getIngredients(), l = [];
    for (var i = 0; i < w * t; i++) { var a = g.get(i).getItems(); l.push(a.length ? a[0].copy() : S.EMPTY); }
    return { w: w, h: t, l: l };
  }
  function clear(menu, from, n) { for (var i = 0; i < n; i++) menu.getSlot(from + i).set(S.EMPTY); }
  function show(menu, from, n) { var o = []; for (var i = 0; i < n; i++) o.push(name(menu.getSlot(from + i).getItem())); return o.join(' '); }
  function open(level, player) {
    level.setBlockAndUpdate(TABLE, BL.CRAFTING_TABLE.defaultBlockState());
    player.openMenu(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
    return player.containerMenu;
  }
  // every place of a grid of n by n the recipe fits in: how many give a result
  function places(menu, n, h) {
    var g = laid(h), all = 0, good = 0;
    for (var y = 0; y + g.h <= n; y++) for (var x = 0; x + g.w <= n; x++) {
      clear(menu, 1, n * n);
      for (var i = 0; i < g.l.length; i++) menu.getSlot(1 + (y + Math.floor(i / g.w)) * n + x + i % g.w).set(g.l[i].copy());
      all++; if (!menu.getSlot(0).getItem().isEmpty()) good++;
    }
    clear(menu, 1, n * n);
    return good + ' OF ' + all;
  }
  return {
    // laid out, taken with a click: the result, then what is left in each of the nine slots, against the tools of the recipe
    take: function (id) {
      return on(function (level, player) {
        var h = holder(server.getRecipeManager(), id), g = laid(h), m = open(level, player), i, want = [];
        if (g.w !== 3 || g.h !== 3) return 'not three by three';
        clear(m, 1, 9);
        for (i = 0; i < 9; i++) { m.getSlot(1 + i).set(g.l[i].copy()); want.push(g.l[i].isDamageableItem() || g.l[i].hasCraftingRemainingItem() ? name(g.l[i]) : '-'); }
        var made = name(m.getSlot(0).getItem());
        m.clicked(0, 0, CLICK.PICKUP, player);
        var left = show(m, 1, 9), held = name(m.getCarried());
        m.setCarried(S.EMPTY); clear(m, 1, 9); player.closeContainer();
        return 'TOOK ' + held + ' of ' + made + ', tools ' + want.filter(function (x) { return x !== '-'; }).length + ', ' + (left === want.join(' ') ? 'left in place' : 'left ' + left + ' wanted ' + want.join(' ')) + (strict(h) ? ', strict' : ', free');
      });
    },
    // one column or row further the strict shape is another shape
    shifted: function (id) {
      return on(function (level, player) {
        var g = laid(holder(server.getRecipeManager(), id)), m = open(level, player), full = function (k) { return !g.l[k].isEmpty(); }, dx = 0, dy = 0, i;
        if (!full(2) && !full(5) && !full(8)) dx = 1; else if (!full(0) && !full(3) && !full(6)) dx = -1;
        else if (!full(6) && !full(7) && !full(8)) dy = 1; else if (!full(0) && !full(1) && !full(2)) dy = -1; else return 'no free edge';
        clear(m, 1, 9);
        for (i = 0; i < 9; i++) if (full(i)) m.getSlot(1 + i + dx + dy * 3).set(g.l[i].copy());
        var got = name(m.getSlot(0).getItem());
        clear(m, 1, 9); player.closeContainer();
        return 'SHIFTED gives ' + got;
      });
    },
    // the game's own rule for the other shapes: any corner, in the table and in the player's two by two
    corners: function () {
      return on(function (level, player) {
        var out = [], m = open(level, player), two = 0, seen = 0;
        server.getRecipeManager().getRecipes().forEach(function (h) {
          if (seen >= 40 || String(h.id()).indexOf('gtceu:shaped/') !== 0 || strict(h) || !h.value().getWidth || h.value().getWidth() > 2 || h.value().getHeight() > 2) return;
          var g = laid(h); if (g.l.some(function (s) { return s.isEmpty(); })) return;
          seen++;
          var a = places(m, 3, h).split(' OF '); if (a[0] !== a[1]) out.push(String(h.id()) + ' table ' + a.join(' OF '));
          var b = places(player.inventoryMenu, 2, h).split(' OF '); if (b[0] !== b[1]) out.push(String(h.id()) + ' hands ' + b.join(' OF ')); else two++;
        });
        player.closeContainer();
        return 'CORNERS ' + (out.length ? 'wrong ' + out.join('; ') : 'right') + ', recipes ' + seen + ', by hand ' + two;
      });
    },
    // the game's crafter, switched on by a redstone block: what it throws out
    crafter: function (id) {
      return on(function (level, player) {
        var g = laid(holder(server.getRecipeManager(), id));
        level.setBlockAndUpdate(CRAFTER, BL.CRAFTER.defaultBlockState());
        var be = level.getBlockEntity(CRAFTER);
        for (var i = 0; i < 9; i++) be.setItem(i, g.l[i].copy());
        level.setBlockAndUpdate(CRAFTER.below(), BL.REDSTONE_BLOCK.defaultBlockState());
        return 'crafter filled';
      });
    },
    crafted: function () {
      return on(function (level) {
        var o = [];
        level.getEntitiesOfClass(T('net.minecraft.world.entity.item.ItemEntity').class, new (T('net.minecraft.world.phys.AABB'))(CRAFTER).inflate(4)).forEach(function (e) { o.push(name(e.getItem())); });
        return 'CRAFTER threw ' + (o.sort().join(' ') || 'nothing');
      });
    },
    // Immersive Engineering's torch takes creosote out of a bucket: wool and bucket above three sticks, 'down' rows lower; the empty bucket stays where it was
    bucket: function (down) {
      return on(function (level, player) {
        var m = open(level, player), at = down * 3, put = function (slot, id) { var i = BR.ITEM.get(RL.parse(id)); m.getSlot(1 + at + slot).set(new S(i, 1)); return i; };
        clear(m, 1, 9);
        put(0, 'minecraft:white_wool'); var full = put(1, 'immersiveengineering:creosote_bucket'); put(3, 'minecraft:stick'); put(4, 'minecraft:stick'); put(5, 'minecraft:stick');
        if (full === T('net.minecraft.world.item.Items').AIR) return 'no creosote bucket';
        m.clicked(0, 0, CLICK.PICKUP, player);
        var held = m.getCarried().getCount() + ' ' + name(m.getCarried()), o = [];
        for (var i = 0; i < 9; i++) if (!m.getSlot(1 + i).getItem().isEmpty()) o.push(name(m.getSlot(1 + i).getItem()) + ' in ' + i);
        m.setCarried(S.EMPTY); clear(m, 1, 9); player.closeContainer();
        return 'TOOK ' + held + ', left ' + (o.join(', ') || 'nothing');
      });
    },
    // Ender IO's crafter: its pattern slots, its items, a capacitor and power
    enderFill: function (id) {
      return on(function (level) {
        var g = laid(holder(server.getRecipeManager(), id)), C = T('com.enderio.machines.common.blockentity.CrafterBlockEntity');
        level.setBlockAndUpdate(ENDER, BR.BLOCK.get(RL.parse('enderio:crafter')).defaultBlockState());
        var be = level.getBlockEntity(ENDER), inv = be.getInventory();
        for (var i = 0; i < 9; i++) inv.setStackInSlot(C.GHOST.get(i).getIndex(), g.l[i].copy());
        var shows = name(C.PREVIEW.getItemStack(inv));
        for (i = 0; i < 9; i++) inv.setStackInSlot(C.INPUT.get(i).getIndex(), g.l[i].copy());
        inv.setStackInSlot(be.getCapacitorSlot(), new S(BR.ITEM.get(RL.parse('enderio:octadic_capacitor'))));
        be.getEnergyStorage().setEnergyStored(100000);
        return 'ENDER shows ' + shows;
      });
    },
    enderState: function () {
      return on(function (level) {
        var be = level.getBlockEntity(ENDER), C = T('com.enderio.machines.common.blockentity.CrafterBlockEntity'), inv = be.getInventory(), e = be.getEnergyStorage(), i = [], g = [];
        for (var k = 0; k < 9; k++) { i.push(name(C.INPUT.get(k).getItemStack(inv))); g.push(name(C.GHOST.get(k).getItemStack(inv))); }
        return 'STATE slot ' + be.getCapacitorSlot() + ' has ' + name(be.getCapacitorItem()) + ', installed ' + be.isCapacitorInstalled() + ' ' + be.getCapacitorData() + ', can act ' + be.canAct() + ', stored ' + e.getEnergyStored() + ' of ' + e.getMaxEnergyStored() + ', use ' + e.getMaxEnergyUse()
          + ', items ' + i.join(' ') + ', pattern ' + g.join(' ') + ', out ' + name(C.OUTPUT.getItemStack(inv)) + ', ticks ' + level.shouldTickBlocksAt(ENDER) + ' frozen ' + server.tickRateManager().isFrozen();
      });
    },
    // the first two things the player holds, as the server and as the client has them
    held: function () {
      function two(p) { return p.getInventory().getItem(0).getComponentsPatch() + ' / ' + p.getInventory().getItem(1).getComponentsPatch(); }
      var s = on(function (level, player) { return two(player); }), c = onClient(function () { return two(mc.player); });
      return (s === c ? 'SAME ' + s : 'DIFFERENT server ' + s + ' client ' + c);
    },
    // GregTech writes a tool's harvest level into the stack when it is asked: now the server's stacks have it as well
    asked: function () {
      return on(function (level, player) {
        var I = T('com.gregtechceu.gtceu.api.item.IGTTool').class, n = 0;
        for (var i = 0; i < 9; i++) { var s = player.getInventory().getItem(i); if (I.isInstance(s.getItem())) { s.getItem().getTotalHarvestLevel(s); n++; } }
        player.containerMenu.broadcastFullState();
        return 'asked ' + n;
      });
    },
    enderTake: function () {
      return on(function (level) {
        var be = level.getBlockEntity(ENDER), C = T('com.enderio.machines.common.blockentity.CrafterBlockEntity'), inv = be.getInventory(), s = C.OUTPUT.getItemStack(inv), o = name(s);
        inv.setStackInSlot(C.OUTPUT.getIndex(), S.EMPTY);
        return 'ENDER made ' + o;
      });
    },
    // the player has the things and stands at the table
    ready: function (id) {
      return on(function (level, player) {
        level.setBlockAndUpdate(TABLE, BL.CRAFTING_TABLE.defaultBlockState());
        player.closeContainer(); player.getInventory().clearContent();
        laid(holder(server.getRecipeManager(), id)).l.forEach(function (s) { if (!s.isEmpty()) player.getInventory().add(s.copy()); });
        player.openMenu(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
        return 'ready';
      });
    },
    jei: function (id) {
      return onClient(function () {
        var R = T('mezz.jei.common.Internal').getJeiRuntime(), type = T('mezz.jei.api.constants.RecipeTypes').CRAFTING, h = holder(mc.level.getRecipeManager(), id);
        var M = R.getRecipeManager(), cat = M.getRecipeCategory(type), none = R.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
        var page = M.createRecipeLayoutDrawable(cat, h, none).orElse(null);
        if (page == null) return 'JEI has no page';
        var fill = R.getRecipeTransferManager().getRecipeTransferHandler(mc.player.containerMenu, cat).orElse(null);
        if (fill == null) return 'JEI has no handler';
        var no = fill.transferRecipe(mc.player.containerMenu, h, page.getRecipeSlotsView(), mc.player, false, true);
        return 'JEI ' + (no == null ? 'filled' : 'refused ' + no.getType());
      });
    },
    emi: function (id) {
      return onClient(function () {
        var h = holder(mc.level.getRecipeManager(), id), r = T('dev.emi.emi.api.EmiApi').getRecipeManager().getRecipe(h.id());
        if (r == null) return 'EMI has no recipe ' + h.id();
        var ok = T('dev.emi.emi.registry.EmiRecipeFiller').performFill(r, mc.screen, T('dev.emi.emi.api.recipe.handler.EmiCraftContext$Type').FILL_BUTTON, T('dev.emi.emi.api.recipe.handler.EmiCraftContext$Destination').NONE, 1);
        return 'EMI ' + (ok ? 'filled' : 'refused');
      });
    },
    // the nine slots and the result on the server against the recipe
    filled: function (id) {
      return on(function (level, player) {
        var g = laid(holder(server.getRecipeManager(), id)), m = player.containerMenu, want = g.l.map(name).join(' '), have = show(m, 1, 9);
        return 'GRID ' + (have === want ? 'as the recipe' : have + ' wanted ' + want) + ', gives ' + name(m.getSlot(0).getItem());
      });
    }
  };
})();
