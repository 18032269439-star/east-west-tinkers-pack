// 放置路径: kubejs/server_scripts/qimen_logic.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5)
// 说明: 「风后奇门·定盘」核心逻辑（Gemini 生成，我方核实修正整合）。
// 用户拍板数值（2026-12-20）：
// - 右键定盘消耗解锁永久能力，之后技能轮盘选取释放（/qimen toggle 接口）
// - 持续 60 秒，冷却 25 秒（阵法自然结束/提前收起后开始算）
// - 定中宫：阵内解除命石异系减伤惩罚（startup_scripts/destiny_damage.js 对接）
// - 乱金柝：半径 7 格缓慢 II + 虚弱 I，玩家/宠物/盔甲架豁免
// - 阵法跟随玩家；粒子外圈 6.5 格避开脚底法阵
//
// 整合修正（相对 Gemini 原稿）：
// 1. p.username -> p.profile.name（命令字符串）
// 2. event.item.count-- -> 主手守卫 + shrink(1)
// 3. 下线/死亡仅当阵法展开中才启动冷却（原稿无条件启动）
// 4. 冷却就绪时刻用服务器 tick 绝对值存档，重启后 tick 重置会异常拉长，
//    读取时若剩余 > 冷却总长视为就绪并清零
// 5. 粒子恢复丰富版（外圈八卦环+内圈+辐条+中心光柱），full/light 开关
// 6. qimenActive 同时写 KubeJS persistentData 与 Forge 原生 persistentData
//    顶层（两份不是同一数据，伤害结算两处都读，任一通即可）

const QIMEN_RADIUS = 7
const QIMEN_RING_RADIUS = 6.5
const QIMEN_DURATION_TICKS = 1200 // 60 秒
const QIMEN_COOLDOWN_TICKS = 500  // 25 秒
const QIMEN_PARTICLE_MODE = 'full' // 'full' 完整 / 'light' 轻量（兼容脚底法阵 mod）

// uuid -> 阵法到期 tick
const activeQimen = {}

// 解锁/冷却存 Forge PlayerPersisted（死亡保留）；取不到时回退 KubeJS 数据
function qimenPersisted(p) {
  try {
    const forge = p.getPersistentData()
    if (forge && forge.getCompound) {
      if (!forge.contains('PlayerPersisted')) {
        const CompoundTag = Java.loadClass('net.minecraft.nbt.CompoundTag')
        forge.put('PlayerPersisted', new CompoundTag())
      }
      return forge.getCompound('PlayerPersisted')
    }
  } catch (e) { /* 回退到 KubeJS persistentData */ }
  return p.persistentData
}

function setQimenActive(p, value) {
  p.persistentData.putBoolean('qimenActive', value)
  try { p.getPersistentData().putBoolean('qimenActive', value) } catch (e) {}
}

function nowTick(server) {
  try { return server.tickCount } catch (e) { return 0 }
}

// 剩余冷却 tick；顺带修正服务器重启 tick 重置导致的异常拉长
function cooldownRemaining(p, server) {
  const data = qimenPersisted(p)
  const readyAt = data.getLong('qimenReadyAtTick')
  if (!readyAt) return 0
  const remaining = readyAt - nowTick(server)
  if (remaining > QIMEN_COOLDOWN_TICKS) {
    data.putLong('qimenReadyAtTick', 0)
    return 0
  }
  return Math.max(0, remaining)
}

function qimenTitle(server, p, title, subtitle) {
  const name = p.profile.name
  server.runCommandSilent('title ' + name + ' times 10 50 20')
  if (subtitle) server.runCommandSilent('title ' + name + ' subtitle {"text":"' + subtitle + '"}')
  server.runCommandSilent('title ' + name + ' title {"text":"' + title + '"}')
}

function qimenSound(server, p, sound, volume, pitch) {
  server.runCommandSilent('execute at ' + p.profile.name + ' run playsound minecraft:' + sound +
    ' player ' + p.profile.name + ' ~ ~ ~ ' + volume + ' ' + pitch)
}

// 粒子（1.3.0 地盘贴图渲染上线后精简）：地面八卦盘改由 destinyui
// 客户端贴图双层旋转渲染（半径 6.5、内圈空 2.2），服务端只保留
// 少量上浮粒子 + 中心光柱，避免与贴图叠画。full/light 开关保留。
function drawBaguaRing(p) {
  const level = p.level
  if (!level || !level.sendParticles) return
  const ParticleTypes = Java.loadClass('net.minecraft.core.particles.ParticleTypes')
  const x = p.x, y = p.y, z = p.z
  const full = QIMEN_PARTICLE_MODE === 'full'

  // 八卦方位上浮灵火（full 8 点 / light 4 点）
  const points = full ? 8 : 4
  for (let i = 0; i < points; i++) {
    const a = (i / points) * Math.PI * 2 + (p.age % 360) * 0.01
    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
      x + Math.cos(a) * QIMEN_RING_RADIUS, y + 0.25, z + Math.sin(a) * QIMEN_RING_RADIUS,
      1, 0, 0.03, 0, 0.01)
  }
  // 中心光柱
  for (let i = 0; i < 6; i++) {
    level.sendParticles(ParticleTypes.SOUL,
      x, y + 0.2 + i * 0.35, z, 1, 0.05, 0, 0.05, 0)
  }
  if (full) {
    level.sendParticles(ParticleTypes.ENCHANT, x, y + 1.0, z, 6, 0.8, 0.5, 0.8, 0.02)
  }
}

// 乱金柝：半径 7 格（水平判定，垂直 ±3）缓慢 II + 虚弱 I，每 10 tick 刷新
function applyLuanJinTuo(p) {
  const level = p.level
  if (!level || !level.getEntities) return
  const AABB = Java.loadClass('net.minecraft.world.phys.AABB')
  const MobEffects = Java.loadClass('net.minecraft.world.effect.MobEffects')
  const box = new AABB(
    p.x - QIMEN_RADIUS, p.y - 3, p.z - QIMEN_RADIUS,
    p.x + QIMEN_RADIUS, p.y + 3, p.z + QIMEN_RADIUS)
  const entities = level.getEntities(p, box)
  entities.forEach(e => {
    if (!e.isAlive()) return
    const type = String(e.type)
    if (type === 'minecraft:player' || type === 'minecraft:armor_stand') return
    if (!e.potionEffects) return // 非生物实体无药水效果接口
    const dx = e.x - p.x, dz = e.z - p.z
    if (dx * dx + dz * dz > QIMEN_RADIUS * QIMEN_RADIUS) return
    // 已驯服/有主人的生物豁免
    try { if (e.isTame && e.ownerUUID) return } catch (err) {}
    e.potionEffects.add(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, true)
    e.potionEffects.add(MobEffects.WEAKNESS, 30, 0, false, true)
  })
}

function activateQimen(p, server) {
  const expireAt = nowTick(server) + QIMEN_DURATION_TICKS
  activeQimen[String(p.uuid)] = expireAt
  // 到期 tick 写进 PlayerPersisted，供 destinyui HUD 同步展开剩余时间
  qimenPersisted(p).putLong('qimenExpireAtTick', expireAt)
  setQimenActive(p, true)
  qimenTitle(server, p, '§6§l风后奇门', '§7定中宫 · 乱金柝')
  qimenSound(server, p, 'entity.ender_dragon.flap', 0.8, 0.7)
  p.setStatusMessage(Text.of('§6奇门局已展开 §7（60 秒）'))
}

function deactivateQimen(p, server, reason, startCooldown) {
  const wasActive = !!activeQimen[String(p.uuid)]
  delete activeQimen[String(p.uuid)]
  qimenPersisted(p).putLong('qimenExpireAtTick', 0)
  setQimenActive(p, false)
  if (startCooldown && wasActive) {
    qimenPersisted(p).putLong('qimenReadyAtTick', nowTick(server) + QIMEN_COOLDOWN_TICKS)
  }
  if (reason === 'manual') {
    qimenTitle(server, p, '§7奇门收盘', '§8中宫归位')
    p.setStatusMessage(Text.of('§7奇门局已收起，冷却 25 秒'))
  } else if (reason === 'expire') {
    p.setStatusMessage(Text.of('§7奇门局已消散，冷却 25 秒'))
  }
}

// 右键定盘：消耗解锁永久能力（已解锁不消耗）
ItemEvents.rightClicked('kubejs:qimen_compass', event => {
  if (String(event.hand).toLowerCase().indexOf('main') === -1) return
  const p = event.player
  const server = event.server
  const data = qimenPersisted(p)
  if (data.getBoolean('qimenUnlocked')) {
    p.tell('§6你已解锁风后奇门，§f按住技能轮盘键选取释放（或 /qimen toggle）。')
    return
  }
  event.item.shrink(1)
  data.putBoolean('qimenUnlocked', true)
  qimenTitle(server, p, '§6§l风后奇门', '§7拨转四盘 · 我即方位')
  qimenSound(server, p, 'ui.toast.challenge_complete', 1.0, 1.0)
  qimenSound(server, p, 'block.beacon.power_select', 0.8, 1.2)
  p.tell('§6§l风后奇门已解锁！§f按住技能轮盘键选取释放：定中宫解除异系减伤，乱金柝控场 7 格。持续 60 秒，冷却 25 秒。')
})

// /qimen toggle（轮盘调用）与 /qimen status
ServerEvents.commandRegistry(event => {
  const { commands: Commands } = event

  event.register(
    Commands.literal('qimen')
      .then(Commands.literal('toggle')
        .executes(ctx => {
          const p = ctx.source.player
          const server = ctx.source.server
          if (!p) return 0
          if (!qimenPersisted(p).getBoolean('qimenUnlocked')) {
            p.setStatusMessage(Text.of('§c尚未解锁风后奇门（右键使用定盘解锁）'))
            p.tell('§c尚未解锁风后奇门：先获得并右键使用「风后奇门·定盘」。')
            return 0
          }
          if (activeQimen[String(p.uuid)]) {
            deactivateQimen(p, server, 'manual', true)
            return 1
          }
          const remaining = cooldownRemaining(p, server)
          if (remaining > 0) {
            const seconds = (remaining / 20).toFixed(1)
            p.setStatusMessage(Text.of('§c奇门冷却中，还剩 ' + seconds + ' 秒'))
            p.tell('§c奇门冷却中，还剩 §f' + seconds + ' §c秒。')
            return 0
          }
          activateQimen(p, server)
          return 1
        })
      )
      .then(Commands.literal('status')
        .executes(ctx => {
          const p = ctx.source.player
          const server = ctx.source.server
          if (!p) return 0
          if (!qimenPersisted(p).getBoolean('qimenUnlocked')) {
            p.tell('§7风后奇门：未解锁（右键使用定盘解锁）。')
            return 1
          }
          const expireAt = activeQimen[String(p.uuid)]
          if (expireAt) {
            const left = Math.max(0, (expireAt - nowTick(server)) / 20).toFixed(1)
            p.tell('§6风后奇门：奇门局展开中，还剩 §f' + left + ' §6秒。')
          } else {
            const remaining = cooldownRemaining(p, server)
            if (remaining > 0) {
              p.tell('§7风后奇门：冷却中，还剩 §f' + (remaining / 20).toFixed(1) + ' §7秒。')
            } else {
              p.tell('§6风后奇门：已就绪，轮盘选取释放。')
            }
          }
          return 1
        })
      )
  )
})

// 阵法维持：每 10 tick 粒子 + 乱金柝 + 到期结算
PlayerEvents.tick(event => {
  const p = event.player
  const expireAt = activeQimen[String(p.uuid)]
  if (!expireAt) return
  if (p.age % 10 !== 0) return
  if (nowTick(event.server) >= expireAt) {
    deactivateQimen(p, event.server, 'expire', true)
    return
  }
  drawBaguaRing(p)
  applyLuanJinTuo(p)
})

// 清理防残留：登录清标记，下线/死亡仅展开中才进冷却
PlayerEvents.loggedIn(event => {
  const p = event.player
  delete activeQimen[String(p.uuid)]
  qimenPersisted(p).putLong('qimenExpireAtTick', 0)
  setQimenActive(p, false)
})

PlayerEvents.loggedOut(event => {
  deactivateQimen(event.player, event.server, 'logout', true)
})

EntityEvents.death(event => {
  const e = event.entity
  if (String(e.type) !== 'minecraft:player') return
  deactivateQimen(e, event.server, 'death', true)
})

PlayerEvents.respawned(event => {
  const p = event.player
  delete activeQimen[String(p.uuid)]
  qimenPersisted(p).putLong('qimenExpireAtTick', 0)
  setQimenActive(p, false)
})

console.info('[EastWest-Tinkers] qimen_logic.js 加载完成')
