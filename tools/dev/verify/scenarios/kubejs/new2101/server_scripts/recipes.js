const NEW = 'kubejs:lc_new'
ServerEvents.recipes(event => {
  event.remove({ output: 'minecraft:stick' })
  event.replaceInput({ id: 'minecraft:piston' }, 'minecraft:redstone', 'minecraft:obsidian')
  event.shaped(Item.of(NEW, 2), ['AA', 'AA'], { A: '#c:ingots/iron' }).id('kubejs:lc_new/shaped')
  event.shapeless('3x minecraft:stick', [Ingredient.of(['minecraft:dirt', 'minecraft:sand']), global.lcNew.stone]).id('kubejs:lc_new/shapeless')
  event.smelting('minecraft:diamond', NEW).xp(1).cookingTime(50).id('kubejs:lc_new/melt')
  event.custom({ type: 'minecraft:crafting_shapeless', ingredients: [{ item: NEW }], result: { id: 'minecraft:emerald', count: 4 } }).id('kubejs:lc_new/custom')
  event.recipes.minecraft.stonecutting('2x minecraft:stone_slab', 'minecraft:stone').id('kubejs:lc_new/cut')
  event.shapeless(Item.of('minecraft:diamond_sword').enchant('minecraft:sharpness', 2), ['minecraft:stick', NEW]).id('kubejs:lc_new/sword')
  event.forEachRecipe({ id: 'minecraft:chest' }, recipe => { console.info('seen ' + recipe.getOrCreateId()) })
})
ServerEvents.tags('item', event => {
  event.add('c:gems/new', NEW)
  event.remove('minecraft:planks', 'minecraft:oak_planks')
})
PlayerEvents.loggedIn(event => {
  let stack = Item.of('minecraft:apple', 3)
  event.player.addTag('lc_new_' + stack.count + '_' + stack.id.split(':')[1] + '_' + Text.of('x').string)
})
