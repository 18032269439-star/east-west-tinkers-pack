// 放置路径: kubejs/server_scripts/destiny_wheel_skills.js
// 说明: 技能轮盘技能（2026-12-20 用户拍板⑤ 2通用+6系专属，Gemini 设计我方整合）。
// 接口 /skill <id>：step 踏罡步斗（通用，定命解锁）；metal/wood/water/fire/
// earth/chaos 系专属（史诗等阶+同系解锁）；qimen 转发 /qimen toggle。
// 蓝耗走铁魔法 MagicData（实体扩展方法 irons_spellbooks$getMagicData，
// 已对照 irons_spellbooks 3.16.4 jar 核实；取不到时降级饱食度）。
// 冷却存 Forge PlayerPersisted 的 skillReady_<id>（服务器 tick 绝对值，
// 重启 tick 重置导致剩余>冷却总长时视为就绪，防异常拉长）。

const SKILL_DEFS = {
  step:  { label: '踏罡步斗', cd: 120, mana: 20, needTier: 0, school: null },
  metal: { label: '庚金剑阵', cd: 360, mana: 45, needTier: 2, school: 'metal' },
  wood:  { label: '长生回春', cd: 440, mana: 40, needTier: 2, school: 'wood' },
  water: { label: '玄冰凝域', cd: 400, mana: 45, needTier: 2, school: 'water' },
  fire:  { label: '三昧真火', cd: 320, mana: 40, needTier: 2, school: 'fire' },
  earth: { label: '不动明王', cd: 480, mana: 35, needTier: 2, school: 'earth' },
  chaos: { label: '混元引爆', cd: 360, mana: 0,  needTier: 2, school: 'chaos' }
}

function skillPersisted(p) {
  try {
    const forge = p.getPersistentData()
    if (forge && forge.getCompound) {
      if (!forge.contains('PlayerPersisted')) {
        const CompoundTag = Java.loadClass('net.minecraft.nbt.CompoundTag')
        forge.put('PlayerPersisted', new CompoundTag())
      }
      return forge.getCompound('PlayerPersisted')
    }
  } catch (e) {}
  return p.persistentData
}

function skillNow(server) {
  try { return server.tickCount } catch (e) { return 0 }
}

function skillCooldownRemaining(p, server, id) {
  const def = SKILL_DEFS[id]
  const data = skillPersisted(p)
  const readyAt = data.getLong('skillReady_' + id)
  if (!readyAt) return 0
  const remaining = readyAt - skillNow(server)
  if (remaining > def.cd) { // 服务器重启 tick 重置修正
    data.putLong('skillReady_' + id, 0)
    return 0
  }
  return Math.max(0, remaining)
}

function startSkillCooldown(p, server, id) {
  skillPersisted(p).putLong('skillReady_' + id, skillNow(server) + SKILL_DEFS[id].cd)
}

// 法力：优先铁魔法 MagicData，取不到降级饱食度（每 10 蓝 = 1 饱食度）
function getMana(p) {
  try {
    const md = p['irons_spellbooks$getMagicData']()
    if (md) return { kind: 'mana', value: md.getMana(), data: md }
  } catch (e) {}
  try {
    return { kind: 'food', value: p.getFoodData().getFoodLevel() * 10, data: null }
  } catch (e) {}
  return { kind: 'none', value: 0, data: null }
}

function spendMana(p, cost) {
  if (cost <= 0) return true
  const m = getMana(p)
  if (m.value < cost) return false
  if (m.kind === 'mana') {
    m.data.setMana(m.value - cost)
  } else if (m.kind === 'food') {
    const food = p.getFoodData()
    food.setFoodLevel(Math.max(0, food.getFoodLevel() - Math.ceil(cost / 10)))
  }
  return true
}

function skillSound(server, p, sound, volume, pitch) {
  server.runCommandSilent('execute at ' + p.profile.name + ' run playsound minecraft:' + sound +
    ' player ' + p.profile.name + ' ~ ~ ~ ' + volume + ' ' + pitch)
}

function skillParticles(p, particleType, x, y, z, count, spread, speed) {
  try {
    p.level.sendParticles(particleType, x, y, z, count, spread, spread, spread, speed)
  } catch (e) {}
}

// 半径内敌对/中立生物（豁免玩家、盔甲架、已驯服宠物）
function nearbyHostiles(p, radius, yRange) {
  const AABB = Java.loadClass('net.minecraft.world.phys.AABB')
  const box = new AABB(p.x - radius, p.y - yRange, p.z - radius,
    p.x + radius, p.y + yRange, p.z + radius)
  const result = []
  p.level.getEntities(p, box).forEach(e => {
    if (!e.isAlive()) return
    const type = String(e.type)
    if (type === 'minecraft:player' || type === 'minecraft:armor_stand') return
    if (!e.potionEffects) return
    const dx = e.x - p.x, dz = e.z - p.z
    if (dx * dx + dz * dz > radius * radius) return
    try { if (e.isTame && e.ownerUUID) return } catch (err) {}
    result.push(e)
  })
  return result
}

function hurtEntity(p, e, amount) {
  try {
    e.hurt(p.damageSources().magic(), amount)
  } catch (err) {
    try { e.hurt(p.damageSources().playerAttack(p), amount) } catch (e2) {}
  }
}

function knockAway(p, e, strength, up) {
  const dx = e.x - p.x, dz = e.z - p.z
  const len = Math.sqrt(dx * dx + dz * dz) || 1
  try {
    const Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    e.setDeltaMovement(new Vec3(dx / len * strength, up, dz / len * strength))
    e.hurtMarked = true
  } catch (err) {}
}

// ---------- 各技能实现（返回 true 表示释放成功才扣蓝进冷却） ----------

function castStep(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  const BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
  const look = p.getLookAngle()
  const len = Math.sqrt(look.x * look.x + look.z * look.z)
  if (len < 0.01) return false
  const dx = look.x / len, dz = look.z / len
  // 从 4 格往回收，找第一个脚/头为空气且下方 4 格内有落点的目标（防卡墙防坠落）
  for (let dist = 4; dist >= 1.5; dist -= 0.5) {
    const tx = p.x + dx * dist, tz = p.z + dz * dist
    for (let dy = 1; dy >= -3; dy--) {
      const ty = Math.floor(p.y) + dy
      const feet = new BlockPos(Math.floor(tx), ty, Math.floor(tz))
      const head = new BlockPos(Math.floor(tx), ty + 1, Math.floor(tz))
      const below = new BlockPos(Math.floor(tx), ty - 1, Math.floor(tz))
      try {
        if (p.level.getBlockState(feet).isAir() && p.level.getBlockState(head).isAir()
            && !p.level.getBlockState(below).isAir()) {
          skillParticles(p, ParticleTypes.PORTAL, p.x, p.y + 1, p.z, 24, 0.4, 0.05)
          p.teleportTo(tx, ty, tz)
          skillParticles(p, ParticleTypes.PORTAL, tx, ty + 1, tz, 24, 0.4, 0.05)
          skillSound(server, p, 'entity.enderman.teleport', 0.7, 1.2)
          return true
        }
      } catch (e) { return false }
    }
  }
  p.setStatusMessage(Text.of('§c前方无落点，踏罡步斗取消'))
  return false
}

function castMetal(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  const targets = nearbyHostiles(p, 8, 4)
    .sort((a, b) => (a.distanceToSqr(p) - b.distanceToSqr(p)))
    .slice(0, 5)
  if (targets.length === 0) {
    p.setStatusMessage(Text.of('§c8 格内没有目标，庚金剑阵取消'))
    return false
  }
  targets.forEach(e => {
    hurtEntity(p, e, 6)
    skillParticles(p, ParticleTypes.CRIT, e.x, e.y + 1, e.z, 12, 0.3, 0.1)
  })
  skillParticles(p, ParticleTypes.END_ROD, p.x, p.y + 1.5, p.z, 20, 0.6, 0.05)
  skillSound(server, p, 'entity.player.attack.sweep', 0.9, 1.4)
  p.setStatusMessage(Text.of('§f庚金剑阵 §7命中 ' + targets.length + ' 个目标'))
  return true
}

function castWood(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  // 清除 1 个负面效果
  try {
    const MobEffectCategory = Java.loadClass('net.minecraft.world.effect.MobEffectCategory')
    const effects = p.getActiveEffects()
    const it = effects.iterator()
    while (it.hasNext()) {
      const inst = it.next()
      if (inst.getEffect().getCategory() === MobEffectCategory.HARMFUL) {
        p.removeEffect(inst.getEffect())
        break
      }
    }
  } catch (e) {}
  for (let i = 0; i < 5; i++) {
    server.scheduleInTicks(i * 20, () => {
      try { p.heal(2) } catch (e) {}
      skillParticles(p, ParticleTypes.HAPPY_VILLAGER, p.x, p.y + 1, p.z, 10, 0.5, 0.02)
    })
  }
  skillSound(server, p, 'block.amethyst_block.chime', 0.9, 1.1)
  p.setStatusMessage(Text.of('§a长生回春 §7持续回复中'))
  return true
}

function castWater(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  const MobEffects = Java.loadClass('net.minecraft.world.effect.MobEffects')
  nearbyHostiles(p, 5, 3).forEach(e => {
    let isBoss = false
    try { isBoss = e.maxHealth >= 150 } catch (err) {}
    // 小怪定身 2 秒（缓慢 V），Boss 仅缓慢 II
    e.potionEffects.add(MobEffects.MOVEMENT_SLOWDOWN, 40, isBoss ? 1 : 4, false, true)
    skillParticles(p, ParticleTypes.SNOWFLAKE, e.x, e.y + 1, e.z, 10, 0.4, 0.02)
  })
  p.potionEffects.add(MobEffects.ABSORPTION, 120, 1, false, true) // 吸收 II 6 秒
  skillParticles(p, ParticleTypes.SNOWFLAKE, p.x, p.y + 0.5, p.z, 40, 1.2, 0.03)
  skillSound(server, p, 'block.glass.break', 0.8, 1.5)
  p.setStatusMessage(Text.of('§b玄冰凝域 §7冰盾已凝结'))
  return true
}

function castFire(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  nearbyHostiles(p, 4.5, 3).forEach(e => {
    hurtEntity(p, e, 10)
    try { e.setRemainingFireTicks(60) } catch (err) {}
    knockAway(p, e, 0.7, 0.35)
    skillParticles(p, ParticleTypes.FLAME, e.x, e.y + 1, e.z, 14, 0.4, 0.05)
  })
  skillParticles(p, ParticleTypes.FLAME, p.x, p.y + 0.5, p.z, 50, 1.4, 0.06)
  skillSound(server, p, 'entity.blaze.shoot', 0.9, 0.8)
  p.setStatusMessage(Text.of('§c三昧真火 §7环形爆发'))
  return true
}

function castEarth(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  const MobEffects = Java.loadClass('net.minecraft.world.effect.MobEffects')
  p.potionEffects.add(MobEffects.DAMAGE_RESISTANCE, 60, 2, false, true) // 抗性 III 3 秒
  // 免击退：击退抗性属性临时修正，3 秒后移除
  try {
    const Attributes = Java.loadClass('net.minecraft.world.entity.ai.attributes.Attributes')
    const AttributeModifier = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeModifier')
    const UUID = Java.loadClass('java.util.UUID')
    const inst = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE)
    const uuid = UUID.fromString('d35a1b2c-0000-4000-8000-000000000001')
    if (inst && !inst.getModifier(uuid)) {
      inst.addTransientModifier(new AttributeModifier(uuid, 'destiny_earth_immovable', 1.0,
        AttributeModifier.Operation.ADDITION))
      server.scheduleInTicks(60, () => {
        try { inst.removeModifier(uuid) } catch (e) {}
      })
    }
  } catch (e) {}
  skillParticles(p, ParticleTypes.END_ROD, p.x, p.y + 0.3, p.z, 24, 0.7, 0.02)
  skillSound(server, p, 'block.anvil.land', 0.6, 0.7)
  p.setStatusMessage(Text.of('§6不动明王 §7抗性 III · 免击退'))
  return true
}

function castChaos(p, server) {
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  // 先验血量再扣消耗（血量须 > 4，避免自杀）
  if (p.health <= 4) {
    p.setStatusMessage(Text.of('§c血量不足，混元引爆取消（需 > 4 血）'))
    return false
  }
  p.setHealth(p.health - 4)
  nearbyHostiles(p, 4, 3).forEach(e => {
    hurtEntity(p, e, 8)
    knockAway(p, e, 0.9, 0.55)
    skillParticles(p, ParticleTypes.DRAGON_BREATH, e.x, e.y + 1, e.z, 12, 0.4, 0.05)
  })
  skillPersisted(p).putLong('skillReady_step', 0) // 重置踏罡步斗冷却
  skillParticles(p, ParticleTypes.DRAGON_BREATH, p.x, p.y + 1, p.z, 44, 1.0, 0.08)
  skillSound(server, p, 'entity.generic.explode', 0.7, 1.1)
  p.setStatusMessage(Text.of('§5混元引爆 §7踏罡步斗冷却已重置'))
  return true
}

const SKILL_CASTERS = {
  step: castStep, metal: castMetal, wood: castWood, water: castWater,
  fire: castFire, earth: castEarth, chaos: castChaos
}

ServerEvents.commandRegistry(event => {
  const { commands: Commands, arguments: Arguments } = event
  event.register(
    Commands.literal('skill')
      .then(Commands.argument('id', Arguments.WORD.create(event))
        .executes(ctx => {
          const p = ctx.source.player
          const server = ctx.source.server
          if (!p) return 0
          const id = Arguments.WORD.getResult(ctx, 'id')

          if (id === 'qimen') {
            server.runCommandSilent('execute as ' + p.profile.name + ' run qimen toggle')
            return 1
          }
          const def = SKILL_DEFS[id]
          if (!def) {
            p.tell('§c未知技能：' + id)
            return 0
          }
          if (!p.persistentData.contains('destinySchool')) {
            p.setStatusMessage(Text.of('§c尚未定命，无法释放' + def.label))
            p.tell('§c尚未定命：先右键命石择定命格。')
            return 0
          }
          const school = p.persistentData.getString('destinySchool')
          const tier = p.persistentData.getInt('destinyTier')
          if (def.school && def.school !== school) {
            p.setStatusMessage(Text.of('§c' + def.label + '是其他系别的专属技能'))
            return 0
          }
          if (tier < def.needTier) {
            p.setStatusMessage(Text.of('§c' + def.label + '需史诗等阶解锁'))
            p.tell('§c' + def.label + '需命格达到 §5史诗 ❖ §c解锁（洗髓丹可升阶）。')
            return 0
          }
          const remaining = skillCooldownRemaining(p, server, id)
          if (remaining > 0) {
            p.setStatusMessage(Text.of('§c' + def.label + '冷却中，还剩 ' +
              (remaining / 20).toFixed(1) + ' 秒'))
            return 0
          }
          if (def.mana > 0 && getMana(p).value < def.mana) {
            p.setStatusMessage(Text.of('§c法力不足，' + def.label + '需 ' + def.mana + ' 蓝'))
            return 0
          }
          const ok = SKILL_CASTERS[id](p, server)
          if (!ok) return 0
          spendMana(p, def.mana)
          startSkillCooldown(p, server, id)
          return 1
        })
      )
  )
})

console.info('[EastWest-Tinkers] destiny_wheel_skills.js 加载完成')
