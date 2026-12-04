# S4 第 6 批（4 类 / 12 变体）交付报告

工程：`D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles`　写法基准：`DizangYuhun` / `XukongWancang` / `Kosma` + `XlBoundCurioItem`
档位依据：`src\main\resources\data\xlvergilbaubles\curio_variants\*.json` 的 `tier`（12 份全部为 1/2/3 递进）

## 1. 逐变体内容（类 → 变体（tier）/ 效果 / 旧文件行号）

| 类 | 变体（tier） | 属性与效果 | 旧实现出处 |
|---|---|---|---|
| `SevenThunders`（sniper） | seven_thunders (1) | HEADSHOT_MULTIPLIER ADDITION 2.0；CRIT_CHANCE / CRIT_DAMAGE MULTIPLY_BASE 0.2 / 0.5；开镜蓄力 8s→+100% | `SevenThunders.java:1-92` |
| 同上 | seven_thunders_thunder_seen (2) | 同上三条 2.0 / 0.5 / 1.0；爆头命中概率 0.3 → 额外伤害 = 目标最大生命 ×0.05，×(1+开镜增幅) 溅射 r10 | `SevenThundersThunderSeen.java` handleHit |
| 同上 | judgement_key (3) | CRIT_CHANCE/CRIT_DAMAGE MULTIPLY_BASE 1.0 / 1.5（HEADSHOT_MULTIPLIER 声明 0.0 兜底）；枪伤转虚数；爆头概率 0.1 → 溅射 = 面板爆头后伤害 ×0.3×(1+增幅) r20；再概率 0.1 崩解 | `JudgementKey.java:70-77, 90-117` |
| `WangshiDeSheying`（sniper） | wangshi_de_sheying (1) | 无属性；命中概率 0.01 移除目标一个有益效果；溅射 = 狙击面板 ×0.10，r10 | `WangshiDeSheying.java:61-90`；溅射在 `SerpentSplashHandler` |
| 同上 | si_zhi_yi (2) | 同上，概率 0.05，溅射 ×0.20，r15 | `SiZhiYi.java:61-90` |
| 同上 | shesha (3) | 移除概率 = 虚数抗性 ×0.01；命中必附崩解；枪伤转虚数；溅射 ×0.30，r20 | `Shesha.java:60-72, 74-106`；溅射 `SerpentSplashHandler` |
| `Yuduchen`（melee） | yuduchen (1) | 无属性；命中概率 0.05 定身；虚数伤害 = 攻击者护甲 ×0.30 | `Yuduchen.java:66-97`（护甲 `:93`） |
| 同上 | fanchen_nandu (2) | 定身概率 0.15；虚数伤害 = 护甲 ×0.50 | `FanchenNandu.java:93` |
| 同上 | bushi_shiwu (3) | 定身概率 = 虚数抗性比例；虚数伤害 = 护甲 ×(抗性/100)×1.0；命中施加侵染 | `BushiShiwu.java:89, 92-94, 98` |
| `WangshiDeHuanmeng`（shotgun） | wangshi_de_huanmeng (1) | 无属性；按虚数抗性概率整次伤害 ×1.5 | `WangshiDeHuanmeng.java:59-78` |
| 同上 | ye_zhi_tong (2) | 同上 ×1.8 | 同文件同构 |
| 同上 | la_zhi_yan (3) | ×2.0；枪伤转虚数；枪击命中附崩解 | `LaZhiYan.java:61-80, 82-94, 96-107` |

## 2. 与旧实现的有意偏离

1. **UUID 全部派生**：`uuidFor(variantId, attribute)`，旧工程无字面量 UUID 可继承（唯一硬编码 UUID 在 `SpeedZeroHelper`，本批不再使用）。
2. **定身改为限时缓慢**：旧 `SpeedZeroHelper.apply` 给目标挂永久 `MOVEMENT_SPEED -100%` 且无移除路径（`Yuduchen/FanchenNandu/BushiShiwu` 共用 → 目标永久定身）。新实现改为 `MobEffects.MOVEMENT_SLOWDOWN`，等级/时长可配（默认 VI / 100 tick）。
3. **开镜增幅用浮点秒数**：旧实现 `continuousAimTicks / 20` 为整数除法（<20 tick 时常量 0）。现 `continuousAimTicks / 20.0D`。
4. **崩解概率默认值取数值 0.1**：旧 `TaczCuriosConfig` 该键注释写 50%，默认值实为 0.1、值域 [0.1,1]。按默认值搬，不按注释。
5. **转伤门补武器检查**：旧 `Shesha`/`LaZhiYan` 的 `onGunHurtPre` 只判佩戴，任意枪都转虚数；新实现要求手持本系列对应枪种（狙击 / 霰弹）。
6. **溅射数值与派发分离**：旧两套重复溅射（`RavenKeyAimHandler.applySplashMagic` + `SerpentSplashHandler`）统一为「本批只算数值，S5 的 `SplashMagic.apply(attacker, hurtEntity, radius, amount)` 派发」。七雷 T2 的额外伤害由旧「直接 applySplashMagic」改为返回 `computeSplashAmount`，供 S5 统一派发。
7. **`Shesha` 增益移除的随机性**：旧实现每次命中先崩解再掷骰；新实现把崩解与移除拆成 `onGunHurtPost` 与 `tryRemoveBeneficialEffect` 两个入口，由 S5 依次调用（顺序与旧一致）。
8. **幻梦系列无「梦境状态切换」**：旧三档只有抗性概率倍率，不存在梦境维度/状态机，故不写 `TODO(S5)`。
9. **羽渡尘虚数伤害仍取攻击者护甲**：旧实现如此（攻击者自身护甲决定伤害），tooltip 显示同口径，属旧怪癖，保持原样未改。

## 3. 新增配置键（`config/xlvergilbaubles-common.toml`，段名 = 变体 id）

| 段 | 键（默认值，范围，单位） |
|---|---|
| seven_thunders | headshotMultiplier 2.0 [-1,100] 倍；critChance 0.2 [-1,100] 比例；critDamage 0.5；aimTimeToMax 8.0 [0,60] 秒；aimMaxAmp 1.0 [0,100] 比例 |
| seven_thunders_thunder_seen | headshotMultiplier 2.0；critChance 0.5；critDamage 1.0；procChance 0.3 [0,1]；extraHpDamage 0.05 [0,1]；aimTimeToMax 8.0；aimMaxAmp 1.5；splashRadius 10.0 [0,64] 格 |
| judgement_key | critChance 1.0；critDamage 1.5；aimTimeToMax 5.0；aimMaxAmp 3.0；splashRadius 20.0；procChance 0.1；directDamagePercent 0.3；collapseProcChance 0.1 |
| wangshi_de_sheying | removeChance 0.01 [0,1]；splashRadius 10.0；splashPercent 0.10 [0,1] |
| si_zhi_yi | removeChance 0.05；splashRadius 15.0；splashPercent 0.20 |
| shesha | buffRemovalFactor 0.01 [0,1]；splashRadius 20.0；splashPercent 0.30 |
| yuduchen | stopChance 0.05 [0,1]；armorImaginaryScale 0.30 [0,100] 倍；stopSlownessAmplifier 6 [0,9]；stopSlownessDurationTicks 100 [1,1200] tick |
| fanchen_nandu | stopChance 0.15；armorImaginaryScale 0.50；stopSlownessAmplifier 6；stopSlownessDurationTicks 100 |
| bushi_shiwu | armorImaginaryScale 1.0；stopSlownessAmplifier 6；stopSlownessDurationTicks 100（定身概率无键，取虚数抗性） |
| wangshi_de_huanmeng | damageMultiplier 1.5 [0.1,100] 倍 |
| ye_zhi_tong | damageMultiplier 1.8 |
| la_zhi_yan | damageMultiplier 2.0 |

## 4. S5 入口清单（全部 `public static`，无 `@SubscribeEvent`）

- `SevenThunders.shouldConvert(EntityHurtByGunEvent.Pre)` — Pre/HIGH，转伤门（仅 judgement_key，要求狙击）。
- `SevenThunders.shouldProc(LivingEntity attacker, LivingEntity target, boolean headshot)` — 由 S5 在 Post/Kill 调；含一次掷骰。
- `SevenThunders.computeSplashAmount(LivingEntity attacker, LivingEntity target, double headshotMultiplier, double aimAmp)`、`splashRadius(attacker)`、`computeAimAmp(attacker, continuousAimTicks)`、`shouldCollapse(attacker, target, boolean headshot)` — 除 shouldCollapse 掷骰外均无副作用。
- `WangshiDeSheying.shouldConvert(Pre)`（仅 shesha）；`onGunHurtPost(attacker, target)` — Post/Kill/LOWEST，崩解 + 掷骰移除；`buffRemovalChance(attacker)`、`tryRemoveBeneficialEffect(attacker, target)`、`computeSplashAmount(attacker)`、`splashRadius(attacker)`。
- `Yuduchen.onMeleeHurt(attacker, target)` — `LivingHurtEvent`/LOWEST（先 `isOwnImaginarySource` 过滤虚数自伤、解析主动攻击者）；`stopChance(attacker)`、`computeImaginaryDamage(attacker)`、`isOwnImaginarySource(DamageSource)`。
- `WangshiDeHuanmeng.shouldConvert(Pre)`（仅 la_zhi_yan）；`amplifyDamage(attacker, float amount)` — `LivingHurtEvent`/LOWEST，返回值写回 `setAmount`（含掷骰）；`onGunHurtPost(attacker, target)` — Post/Kill，仅 la_zhi_yan 崩解；`triggerChance` / `damageMultiplier` 只读。

## 5. 未搬部分（TODO）

- 溅射范围查询与伤害派发：等 S5 `SplashMagic.apply(LivingEntity, Entity, double, float)`（本批不写，已按纪律只 expose 数值）。→ `// TODO(S5)`
- T3 崩解/侵染的触发概率计时、命中去重：全部由 S5 分派器持有。→ `// TODO(S5)`
- 无造桩，未出现 `throw new UnsupportedOperationException`。

## 6. 构建与待补 lang

- `mc_gradle` clean → build：`BUILD SUCCESSFUL in 11s`（clean 4s），exit 0，7 任务执行，0 error；14 条 deprecation 警告均来自既有文件，与本批无关。
- 产物 `build\libs\xlvergilbaubles-0.1.0.jar` = **248071 字节**。
- 待补 lang key（S11，`<v>` = 变体 id）：
  - `item.xlvergilbaubles.<v>.proc_chance` / `.extra_hp_damage` / `.direct_damage` / `.splash` / `.collapse_chance` / `.collapse` / `.aim_amp` / `.gun_to_imaginary`
  - `item.xlvergilbaubles.<v>.buff_removal` / `.remove_chance` / `.damage_multiplier` / `.resistance_trigger`
  - `item.xlvergilbaubles.<v>.stop_chance` / `.armor_imaginary` / `.resistance_block` / `.infection`
