// What a world of the loaded mods can never show: one "REACH <kind> <mod> <reachable> of <all> | <names that are not>" line per mod and kind.
// Runs once on a server (tools/dev/verify/reach.sh). A name in the list is a question, not a fault: many mods keep things for commands or for their own code.
(function () {
  var J = Java.type, R = J('net.minecraft.core.registries.Registries'), B = J('net.minecraft.core.registries.BuiltInRegistries'), TagKey = J('net.minecraft.tags.TagKey');
  var access = server.registryAccess(), out = [], notes = [];
  function each(it, f) { it = it.iterator(); while (it.hasNext()) f(it.next()); }
  function key(h) { var k = h.unwrapKey(); return k.isPresent() ? String(k.get().location()) : null; }
  function report(kind, ids, can) {
    var by = {};
    each(ids, function (id) {
      id = String(id);
      var i = id.indexOf(':'), m = id.substring(0, i), n = id.substring(i + 1);
      if (m === 'minecraft' || m === 'neoforge' || m === 'c') return;
      var b = by[m] || (by[m] = { all: 0, ok: 0, no: [] });
      b.all++;
      if (can[id]) b.ok++; else b.no.push(n);
    });
    Object.keys(by).sort().forEach(function (m) {
      var b = by[m];
      if (!b.no.length) { out.push('REACH ' + kind + ' ' + m + ' ' + b.ok + ' of ' + b.all); return; }
      for (var i = 0; i < b.no.length; i += 120) out.push('REACH ' + kind + ' ' + m + ' ' + b.ok + ' of ' + b.all + ' | ' + b.no.slice(i, i + 120).join(' '));
    });
  }
  function part(name, f) { try { f(); } catch (e) { out.push('REACH-ERROR ' + name + ' ' + e); } }

  var biomeOk = {}, structureOk = {}, featureOk = {}, mobOk = {}, typeOk = {}, itemOk = {}, biomes = access.registryOrThrow(R.BIOME);
  part('biome', function () {
    var overworld = null;
    each(server.getAllLevels(), function (l) {
      var n = 0;
      each(l.getChunkSource().getGenerator().getBiomeSource().possibleBiomes(), function (h) { var k = key(h); if (k) { biomeOk[k] = true; n++; } });
      var type = l.dimensionTypeRegistration().unwrapKey();
      if (type.isPresent()) typeOk[String(type.get().location())] = true;
      notes.push(String(l.dimension().location()) + '=' + n);
    });
    each(J('org.kylebeep.legacyconnector.core.worldgen.BiomePlacement').entries(), function (e) {
      biomeOk[String(e.biome().location())] = true;
      if (e.hill() !== null) biomeOk[String(e.hill().location())] = true;
    });
    report('biome', biomes.keySet(), biomeOk);
    report('dimension_type', access.registryOrThrow(R.DIMENSION_TYPE).keySet(), typeOk);
  });
  part('biome contents', function () {
    var cats = Java.from(J('net.minecraft.world.entity.MobCategory').values());
    each(biomes.holders(), function (h) {
      if (!biomeOk[key(h)]) return;
      var b = h.value();
      each(b.getGenerationSettings().features(), function (set) { each(set, function (f) { var k = key(f); if (k) featureOk[k] = true; }); });
      cats.forEach(function (c) { each(b.getMobSettings().getMobs(c).unwrap(), function (s) { mobOk[String(B.ENTITY_TYPE.getKey(s.type))] = true; }); });
    });
    report('placed_feature', access.registryOrThrow(R.PLACED_FEATURE).keySet(), featureOk);
  });
  part('structure', function () {
    each(server.getAllLevels(), function (l) {
      each(l.getChunkSource().getGeneratorState().possibleStructureSets(), function (set) {
        each(set.value().structures(), function (e) {
          var s = e.structure(), k = key(s), any = false;
          if (!k || structureOk[k] || e.weight() <= 0) return;
          each(s.value().biomes(), function (b) { if (!any && biomeOk[key(b)]) any = true; });
          if (!any) return;
          structureOk[k] = true;
          each(s.value().spawnOverrides().values(), function (o) { each(o.spawns().unwrap(), function (d) { mobOk[String(B.ENTITY_TYPE.getKey(d.type))] = true; }); });
        });
      });
    });
    report('structure', access.registryOrThrow(R.STRUCTURE).keySet(), structureOk);
  });
  part('mob', function () {
    var mobs = new (J('java.util.ArrayList'))(), MISC = J('net.minecraft.world.entity.MobCategory').MISC;
    each(B.ENTITY_TYPE, function (t) { if (t.getCategory() !== MISC) mobs.add(B.ENTITY_TYPE.getKey(t)); });
    report('mob_natural_spawn', mobs, mobOk);
  });
  // what old mods asked for: a mob on a biome's list (addSpawn, or the list itself) that no biome of the world holds is a fault of the layer or a biome nobody reaches
  part('spawn_asked', function () {
    var asked = {}, ids = new (J('java.util.ArrayList'))();
    function ask(type, biome) {
      if (type === null) return;
      var id = String(B.ENTITY_TYPE.getKey(type));
      if (!asked[id]) { asked[id] = {}; ids.add(id); }
      asked[id][biome] = true;
    }
    function lists(biome, name, types, info) {
      types.forEach(function (t) {
        var l = null;
        try { l = biome.getSpawnableList(t); } catch (e) {}
        if (l !== null) each(l, function (s) { if (s !== null && s.itemWeight > 0 && s.entityClass !== null) { var i = info(s.entityClass); if (i !== null) ask(i.type(), name); } });
      });
    }
    part('spawn_asked 1.7.10', function () {
      var P = 'org.kylebeep.legacyconnector.v1_7_10.', L = 'legacyconnector.v1_7_10.', H = J(P + 'entity.LegacyHosts'), info = function (c) { return H.info(c); };
      each(J(L + 'cpw.mods.fml.common.registry.EntityRegistry')['mcc$spawns'](), function (s) {
        var i = info(s.entityClass());
        if (i !== null && s.weight() > 0) each(s.biomes(), function (b) { if (b !== null) ask(i.type(), String(b.biomeName)); });
      });
      Java.from(J(L + 'net.minecraft.world.biome.BiomeGenBase').getBiomeGenArray()).forEach(function (b) {
        if (b !== null) lists(b, String(b.biomeName), Java.from(J(L + 'net.minecraft.entity.EnumCreatureType').values()), info);
      });
    });
    part('spawn_asked 1.12.2', function () {
      var P = 'org.kylebeep.legacyconnector.v1_12_2.', H = J(P + 'entity.Hosts1122');
      each(J(P + 'bridge.Registries1122').BIOMES.getValues(), function (b) {
        lists(b, String(b.getRegistryName()), Java.from(J('legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType').values()), function (c) { return H.info(c); });
      });
    });
    report('spawn_asked', ids, mobOk);
    Object.keys(asked).sort().forEach(function (id) { if (!mobOk[id]) out.push('REACH-ASKED ' + id + ' for ' + Object.keys(asked[id]).slice(0, 12).join(', ')); });
  });
  part('enchantment', function () {
    var T = J('net.minecraft.tags.EnchantmentTags'), tags = [T.IN_ENCHANTING_TABLE, T.ON_RANDOM_LOOT, T.TRADEABLE, T.TREASURE, T.NON_TREASURE], ok = {}, reg = access.registryOrThrow(R.ENCHANTMENT);
    each(reg.holders(), function (h) { tags.forEach(function (t) { if (h.is(t)) ok[key(h)] = true; }); });
    report('enchantment', reg.keySet(), ok);
  });
  part('potion', function () {
    var ok = {}, custom = 0;
    each(server.potionBrewing().getRecipes(), function (r) { custom++; });
    each(B.POTION.holders(), function (h) { if (server.potionBrewing().isBrewablePotion(h)) ok[key(h)] = true; });
    report('potion', B.POTION.keySet(), ok);
    notes.push('brewing recipes of mods=' + custom);
  });
  part('painting', function () {
    var reg = access.registryOrThrow(R.PAINTING_VARIANT), ok = {}, t = J('net.minecraft.tags.PaintingVariantTags').PLACEABLE;
    each(reg.holders(), function (h) { if (h.is(t)) ok[key(h)] = true; });
    report('painting', reg.keySet(), ok);
  });
  part('villager', function () {
    var ok = {}, trades = J('net.minecraft.world.entity.npc.VillagerTrades').TRADES, pois = [];
    each(B.POINT_OF_INTEREST_TYPE.holders(), function (h) { pois.push(h); });
    each(B.VILLAGER_PROFESSION, function (p) {
      var has = false, tr = trades.get(p);
      pois.forEach(function (h) { if (!has && p.acquirableJobSite().test(h)) has = true; });
      if (has && tr !== null && !tr.isEmpty()) ok[String(B.VILLAGER_PROFESSION.getKey(p))] = true;
    });
    report('villager_profession', B.VILLAGER_PROFESSION.keySet(), ok);
  });
  part('recipe', function () {
    var ok = {};
    each(server.getRecipeManager().getRecipes(), function (r) {
      var t = B.RECIPE_TYPE.getKey(r.value().getType());
      if (t !== null) ok[String(t)] = true;
      try { var s = r.value().getResultItem(access); if (s !== null && !s.isEmpty()) itemOk[String(B.ITEM.getKey(s.getItem()))] = true; } catch (e) {}
    });
    report('recipe_type', B.RECIPE_TYPE.keySet(), ok);
  });
  part('item', function () {
    var files = 0, id = /"([a-z0-9_.-]+:[a-z0-9_.\/-]+)"/g;
    ['loot_table', 'loot_modifiers'].forEach(function (dir) {
      each(server.getResourceManager().listResources(dir, function (p) { return String(p.getPath()).endsWith('.json'); }).values(), function (res) {
        var s = res.open(), text = String(new (J('java.lang.String'))(s.readAllBytes(), 'UTF-8')), m;
        s.close(); files++;
        while ((m = id.exec(text)) !== null) itemOk[m[1]] = true;
      });
    });
    var Tabs = J('net.minecraft.world.item.CreativeModeTabs'), shown = 0;
    try { Tabs.tryRebuildTabContents(server.getWorldData().enabledFeatures(), true, access); } catch (e) { out.push('REACH-ERROR tabs ' + e); }
    each(Tabs.allTabs(), function (t) { each(t.getDisplayItems(), function (s) { shown++; itemOk[String(B.ITEM.getKey(s.getItem()))] = true; }); });
    notes.push('loot files=' + files + ' stacks in tabs=' + shown);
    report('item', B.ITEM.keySet(), itemOk);
  });
  out.push('REACH-WORLD ' + notes.join(', '));
  out.push('REACH-DONE');
  out.forEach(function (l) { log.info(l); });
  return out.join('\n') + '\n';
})();
