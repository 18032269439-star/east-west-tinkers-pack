// 放置路径: kubejs/startup_scripts/destiny_damage.js
// 说明: 命格伤害结算。必须放在 startup 脚本:
// - ForgeEvents 绑定只在 startup 脚本注册（server 脚本里未定义，实测报错）
// - KubeJS 2001.6.5 的 EntityEvents.hurt 事件 damage 只读（无 setter），改不了伤害
// 改走 Forge 的 LivingHurtEvent，event.amount 可写；伤害类型 ID 从
// source.type().unwrapKey().location() 取（原草稿 source.type().toString()
// 拿不到 "kubejs:xxx_magic" 形式的 ID）。
// 数值与 server_scripts/destiny_stone_logic.js 的 TIER_META 保持一致，改一处要同步另一处。

const DESTINY_TIER_META = [
  { elemBuff: 0.10, elemNerf: -0.10, chaosBuff: 0.10 }, // 普通
  { elemBuff: 0.30, elemNerf: -0.20, chaosBuff: 0.12 }, // 卓越
  { elemBuff: 0.60, elemNerf: -0.35, chaosBuff: 0.16 }, // 史诗
  { elemBuff: 1.00, elemNerf: -0.50, chaosBuff: 0.20 }  // 极致
]

// 伤害类型 -> 命格系别映射表
// 1) 自定义 6 系（kubejs:<系>_magic，暂无法术产生，预留）
// 2) Iron's Spells 原生 9 系（2026-12-18 对照铁魔法 3.16.4 jar 的
//    data/irons_spellbooks/damage_type/ 逐一核实，9 个 ID 全部存在）
// 3) 东方秘术自有伤害类型（对照 iss_magicfromtheeast 1.1.3 jar 核实，共 6 种；
//    pendant_reflect 是玉佩反弹伤害，不映射，免得命格放大反弹）
//    魂灵系 -> 混沌（类同邪术/鲜血/末影）；两仪（阴阳调和）-> 土（居中调和）。
//    此为语义映射，用户可改。
const DESTINY_DAMAGE_TYPE_TO_SCHOOL = {
  'kubejs:metal_magic': 'metal',
  'kubejs:wood_magic':  'wood',
  'kubejs:water_magic': 'water',
  'kubejs:fire_magic':  'fire',
  'kubejs:earth_magic': 'earth',
  'kubejs:chaos_magic': 'chaos',

  'irons_spellbooks:lightning_magic': 'metal',  // 雷霆 -> 金
  'irons_spellbooks:holy_magic':      'metal',  // 圣光 -> 金
  'irons_spellbooks:nature_magic':    'wood',   // 自然 -> 木
  'irons_spellbooks:ice_magic':       'water',  // 寒冰 -> 水
  'irons_spellbooks:fire_magic':      'fire',   // 烈焰 -> 火
  'irons_spellbooks:evocation_magic': 'earth',  // 唤魔 -> 土
  'irons_spellbooks:ender_magic':     'chaos',  // 末影 -> 混沌
  'irons_spellbooks:blood_magic':     'chaos',  // 鲜血 -> 混沌
  'irons_spellbooks:eldritch_magic':  'chaos',  // 邪术 -> 混沌

  'iss_magicfromtheeast:spirit_magic':       'chaos', // 魂灵系法术
  'iss_magicfromtheeast:soul_damage':        'chaos', // 灵魂伤害
  'iss_magicfromtheeast:soul_weapons_bonus': 'chaos', // 魂灵武器附加伤害
  'iss_magicfromtheeast:spirit_arrow':       'chaos', // 魂灵箭
  'iss_magicfromtheeast:symmetry_magic':     'earth'  // 两仪系法术
}

// 五行克制环（2026-12-20 用户拍板①纯倍率微叠加，Gemini 设计我方整合）：
// 金克木、木克土、土克水、水克火、火克金；混沌对全系中性。
// 判定方向：命格系别克制所施法术系别 ×1.20；法术系别克制命格系别 ×0.85。
const WUXING_BEATS = { metal: 'wood', wood: 'earth', earth: 'water', water: 'fire', fire: 'metal' }

// 佩戴同系道印判定：副手或 Curios 护符槽（Curios 本体在包内 5.14.1，
// KubeJS 无 curios 绑定，走 Java 互操作 CuriosApi.getCuriosInventory）。
function wearingFocus(p, school) {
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

// 调试开关: true 时玩家造成未映射的魔法伤害会在控制台打印伤害类型 ID
const DESTINY_DEBUG_LOG_UNMAPPED_DAMAGE = false

ForgeEvents.onEvent('net.minecraftforge.event.entity.living.LivingHurtEvent', event => {
  const attacker = event.source.player
  if (!attacker) return
  if (!attacker.persistentData.contains('destinySchool')) return

  const key = event.source.type().unwrapKey()
  if (!key.isPresent()) return
  const dmgTypeId = key.get().location().toString()
  const castSchool = DESTINY_DAMAGE_TYPE_TO_SCHOOL[dmgTypeId]
  if (!castSchool) {
    if (DESTINY_DEBUG_LOG_UNMAPPED_DAMAGE && dmgTypeId.includes('magic')) {
      console.info(`[Destiny] 未映射伤害类型: ${dmgTypeId}`)
    }
    return
  }

  const chosen = attacker.persistentData.getString('destinySchool')
  const tier = DESTINY_TIER_META[attacker.persistentData.getInt('destinyTier')] || DESTINY_TIER_META[0]

  let mult = 1.0
  if (chosen === 'chaos') {
    if (castSchool === 'chaos') {
      mult += tier.chaosBuff
    }
  } else {
    if (castSchool === chosen) {
      mult += tier.elemBuff
    } else {
      mult += tier.elemNerf
    }
  }

  // 风后奇门·定中宫：阵法展开时解除异系减伤惩罚（mult<1 抬回 1，
  // 本系增伤照常保留）。qimenActive 由 qimen_logic.js 同时写 KubeJS
  // persistentData 与 Forge 原生 persistentData 顶层，两处都读。
  if (mult < 1.0) {
    let qimenActive = false
    try { qimenActive = attacker.persistentData.getBoolean('qimenActive') } catch (e) {}
    if (!qimenActive) {
      try { qimenActive = attacker.getPersistentData().getBoolean('qimenActive') } catch (e) {}
    }
    if (qimenActive) mult = 1.0
  }

  // 五行克制（定中宫之后叠加：定中宫只豁免异系减伤，克制照常生效）
  if (chosen !== 'chaos' && castSchool !== 'chaos' && chosen !== castSchool) {
    if (WUXING_BEATS[chosen] === castSchool) mult *= 1.20
    else if (WUXING_BEATS[castSchool] === chosen) mult *= 0.85
  }

  // 同系道印：佩戴与命格同系道印且施放同系法术，法强 +10%
  if (castSchool === chosen && wearingFocus(attacker, chosen)) mult *= 1.10

  event.amount = Math.max(0.5, event.amount * mult)
})
