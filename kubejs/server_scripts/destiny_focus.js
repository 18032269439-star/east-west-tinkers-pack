// 放置路径: kubejs/server_scripts/destiny_focus.js
// 说明: 六枚系别道印配方 + 蓝耗 -5%（2026-12-20 用户拍板①，Gemini 设计我方整合）。
// 蓝耗实现：PlayerEvents.changeMana 已对照 KubeJS Iron's Spells 6.5 jar 核实存在
// （ISSEvents.changeMana 与 PlayerEvents.changeMana 双入口，事件含
// getOldMana/getNewMana/setNewMana）。消耗法力（new<old）且佩戴同系道印时
// 返还消耗量的 5%。事件不带法术系别信息，故口径为「佩戴同系道印期间
// 一切法力消耗 -5%」，tooltip 已写清。

const FOCUS_RECIPES = [
  { id: 'kubejs:focus_metal', core: 'minecraft:iron_block' },
  { id: 'kubejs:focus_wood',  core: 'minecraft:oak_sapling' },
  { id: 'kubejs:focus_water', core: 'minecraft:packed_ice' },
  { id: 'kubejs:focus_fire',  core: 'minecraft:blaze_rod' },
  { id: 'kubejs:focus_earth', core: 'minecraft:deepslate' },
  { id: 'kubejs:focus_chaos', core: 'minecraft:ender_pearl' }
]

ServerEvents.recipes(event => {
  const frame = 'minecraft:gold_ingot'
  const jade = 'iss_magicfromtheeast:refined_jade_ingot'
  FOCUS_RECIPES.forEach(r => {
    if (![r.id, r.core, frame, jade].every(id => Item.exists(id))) {
      console.warn('[EastWest-Tinkers] 道印配方材料缺失，跳过: ' + r.id)
      return
    }
    event.shaped(r.id, [
      'ABA',
      'BCB',
      'ABA'
    ], {
      A: frame,
      B: jade,
      C: r.core
    }).id('modpack:destiny/' + r.id.split(':')[1])
  })
  console.info('[EastWest-Tinkers] destiny_focus.js 配方加载完成')
})

// 佩戴同系道印判定（与 startup_scripts/destiny_damage.js 同口径：副手或 Curios 护符槽）
function wearingFocusServer(p, school) {
  const focusId = 'kubejs:focus_' + school
  try {
    if (p.offHandItem && String(p.offHandItem.id) === focusId) return true
  } catch (e) {}
  try {
    const CuriosApi = Java.loadClass('top.theillusivec4.curios.api.CuriosApi')
    const opt = CuriosApi.getCuriosInventory(p).resolve()
    if (opt.isPresent()) {
      const handler = opt.get().getEquippedCurios()
      for (let i = 0; i < handler.getSlots(); i++) {
        const stack = handler.getStackInSlot(i)
        if (stack && !stack.isEmpty() && String(stack.id) === focusId) return true
      }
    }
  } catch (e) {}
  return false
}

PlayerEvents.changeMana(event => {
  const p = event.player
  if (!p || !p.persistentData.contains('destinySchool')) return
  const spent = event.oldMana - event.newMana
  if (spent <= 0) return // 只处理消耗，不处理回复
  const school = p.persistentData.getString('destinySchool')
  if (wearingFocusServer(p, school)) {
    event.newMana = event.newMana + spent * 0.05
  }
})
