events.listen('recipes', function (event) {
  event.remove({ output: 'minecraft:stick' })
  event.shaped(item.of('kubejs:lc_gear', 2), ['II', 'GG'], { I: '#forge:ingots/iron', G: 'minecraft:gold_ingot' }).id('kubejs:lc/gear')
  event.shapeless('minecraft:clay', ['minecraft:dirt', '#forge:gems/diamond']).id('kubejs:lc/clay')
})
