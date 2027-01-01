ServerEvents.recipes(event => {
  event.remove({ output: 'minecraft:stick' })
  event.remove({ id: 'minecraft:ladder' })
  event.replaceInput({ id: 'minecraft:piston' }, '#forge:cobblestone', 'minecraft:obsidian')

  event.shaped(Item.of(LC_GEAR, 2), [' I ', 'IGI', ' I '], { I: '#forge:ingots/iron', G: Item.of('minecraft:gold_ingot') }).id(lcId('gear'))
  event.shapeless('4x minecraft:stick', ['#minecraft:planks', '#forge:dusts/redstone']).id(lcId('sticks'))
  event.shapeless(Item.of('minecraft:enchanted_book', '{StoredEnchantments:[{id:"minecraft:sharpness",lvl:3s}]}'), ['minecraft:book', 'minecraft:diamond']).id(lcId('book'))
  event.shapeless(Item.of('minecraft:diamond_sword', 1, { display: { Name: '{"text":"Old Sword"}' }, Enchantments: [{ id: 'minecraft:unbreaking', lvl: 2 }] }), ['minecraft:stick', LC_GEAR]).id(lcId('sword'))
  event.smelting('minecraft:diamond', LC_GEAR).xp(2).cookingTime(100).id(lcId('melt'))
  event.stonecutting('3x minecraft:stone_slab', 'minecraft:cobblestone').id(lcId('cut'))
  event.smithing('minecraft:netherite_ingot', 'minecraft:netherite_upgrade_smithing_template', LC_GEAR, 'minecraft:gold_ingot').id(lcId('smith'))
  global.lcShared.forEach(stone => { event.shapeless('minecraft:gravel', [stone, stone]).id(lcId('gravel_' + stone.split(':')[1])) })

  event.custom({
    type: 'minecraft:crafting_shapeless',
    ingredients: [{ item: 'minecraft:grass' }, { tag: 'forge:gems/diamond' }],
    result: { item: 'minecraft:emerald', count: 5 }
  }).id(lcId('custom'))
  event.recipes.minecraft.crafting_shapeless('minecraft:clay', ['minecraft:dirt', 'minecraft:water_bucket']).id(lcId('typed'))
  event.custom({ type: 'notinstalled:grinding', input: { item: 'minecraft:dirt' } }).id(lcId('absent'))
  event.shapeless('minecraft:sand', ['minecraft:gravel', 'minecraft:gravel']).id(lcId('after_absent'))
})
