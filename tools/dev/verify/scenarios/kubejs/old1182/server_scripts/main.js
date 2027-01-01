settings.logAddedRecipes = true
const lcParts = { iron: '#forge:ingots/iron' }
onEvent('recipes', event => {
  event.remove({ output: 'minecraft:stick' })
  event.replaceInput({ id: 'minecraft:piston' }, '#forge:cobblestone', 'minecraft:obsidian')
  event.shaped(Item.of('kubejs:lc_gear', 2), ['II', 'GG'], { I: lcParts.iron, G: 'minecraft:gold_ingot' }).id('kubejs:lc/gear')
  event.shapeless(Item.of('minecraft:diamond_sword', '{Damage:5,Enchantments:[{id:"minecraft:sharpness",lvl:2s}]}'), ['kubejs:lc_gear', 'minecraft:stick']).id('kubejs:lc/sword')
  event.smithing('minecraft:netherite_ingot', 'minecraft:iron_ingot', 'kubejs:lc_gear').id('kubejs:lc/smith')
  event.custom({ type: 'minecraft:smelting', ingredient: Ingredient.of('#forge:gems/diamond').toJson(), result: 'minecraft:coal', experience: 0.5, cookingtime: 90 }).id('kubejs:lc/custom')
})
onEvent('item.tags', event => { event.add('forge:gems/check', 'kubejs:lc_gear') })
onEvent('player.logged_in', event => { event.player.addTag('lc_logged_in') })
onEvent('block.loot_tables', event => { event.addSimpleBlock('minecraft:hay_block', 'minecraft:diamond') })
onEvent('server.datapack.high_priority', event => {
  event.addJson('kubejs:recipes/lc_event_file', { type: 'minecraft:stonecutting', ingredient: { item: 'minecraft:cobblestone' }, result: 'minecraft:gravel', count: 2 })
})
