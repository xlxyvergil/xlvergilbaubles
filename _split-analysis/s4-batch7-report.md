# 第 7 批（S4）交付报告 —— eden_tdk / imer_tdk / kuqiu_tdk

## 1 逐变体（档位以 curio_variants JSON 为准；旧文件均在 `TaczCurios 1.20.1/.../items/curios/bound/`）

| 变体 | 档 | 属性 / 效果 | 旧文件行号 |
|---|---|---|---|
| `eden_star` | T1 | 无属性。手枪限制。半径 16 格内存在手持手枪的佩戴者（玩家/女仆）时，取消非玩家/非女仆实体的传送 | `EdenStar.java` L51-53、L85-121、L127-129 |
| `tuntian_zhijian` | T2 | 同上，半径 32 格（同构类，仅配置不同） | `TuntianZhijian.java` 全类 |
| `qidian_chonggou` | T3 | 同上，半径 64 格；额外：手枪枪伤转虚数伤害 | `QidianChonggou.java` L85-95（转伤）|
| `imer` | T1 | 近战限制。手持近战时 `ATTACK_DAMAGE` +0.1（`MULTIPLY_BASE`） | `Imer.java` L31-40、L64-69 |
| `dominance_key` | T2 | 近战限制。`ATTACK_DAMAGE` += 虚数抗性 × 0.5；近战命中追加 = 虚数抗性（4 位取整）虚数伤害 | `DominanceKey.java` L41-47、L74-94、L118-135 |
| `meta_morph` | T3 | 近战限制。`ATTACK_DAMAGE` += 虚数抗性；`LIFE_STEAL` += 抗性 × 0.01；命中追加 `(抗性/100)×攻伤×1.0` 虚数伤害 + 施加侵染 | `MetaMorph.java` L47-57、L86-112、L126-148 |
| `wangshi_de_kuqiu` | T1 | 无属性。霰弹限制。每 20 tick 对半径 64 格内敌对生物（排除自己/玩家/女仆/死亡）施加 3 层虚数侵染，持续 15s | `WangshiDeKuqiu.java` L54-77、L83-86 |
| `wangshi_de_kuqiu_mingzhiqi` | T2 | 同上，侵染 6 层（同构类） | `WangshiDeKuqiuMingzhiqi.java` 全类 |
| `shenen_jiejie` | special | 同上，侵染 9 层；额外：霰弹枪伤转虚数伤害 | `ShenenJiejie.java` L56-68、L71-93 |

T1 的攻伤是唯一带「手持近战」门控的；T2/T3 的攻伤与生命偷取在旧实现里就是**不看武器**（由实体虚数抗性换算），本批忠实保留（可疑但无 bug 证据）。

## 2 与旧实现的有意偏离

1. **基类**：三档从旧 `BoundCurioItem` 改为 `XlBoundCurioItem`，绑定/可卸/掉落语义走新基类（旧 UUID 字面量全部改为 `uuidFor(variantId, attr)` 派生）。
2. **事件折叠**：旧的 5×3=15 个 `EntityTeleportEvent` 订阅、3 个 `onGunHurtPre`、3 个 `onLivingHurt` 全部折叠为静态入口（见第 4 节），本批 0 个 `@SubscribeEvent`。
3. **转伤看武器**：旧 T3 `qidian_chonggou` / special `shenen_jiejie` 只判佩戴不看武器（任意枪都转）；新实现要求手持本系列武器（手枪 / 霰弹），与 `getWeaponTypeRestriction()` 一致。
4. **传送封锁合并扫描**：旧实现三档各自订阅、各扫一遍；新实现一次（按三档最大半径收集女仆）后逐档按自身半径判定，语义等价。
5. **生命偷取全档声明**：旧只有 T3 声明 `LIFE_STEAL`；新实现三档都声明（T1/T2 写 `0.0`），遵守「全档兜底、禁止 removeModifier」契约。
6. **T2 系数进配置**：旧 `DominanceKey` 的 `× 0.5` 是硬编码，现为 `dominance_key/attackDamagePerResistance`（默认 0.5，行为不变）。
7. **侵染派发**：旧 aura 直调 `ImaginaryConversionHelper.applyInfection(target, host, level, seconds)`（与旧 TccAttributeEvents 同名语义），保持不变；伤害追加统一走 `XlvbImaginaryHandler.applyImaginaryDamage`（带重入保护 + `bypasses_cooldown`）。
8. **tooltip 的转伤行**：改用已存在的共用键 `tooltip.xlvergilbaubles.gun_to_imaginary`（旧为 `tcc.tooltip.gun_to_imaginary`），同时省掉两个待补 lang key。

## 3 新增配置键（`config/XlvbConfig.java`，段名 = 变体 id）

| 段 | 键 | 默认 | 范围 | 单位 |
|---|---|---|---|---|
| `eden_star` | `teleportRange` | 16.0 | 1–512 | 格 |
| `tuntian_zhijian` | `teleportRange` | 32.0 | 1–512 | 格 |
| `qidian_chonggou` | `teleportRange` | 64.0 | 1–512 | 格 |
| `imer` | `attackDamageBonus` | 0.1 | 0.0–10.0 | 比例（`MULTIPLY_BASE`）|
| `dominance_key` | `attackDamagePerResistance` | 0.5 | 0.0–100.0 | 点数/点抗性（`ADDITION`）|
| `meta_morph` | `lifeStealPerResistance` | 0.01 | 0.0–1.0 | 点数/点抗性 |
| `meta_morph` | `imaginaryDamageScale` | 1.0 | 0.0–1000.0 | 倍率 |
| `wangshi_de_kuqiu` | `auraRadius` / `infectionLevel` / `infectionDurationSeconds` | 64.0 / 3 / 15 | 1–512 / 1–99 / 1–3600 | 格 / 层 / 秒 |
| `wangshi_de_kuqiu_mingzhiqi` | 同上三键 | 64.0 / 6 / 15 | 同上 | 同上 |
| `shenen_jiejie` | 同上三键 | 64.0 / 9 / 15 | 同上 | 同上 |

## 4 S5 入口方法清单

| 签名 | 事件 / 优先级 / 触发条件 |
|---|---|
| `EdenStar.blocksTeleport(@Nullable Entity)` | `EntityTeleportEvent` 的 5 个子类（EnderEntity / EnderPearl / ChorusFruit / TeleportCommand / SpreadPlayersCommand），NORMAL；返回 true 时 `setCanceled(true)` |
| `EdenStar.shouldConvert(EntityHurtByGunEvent.Pre)` | 转伤门已由 `ImaginaryConversionHelper.registerConversionGate` 静态登记（helper 内部 HIGH） |
| `Imer.isOwnImaginarySource(@Nullable DamageSource)` | `LivingHurtEvent` LOWEST 第一道过滤（虚数伤害直接跳过，防自激） |
| `Imer.imaginaryDamageBonus(@Nullable LivingEntity)` | 纯数值：T2 = 抗性，T3 = 抗性/100×攻伤×倍率；供面板/调试 |
| `Imer.onMeleeHurt(@Nullable LivingEntity attacker, @Nullable LivingEntity target)` | `LivingHurtEvent` LOWEST；服务端、攻击者为主动来源、佩戴 dominance_key / meta_morph、手持近战、目标未濒死；T3 追加侵染 |
| `WangshiDeKuqiu.applyInfectionAura(@Nullable LivingEntity host, @Nullable ItemStack stack)` | Curios `curioTick` 已接（每 20 tick）；也可由 S5 手动补一次（服务端、存活、手持霰弹） |
| `WangshiDeKuqiu.shouldConvert(EntityHurtByGunEvent.Pre)` | 转伤门已静态登记（仅 shenen_jiejie 档通过） |

本批**不涉及**定身/减速、弹药回补、溅射，因此未调用 `SpeedZeroHelper`（已废弃）、`AmmoRegenHelper`、`SplashMagic`。

## 5 未搬部分 / TODO

无 `TODO(S5)`、无桩、无 `UnsupportedOperationException`。任务书给出的三条「已知特殊点」经逐行核对旧 1.20.1 源码**均不成立**，故不设占位：
- `imer` 三档不涉及 `ProjectileImpactEvent` / `EntityJoinLevelEvent`，无箭矢增益或转化；
- `shenen_jiejie` 不订阅 `LivingDeathEvent` / `LivingDamageEvent`，无免死/复活/血量兜底；
- `eden_star` 线（T1/T2/T3）无任何治疗或复生效果，只有传送封锁（+T3 转伤）。

## 6 构建结果与待补 lang key

- `mc_gradle` clean → build：**BUILD SUCCESSFUL**，exit code **0**，耗时 **4s + 14s**，jar `build/libs/xlvergilbaubles-0.1.0.jar` = **267171 字节**；仅 14 条既有 `[removal]` 警告（`ResourceLocation(String,String)`、`SlotTypeMessage`），与本批无关。
- 待补 lang key（`assets/xlvergilbaubles/lang/zh_cn.json` + `en_us.json`，S11）：
  `item.xlvergilbaubles.eden_star.key_effect`（1×int 半径）、`item.xlvergilbaubles.tuntian_zhijian.key_effect`（同上）、`item.xlvergilbaubles.qidian_chonggou.key_effect`（同上）、`item.xlvergilbaubles.imer.melee_only`（无参）、`item.xlvergilbaubles.dominance_key.special_damage`（1×字符串 %.2f）、`item.xlvergilbaubles.meta_morph.special_damage`（同上）、`item.xlvergilbaubles.meta_morph.infection`（无参）、`item.xlvergilbaubles.wangshi_de_kuqiu.key_effect`（2×int：半径、层数）、`item.xlvergilbaubles.wangshi_de_kuqiu_mingzhiqi.key_effect`（同上）、`item.xlvergilbaubles.shenen_jiejie.key_effect`（同上）。
- 复用已存在键：`tooltip.xlvergilbaubles.gun_to_imaginary`、`tooltip.xlvergilbaubles.affected_by_imaginary_resistance`、`attribute` 属性名、`item.xlvergilbaubles.<变体>`（物品名，S11 统补）。
