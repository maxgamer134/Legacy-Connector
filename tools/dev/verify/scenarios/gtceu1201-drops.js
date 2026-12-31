// GregTech CEu 1.20.1 makes the drops of its ores and surface rocks, and its crafting recipes, in code that names data generation classes (gtceu1201-drops.txt).
// What each must be is read from the jar: MixinHelpers.generateGTDynamicLoot (ore: silk touch the ore, else one raw ore, and 0 to 1 stone dust, with Fortune up
// to 2, none with silk touch; rock: 3 to 5 tiny dusts, one more per level of Fortune at most) and the names in CraftingRecipeLoader.init.
var GD = (function () {
  var T = Java.type, RL = T('net.minecraft.resources.ResourceLocation'), BP = T('net.minecraft.core.BlockPos'), BR = T('net.minecraft.core.registries.BuiltInRegistries');
  var R = T('net.minecraft.core.registries.Registries'), E = T('net.minecraft.world.item.enchantment.Enchantments'), S = T('net.minecraft.world.item.ItemStack');
  var I = T('net.minecraft.world.item.Items'), B = T('net.minecraft.world.level.block.Block'), IN = T('net.minecraft.world.item.crafting.CraftingInput');
  var H = T('net.minecraft.world.InteractionHand');
  var ORE = 'gtceu:bauxite_ore', ROCK = 'gtceu:bauxite_indicator', RAW = 'gtceu:raw_bauxite', TINY = 'gtceu:tiny_bauxite_dust', STONE = 'gtceu:stone_dust';
  var ids = [
    'small_wooden_pipe', 'normal_wooden_pipe', 'large_wooden_pipe', 'small_treated_wooden_pipe', 'normal_treated_wooden_pipe',
    'large_treated_wooden_pipe', 'programmed_circuit', 'item_filter', 'fluid_filter_lapis', 'fluid_filter_lazurite', 'fluid_filter_sodalite',
    'tag_filter_olivine', 'tag_filter_emerald', 'fluid_tag_filter', 'item_smart_filter_olivine', 'plank_to_wooden_shape', 'wooden_shape_brick',
    'compressed_coke_clay', 'fireclay_dust', 'coke_oven_brick', 'fireclay_brick', 'wrought_iron_nugget', 'nugget_disassembling_iron',
    'treated_wood_planks', 'rubber_ring', 'silicone_rubber_ring', 'styrene_rubber_ring', 'iron_magnetic_stick', 'component_grinder_diamond',
    'component_grinder_tungsten', 'minecart_wheels_iron', 'minecart_wheels_steel', 'nano_saber', 'solar_panel_basic', 'solar_panel_ulv',
    'solar_panel_lv', 'universal_fluid_cell', 'universal_fluid_cell_revert', 'blacklight', 'filter_casing', 'filter_casing_sterile', 'shape_empty',
    'shape_extruder_bottle', 'shape_extruder_gear', 'shape_extruder_block', 'shape_extruder_pipe_huge', 'shape_extruder_pipe_large',
    'shape_extruder_pipe_normal', 'shape_extruder_pipe_small', 'shape_extruder_pipe_tiny', 'shape_extruder_wire', 'shape_extruder_ingot',
    'shape_extruder_cell', 'shape_extruder_ring', 'shape_extruder_bolt', 'shape_extruder_rod', 'shape_extruder_plate', 'shape_extruder_gear_small',
    'shape_extruder_foil', 'shape_extruder_rotor', 'shape_mold_pill', 'shape_mold_rotor', 'shape_mold_gear_small', 'shape_mold_name', 'shape_mold_anvil',
    'shape_mold_cylinder', 'shape_mold_nugget', 'shape_mold_block', 'shape_mold_ball', 'shape_mold_ingot', 'shape_mold_bottle', 'shape_mold_gear',
    'shape_mold_plate', 'shape_mold_pipe_huge', 'shape_mold_pipe_large', 'shape_mold_pipe_normal', 'shape_mold_pipe_small', 'shape_mold_pipe_tiny',
    'nightvision_goggles', 'fluid_jetpack', 'electric_jetpack', 'electric_jetpack_advanced', 'nano_helmet', 'nano_chestplate', 'nano_leggings',
    'nano_boots', 'nano_chestplate_advanced', 'gravitation_engine', 'face_mask', 'rubber_gloves', 'powderbarrel', 'gtceu:crafting/facade_cover'];
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.overworld(), server.getPlayerList().getPlayers().get(0))); } catch (x) { o = 'failed ' + x; } }); return o; }
  function tool(level, what, by) {
    var s = new S(I.NETHERITE_PICKAXE);
    if (what) s.enchant(level.registryAccess().registryOrThrow(R.ENCHANTMENT).getHolderOrThrow(what), by);
    return s;
  }
  function name(s) { return String(BR.ITEM.getKey(s.getItem())); }
  function block(id) { if (!BR.BLOCK.containsKey(RL.parse(id))) throw 'no block ' + id; return BR.BLOCK.get(RL.parse(id)); }
  // what n breaks give: per item the least and the most of one break
  function rolls(level, player, id, pick, n) {
    var st = block(id).defaultBlockState(), all = {}, i;
    for (i = 0; i < n; i++) {
      var one = {};
      B.getDrops(st, level, new BP(0, 149, 4), null, player, pick).forEach(function (s) { if (!s.isEmpty()) one[name(s)] = (one[name(s)] || 0) + s.getCount(); });
      for (var k in one) (all[k] = all[k] || []).push(one[k]);
    }
    return Object.keys(all).sort().map(function (k) { var a = all[k]; return k + ' ' + Math.min.apply(null, a) + '..' + Math.max.apply(null, a) + ' in ' + a.length; }).join(', ') || 'nothing';
  }
  function found(manager, id) {
    var out = null;
    manager.getRecipes().forEach(function (h) { var p = String(h.id()); if (out == null && (p === id || p.indexOf('gtceu:') === 0 && (p.substring(6) === id || p.endsWith('/' + id)))) out = h; });
    return out;
  }
  function grid(r) {
    var w = r.getWidth ? r.getWidth() : 3, h = r.getHeight ? r.getHeight() : 3, l = new (T('java.util.ArrayList'))(), g = r.getIngredients();
    for (var i = 0; i < w * h; i++) { var a = i < g.size() ? g.get(i).getItems() : []; l.add(a.length ? a[0].copy() : S.EMPTY); }
    return { w: w, h: h, l: l };
  }
  return {
    ore: function (what) {
      return on(function (level, player) {
        return 'ORE ' + rolls(level, player, ORE, tool(level, what === 'silk' ? E.SILK_TOUCH : what === 'fortune' ? E.FORTUNE : null, what === 'silk' ? 1 : 100), 60);
      });
    },
    rock: function (what) {
      return on(function (level, player) { return 'ROCK ' + rolls(level, player, ROCK, tool(level, what === 'fortune' ? E.FORTUNE : null, 100), 60); });
    },
    // three ores in a row: broken by the player with a plain, a silk touch and a fortune pickaxe; what lies there afterwards
    place: function () {
      return on(function (level) {
        [-3, 0, 3].forEach(function (x) { level.setBlockAndUpdate(new BP(x, 149, 4), block(ORE).defaultBlockState()); });
        level.setBlockAndUpdate(new BP(6, 149, 4), block(ROCK).defaultBlockState());
        return 'placed';
      });
    },
    dig: function () {
      return on(function (level, player) {
        var out = [];
        [[-3, null, 0], [0, E.SILK_TOUCH, 1], [3, E.FORTUNE, 100], [6, null, 0]].forEach(function (d) {
          player.setItemInHand(H.MAIN_HAND, tool(level, d[1], d[2]));
          player.gameMode.destroyBlock(new BP(d[0], 149, 4));
          var here = [];
          level.getEntitiesOfClass(T('net.minecraft.world.entity.item.ItemEntity').class, new (T('net.minecraft.world.phys.AABB'))(d[0] - 1, 148, 3, d[0] + 2, 151, 6)).forEach(function (e) {
            here.push(name(e.getItem()).substring(6)); e.setNeverPickUp(); e.setDeltaMovement(0, 0, 0); });
          out.push(here.sort().join('+') || 'nothing');
        });
        return 'DUG ' + out.join(' | ');
      });
    },
    recipes: function () {
      return on(function (level) {
        var m = server.getRecipeManager(), miss = [];
        ids.forEach(function (id) { if (found(m, id) == null) miss.push(id); });
        return 'RECIPES ' + (ids.length - miss.length) + ' OF ' + ids.length + (miss.length ? ' missing ' + miss.join(' ') : '');
      });
    },
    // every one of them that is a crafting recipe with ingredients: laid out as it says, it matches and gives something
    made: function () {
      return on(function (level) {
        var m = server.getRecipeManager(), CT = T('net.minecraft.world.item.crafting.RecipeType').CRAFTING, n = 0, bad = [];
        ids.forEach(function (id) {
          var h = found(m, id);
          if (h == null || h.value().getType() !== CT || h.value().getIngredients().isEmpty()) return;
          n++;
          try {
            var g = grid(h.value()), input = IN.of(g.w, g.h, g.l);
            if (!h.value().matches(input, level) || h.value().assemble(input, level.registryAccess()).isEmpty()) bad.push(id);
          } catch (x) { bad.push(id + ' ' + x); }
        });
        return 'MADE ' + (n - bad.length) + ' OF ' + n + (bad.length ? ' not ' + bad.join('; ') : '');
      });
    },
    types: function () {
      return on(function () {
        var n = {};
        server.getRecipeManager().getRecipes().forEach(function (h) { if (String(h.id()).indexOf('gtceu:') === 0) { var t = String(h.value().getType()); n[t] = (n[t] || 0) + 1; } });
        return 'TYPES ' + Object.keys(n).sort().map(function (k) { return k + ' ' + n[k]; }).join(', ');
      });
    },
    table: function (id) {
      return on(function (level, player) {
        var p = new BP(0, 149, 2);
        level.setBlockAndUpdate(p, T('net.minecraft.world.level.block.Blocks').CRAFTING_TABLE.defaultBlockState());
        player.openMenu(level.getBlockState(p).getMenuProvider(level, p));
        var h = found(server.getRecipeManager(), id);
        if (h == null) return 'TABLE no recipe';
        var g = grid(h.value());
        for (var y = 0; y < g.h; y++) for (var x = 0; x < g.w; x++) player.containerMenu.getSlot(1 + y * 3 + x).set(g.l.get(y * g.w + x));
        return 'TABLE ' + name(player.containerMenu.getSlot(0).getItem());
      });
    }
  };
})();
