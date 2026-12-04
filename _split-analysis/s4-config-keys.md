# S4 配置键清单（raven_3rd / zhen_wo 饰品切片）

来源：旧工程 `TaczCurios\src\main\java\com\xlxyvergil\tcc\config\TaczCuriosConfig.java`（逐行核对，段名与键名、默认值、上下界均为实读值）。
落点：本工程 `config\XlvbConfig.java`。旧键名（段 + 键）与新工程**完全同名**，只是 Java 字段名改成了 `XIORA_*` / `RAVEN_*` / `ISLAND_BOOM_RAVEN_*` / `ZHEN_WO_*` 常量大写形式，因此旧 `tacz-common.toml` 里的值可以按段键 1:1 手工搬迁。

## raven_3rd 系列（宿主类 `items\Xiora.java`，物品 id `xiora`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `xiora` | `xiora.armorMultiplier` | double | -0.2（-1 ~ 100） | 手持狙击枪时的护甲乘数（MULTIPLY_TOTAL；-0.2 = 护甲 -20%） | `xiora`（已落地） |
| `xiora` | `xiora.speedMultiplier` | double | 0.5（-1 ~ 100） | 手持狙击枪时的移速乘数（MULTIPLY_BASE；0.5 = +50%） | `xiora`（已落地） |
| `xiora` | `xiora.invisRefreshInterval` | int | 580（20 ~ 72000） | 气息遮蔽刷新间隔（tick，29 秒） | `xiora`（已落地） |
| `xiora` | `xiora.invisDuration` | int | 600（20 ~ 72000） | 气息遮蔽持续时间（tick，30 秒） | `xiora`（已落地） |
| `raven` | `raven.armorMultiplier` | double | -0.4（-1 ~ 100） | 同上，护甲 -40% | `raven`（已落地） |
| `raven` | `raven.speedMultiplier` | double | 1.0（-1 ~ 100） | 同上，移速 +100% | `raven`（已落地） |
| `raven` | `raven.invisRefreshInterval` | int | 480（1 ~ 12000） | 气息遮蔽刷新间隔（tick，24 秒） | `raven`（已落地） |
| `raven` | `raven.invisDuration` | int | 600（1 ~ 12000） | 气息遮蔽持续时间（tick，30 秒） | `raven`（已落地） |
| `island_boom_raven` | `island_boom_raven.armorMultiplier` | double | -0.4（-1 ~ 100） | 护甲 -40% | `island_boom_raven`（已落地） |
| `island_boom_raven` | `island_boom_raven.speedMultiplier` | double | 1.0（-1 ~ 100） | 移速 +100% | `island_boom_raven`（已落地） |
| `island_boom_raven` | `island_boom_raven.invisRefreshInterval` | int | 380（1 ~ 12000） | 气息遮蔽刷新间隔（tick，19 秒） | `island_boom_raven`（已落地） |
| `island_boom_raven` | `island_boom_raven.invisDuration` | int | 600（1 ~ 12000） | 气息遮蔽持续时间（tick，30 秒） | `island_boom_raven`（已落地） |
| `island_boom_raven` | `island_boom_raven.regenAmplifier` | int | 1（0 ~ 10） | 再生等级（1 = 再生 II），固定每 200 tick 刷新、时长 2400 tick | `island_boom_raven`（已落地） |

注意：`raven` 段在旧配置里被 `push("raven")` 过两次（同一注释「夜袭渡鸦饰品配置」），实际键只定义一次，属于旧代码冗余，新工程已合并为单段。上界差异（xiora 是 20~72000、raven/island 是 1~12000）是旧工程的随手不一致，新工程保留了原值。

## zhen_wo（宿主类 `items\ZhenWo.java`，物品 id `zhen_wo`，T3 特殊阶）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `zhen_wo` | `zhen_wo.imaginaryResistance` | double | 60.0（-100 ~ 100） | 虚数抗性加成（ADDITION，-100~100 口径） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.allAttributesPercent` | double | 0.5（-1 ~ 100） | 全属性乘法提升（MULTIPLY_BASE，0.5 = +50%） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.barrierRadius` | double | 64.0（1.0 ~ 512.0） | 神恩结界影响半径（格） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.slownessAmplifier` | int | 8（0 ~ 255） | 结界内敌方缓慢等级（8 = 缓慢 IX） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.slownessDurationSeconds` | int | 60（1 ~ 600） | 缓慢持续时间（秒） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.barrierDurationSeconds` | int | 30（1 ~ 600） | 结界持续时间（秒），到点自动结束，期间不可续期 | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.damageTakenFactor` | double | 0.8（0.0 ~ 1.0） | 减伤比例（苏同款，受到伤害降低 80%） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.resistanceLevel` | int | 4（0 ~ 255） | 佩戴时抗性提升等级（每 200 tick 续期，时长 2400 tick） | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.absorptionAmount` | double | 600.0 | 黄心（伤害吸收）维持量，每 `absorptionInterval` 秒补到该值 | `zhen_wo`（已落地） |
| `zhen_wo` | `zhen_wo.absorptionInterval` | int | 5（1 ~ 600） | 黄心补齐间隔（秒） | `zhen_wo`（已落地） |

## su_3rd 系列（宿主类 `items\Su.java`，物品 id `su`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `su` | `su.maxHealthReduction` | double | -0.3（-1.0 ~ 0.0） | 最大生命值乘数（MULTIPLY_BASE，-0.3 = -30%，常驻） | `su`（已落地） |
| `su` | `su.damageTakenFactor` | double | 0.1（0.0 ~ 1.0） | 手持步枪时保留 10% 伤害（减伤 90%） | `su`（已落地） |
| `su` | `su.resistanceLevel` | int | 0（0 ~ 10） | 抗性提升等级（0 = 抗性 I，每 200 tick 续期 2400 tick） | `su`（已落地） |
| `juezhe` | `juezhe.maxHealthReduction` | double | -0.4（-1.0 ~ 0.0） | 最大生命值乘数（-0.4 = -40%，常驻） | `juezhe`（已落地） |
| `juezhe` | `juezhe.damageTakenFactor` | double | 0.3（0.0 ~ 1.0） | 手持步枪时保留 30% 伤害（减伤 70%） | `juezhe`（已落地） |
| `juezhe` | `juezhe.resistanceLevel` | int | 2（0 ~ 10） | 抗性提升等级（2 = 抗性 III） | `juezhe`（已落地） |
| `tianhui` | `tianhui.maxHealthReduction` | double | -0.5（-1.0 ~ 0.0） | 最大生命值乘数（-0.5 = -50%，仅手持步枪时生效，否则声明 0.0） | `tianhui`（已落地） |
| `tianhui` | `tianhui.resistanceScale` | double | 0.01（0.0 ~ 1.0） | 每点虚数抗性折算的减伤比例（0.01 = 每点 1%） | `tianhui`（已落地） |
| `tianhui` | `tianhui.minDamageFactor` | double | 0.1（0.0 ~ 1.0） | 伤害保留比例下限（0.1 = 最多减伤 90%） | `tianhui`（已落地） |
| `tianhui` | `tianhui.resistanceLevel` | int | 1（0 ~ 10） | 抗性提升等级（1 = 抗性 II） | `tianhui`（已落地） |

## griseo_3rd 系列（宿主类 `items\Griseo.java`，物品 id `griseo`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `griseo` | `griseo.hurtCooldownTicks` | int | 10（1 ~ 12000） | 手持任意枪械时的受击冷却（tick） | `griseo`（已落地） |
| `huishi_zhijuan` | `huishi_zhijuan.baseCooldown` | int | 10（1 ~ 12000） | 基础受击冷却（tick） | `huishi_zhijuan`（已落地） |
| `huishi_zhijuan` | `huishi_zhijuan.luckPerTick` | int | 1（0 ~ 100） | 每 2 点幸运值增加的冷却（tick） | `huishi_zhijuan`（已落地） |
| `huishi_zhijuan` | `huishi_zhijuan.maxCooldown` | int | 40（1 ~ 12000） | 受击冷却上限（tick） | `huishi_zhijuan`（已落地） |
| `fanxing` | `fanxing.baseCooldown` | int | 20（1 ~ 12000） | 基础受击冷却（tick） | `fanxing`（已落地） |
| `fanxing` | `fanxing.luckPerTick` | int | 1（0 ~ 100） | 每 2 点幸运值增加的冷却（tick） | `fanxing`（已落地） |
| `fanxing` | `fanxing.maxCooldown` | int | 120（1 ~ 12000） | 受击冷却上限（tick） | `fanxing`（已落地） |
| `fanxing` | `fanxing.luckPerResistance` | double | 1.0（0.0 ~ 100.0） | 每点虚数抗性折算的幸运值 | `fanxing`（已落地） |

## heaven_fire_3rd 系列（宿主类 `items\SummerBeach.java`，物品 id `summer_beach`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `summer_beach` | （无） | — | — | 旧 `summer_beach` 段只有 `push`/`pop`，0 个键；纯属性饰品 | 不建段 |
| `brahma_beasts` | （无） | — | — | 同上，纯属性饰品，0 个键 | 不建段 |
| `salvation` | `salvation.damageReduction` | double | 0.5（0.0 ~ 1.0） | 手持手枪时保留 50% 伤害（减伤 50%） | `salvation`（已落地） |
| `salvation` | `salvation.resistanceLevel` | int | 2（0 ~ 10） | 抗性提升等级（2 = 抗性 III，每 200 tick 续期） | `salvation`（已落地） |

## aponia_3rd 系列（宿主类 `items\Aponia.java`，物品 id `aponia`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `aponia` | `aponia.debuffChance` | double | 0.05（0.0 ~ 1.0） | 霰弹枪命中后给目标挂随机负面效果的概率 | `aponia`（已落地） |
| `aponia` | `aponia.debuffDurationSeconds` | int | 3（1 ~ 3600） | 负面效果持续时间（秒，×20 = tick） | `aponia`（已落地） |
| `aponia` | `aponia.debuffCount` | int | 1（1 ~ 100） | 每次触发挂几个负面效果 | `aponia`（已落地） |
| `shenzui_zhijian` | `shenzui_zhijian.debuffChance` | double | 0.1（0.0 ~ 1.0） | 同上，概率 10% | `shenzui_zhijian`（已落地） |
| `shenzui_zhijian` | `shenzui_zhijian.debuffDurationSeconds` | int | 3（1 ~ 3600） | 同上 | `shenzui_zhijian`（已落地） |
| `shenzui_zhijian` | `shenzui_zhijian.debuffCount` | int | 1（1 ~ 100） | 同上 | `shenzui_zhijian`（已落地） |
| `jielv` | `jielv.debuffChance` | double | 0.15（0.0 ~ 1.0） | 同上，概率 15% | `jielv`（已落地） |
| `jielv` | `jielv.debuffDurationSeconds` | int | 3（1 ~ 3600） | 同上 | `jielv`（已落地） |
| `jielv` | `jielv.debuffCount` | int | 1（1 ~ 100） | 同上 | `jielv`（已落地） |

## kalpas_3rd 系列（宿主类 `items\Kalpas.java`，物品 id `kalpas`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `kalpas` | `kalpas.adaptFactor` | double | 0.2（0.0 ~ 1.0） | 每层适应性减伤比例（`pow(1-f, 层数-1)`，首层只记忆不减伤） | `kalpas`（已落地） |
| `kalpas` | `kalpas.decaySeconds` | int | 20（1 ~ 3600） | 适应性记忆保留时间（秒，×20 = tick） | `kalpas`（已落地） |
| `huajie_zhiyan` | `huajie_zhiyan.adaptFactor` | double | 0.3（0.0 ~ 1.0） | 每层适应性减伤比例 | `huajie_zhiyan`（已落地） |
| `huajie_zhiyan` | `huajie_zhiyan.decaySeconds` | int | 20（1 ~ 3600） | 记忆保留时间（秒） | `huajie_zhiyan`（已落地） |
| `huajie_zhiyan` | `huajie_zhiyan.healthPerResistance` | double | 1.0（0.0 ~ 1000.0） | 每点虚数抗性换算的最大生命值（ADDITION） | `huajie_zhiyan`（已落地） |
| `aomie` | `aomie.adaptFactor` | double | 0.5（0.0 ~ 1.0） | 每层适应性减伤比例 | `aomie`（已落地） |
| `aomie` | `aomie.decaySeconds` | int | 20（1 ~ 3600） | 记忆保留时间（秒） | `aomie`（已落地） |
| `aomie` | `aomie.healthPerResistance` | double | 2.0（0.0 ~ 1000.0） | 每点虚数抗性换算的最大生命值（ADDITION） | `aomie`（已落地） |
| （全局） | `adaptation.maxCount` | int | 4（1 ~ 1000） | 同一伤害类型最多叠几层适应性 | `adaptation`（已落地，S5 使用） |

## kosma_3rd 系列（宿主类 `items\Kosma.java`，物品 id `kosma`）

| 变体 id | 旧配置段.键 | 类型 | 默认值（旧上下界） | 用途 | 建议归哪个新段 |
|---|---|---|---|---|---|
| `kosma` | `kosma.attackSpeedPercent` | double | 0.08（-10.0 ~ 100.0） | 手持近战武器时攻速乘数（MULTIPLY_BASE，0.08 = +8%） | `kosma`（已落地） |
| `kosma` | `kosma.attackDamagePercent` | double | 0.05（-10.0 ~ 100.0） | 手持近战武器时攻击伤害乘数（+5%） | `kosma`（已落地） |
| `liming_zhi_shao` | `liming_zhi_shao.attackSpeedPercent` | double | 0.15（-10.0 ~ 100.0） | 同上，+15% | `liming_zhi_shao`（已落地） |
| `liming_zhi_shao` | `liming_zhi_shao.attackDamagePercent` | double | 0.1（-10.0 ~ 100.0） | 同上，+10% | `liming_zhi_shao`（已落地） |
| `liming_zhi_shao` | `liming_zhi_shao.critChancePercent` | double | 0.05（0.0 ~ 100.0） | 手持近战武器时暴击几率加成（ADDITION，0.05 = +5%） | `liming_zhi_shao`（已落地） |
| `xuguang` | `xuguang.attackSpeedPercent` | double | 0.25（-10.0 ~ 100.0） | 同上，+25% | `xuguang`（已落地） |
| `xuguang` | `xuguang.attackDamagePercent` | double | 0.2（-10.0 ~ 100.0） | 同上，+20% | `xuguang`（已落地） |
| `xuguang` | `xuguang.critDamagePercent` | double | 0.3（0.0 ~ 100.0） | 手持近战武器时暴击伤害加成（ADDITION，0.3 = +30%） | `xuguang`（已落地） |

备注（三系列共同）：
- 三系列共用 tcclib 全局键 `imaginary_infection_by_tier.*`、`imaginary_infection.*`、`curio_removable_by_tier.*`，本表不再重复列出。
- 旧工程 aponia 系三个类逐行同构、kalpas 系三档差异只有 `healthPerResistance` 与 `adaptFactor`，kosma 系差异只有攻速/攻伤与暴击键，因此新工程每个变体独立一段、键名与旧段 1:1，`tacz-common.toml` 可整段搬。
- 暴击键走 tcclib 的 `CoreAttributes.CRIT_CHANCE` / `CRIT_DAMAGE`（旧工程是 `TccAttributes`），键名与数值口径不变。

## 未纳入本切片

| 变体 id | 说明 |
|---|---|
| `tianhui` | 属 `su_3rd` 系列（宿主类 `items\Su.java`），不在 S4 饰品切片文件清单内。旧配置段 `tianhui`：`maxHealthReduction` -0.5、`resistanceScale` 0.01、`minDamageFactor` 0.1、`resistanceLevel` 1 —— 键名与上下界已在 su 切片核对并落地到 `XlvbConfig`（见上方 su_3rd 表）。 |

## 与 tcclib 全局配置的关系

本切片没有新增任何 tcclib 侧配置键；`curio_removable_by_tier.*`（S3 已建）由 `XlBoundCurioItem.isTierRemovable` 读取，决定「未带崩坏结晶时能否卸下」，与上表的数值键无耦合。
