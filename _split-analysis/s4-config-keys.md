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

## 未纳入本切片

| 变体 id | 说明 |
|---|---|
| `tianhui` | 属 `su_3rd` 系列（宿主类 `items\Su.java`），不在 S4 饰品切片文件清单内。旧配置段 `tianhui`：`maxHealthReduction` -0.5、`resistanceScale` 0.01、`minDamageFactor` 0.1、`resistanceLevel` 1 —— 键名与上下界留给 su 切片核对后再落 `XlvbConfig`，本切片**未**添加这些键。 |

## 与 tcclib 全局配置的关系

本切片没有新增任何 tcclib 侧配置键；`curio_removable_by_tier.*`（S3 已建）由 `XlBoundCurioItem.isTierRemovable` 读取，决定「未带崩坏结晶时能否卸下」，与上表的数值键无耦合。
