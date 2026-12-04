# S4 第 4 批交付报告（eden_3rd / hua_3rd / mebius_3rd / pado_3rd / vill_v_3rd）

档位依据 `data/xlvergilbaubles/key_tiers/key_tiers.json` 实读：5 个宿主类均为 T1、第二变体 T2、第三变体 T3。
宿主类统一改为 `extends XlBoundCurioItem`（绑定语义全在基类，未覆写任何一条）；UUID 全部 `uuidFor(变体 id, 属性)` 派生。
旧实现路径前缀（下文简记 `old\`）：`D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\java\com\xlxyvergil\tcc\items\curios\bound\`

## 1. 逐变体实现

| 变体 | 档 | 属性 / 效果 | 旧文件行 |
|---|---|---|---|
| `eden` | T1 | 虚数抗性 `1.0+progress` ADDITION；`BULLET_GUNDAMAGE` × `-0.8` MULTIPLY_BASE（无条件）；手枪限制；`applyAura` 半径 36 内玩家/女仆共用一层随机正面效果（30s, amp 0），冷却 15s | `old\Eden.java:59-73,96-116` |
| `cuiyao_zhi_ge` | T2 | 同上，仅 amp 1（文案色 WHITE） | `old\CuiyaoZhiGe.java`（逐行同构） |
| `huangjin` | T3 | 同上，amp 2（色 RED） | `old\Huangjin.java`（逐行同构） |
| `hua` | T1 | 虚数抗性常驻；近战门槛下 `ARMOR`/`ARMOR_TOUGHNESS` × `0.20` MULTIPLY_TOTAL，门槛不满足时**同 UUID 声明 0.0** | `old\Hua.java:63-74` |
| `duchen_zhi_yu` | T2 | 同上，比例 `0.50` | `old\DuchenZhiYu.java` |
| `fusheng` | T3 | 比例改由佩戴者实击虚数抗性推导 `resistanceValue/100`；`dependsOnOtherAttributes`；tooltip 追加「受虚数抗性影响」 | `old\Fusheng.java:56-89` |
| `mebius` | T1 | 虚数抗性；狙击门槛下全属性 `记录类型数 × 0.001` MULTIPLY_BASE，否则清零；`recordKill` 记账（上限 100 型） | `old\Mebius.java:76-152` |
| `shijie_zhi_she` | T2 | 同上，`0.005` | `old\ShijieZhiShe.java` |
| `wuxian` | T3 | 同上，`0.01` | `old\Wuxian.java` |
| `pado_philipis` | T1 | 虚数抗性；霰弹枪限制；`rollFishingBonus` 按 `0.0001` 给下界之星/龙蛋；`applyDropDoubling` 按抗性概率把每堆掉落 `grow(count)` | `old\PadoPhilipis.java:52-119` |
| `lueji_zhi_shou` | T2 | 同上（仅文案色） | `old\LuejiZhiShou.java` |
| `kongmeng` | T3 | 同上（仅文案色） | `old\Kongmeng.java` |
| `vill_v` | T1 | 虚数抗性；重武器（rpg/mg）下每 15s 把黄心补到 100（`max`，只抬不压）；卸载只摘抗性 | `old\VillV.java:55-99` |
| `yuxi_zhixia` | T2 | 同上，200 / 15s | `old\YuxiZhixia.java` |
| `luoxuan` | T3 | 同上，400 / 5s | `old\Luoxuan.java` |

## 2. 与旧实现的有意偏离

1. **单位**：旧 tooltip 把比例 `×100` 后配 `"%.0f%%"`；新工程配置存比例、`modifierPercent(比例)` 内部 ×100。唯一例外：Mebius 的 `%.1f` 累计加成行不走修饰符 API，代码里显式 `×100` 并在注释标明。
2. **非法 UUID**：旧 5 族 12+ 处 `UUID.fromString` 字面量全删；Mebius 全属性 UUID = `uuidFor(变体id + ".all_attributes", MAX_HEALTH)`（`applyAllAttributesModifier` 对每个属性复用同一 UUID，故只需一个稳定派生值）。
3. **条件属性兜底**：旧华族/梅比乌斯族用 `removeModifier` 清条件属性 —— 该方法在声明收集模式下是**空操作**，搬过来等于不摘。改为「恒声明 + 值 0.0」，非收集模式写入 0 值同 UUID 修饰符，效果与旧的清除等价。
4. **配置键拆分**：旧梅比乌斯三档共享 `shesha_line.killTypeRecordLimit`，新工程按「段名 = 变体 id」契约拆成 3 个键（默认值仍 100）。
5. **tooltip 收敛**：旧三档共享 `item.tcc.golden.*` / `item.tcc.dream.*` / `item.tcc.infinite.*`，改为按变体 id 分组；色阶沿用前 3 批约定 GOLD/WHITE/RED；eden 族旧三行文案合并为一行 `aura`（参数：半径、等级）。
6. **未"修正"的旧语义**：eden 族枪伤修饰符旧实现不看武器类型恒施加，保持；帕朵掉落翻倍旧实现直取 `getSource().getEntity()`（不经 `MaidCompat.resolveOwnerPlayer`，女仆代杀不翻倍），保持。
7. **静态入口返回值**：`applyAura` 返回受益者数、`recordKill` 返回是否新类型、`rollFishingBonus` 返回额外物品、`applyDropDoubling` 返回翻倍堆数（旧为 void），便于 S5 判定与测试。

## 3. 新增配置键（`config\XlvbConfig.java`，34 键）

| 段 | 键 | 默认 | 范围 | 单位 |
|---|---|---|---|---|
| `eden` / `cuiyao_zhi_ge` / `huangjin` | `auraRange` | 36.0 | 1~512 | 格 |
| 同上 | `cooldownSeconds` | 15 | 1~3600 | 秒 |
| 同上 | `buffDurationSeconds` | 30 | 1~3600 | 秒 |
| 同上 | `buffAmplifier` | 0 / 1 / 2 | 0~255 | 等级（0=I） |
| 同上 | `gunDamagePercent` | -0.8 | -1.0~0.0 | 比例（负=削弱，MULTIPLY_BASE） |
| `hua` / `duchen_zhi_yu` | `armorPercent` | 0.20 / 0.50 | -10~100 | 比例（MULTIPLY_TOTAL） |
| `mebius` / `shijie_zhi_she` / `wuxian` | `perTypeBonus` | 0.001 / 0.005 / 0.01 | 0~100 | 比例（每类型，MULTIPLY_BASE） |
| 同上 | `killTypeRecordLimit` | 100 | 1~10000 | 类型数 |
| `pado_philipis` / `lueji_zhi_shou` / `kongmeng` | `specialFishChance` | 0.0001 | 0~1 | 比例 |
| `vill_v` / `yuxi_zhixia` / `luoxuan` | `absorptionAmount` | 100 / 200 / 400 | 1~100000 | 黄心点数 |
| 同上 | `absorptionIntervalSeconds` | 15 / 15 / 5 | 1~3600 | 秒 |

`fusheng` 无配置键（比例由抗性推导，旧实现同）；本批未改动任何既有键。

## 4. 未搬运（TODO，因新工程缺 API 或属监听器切片）

- `TODO(S5)` eden 族「窒息/溺水/挤压免疫」旧 tooltip 行：需 `LivingEntity` 伤害拦截，S5 分派器补；当前未显示也未实装，避免空承诺。
- `TODO(S5)` 帕朵族「摔落免疫」「钓鱼速度」：需 `LivingFallEvent` / 钓鱼速度钩子，S5 补。
- `TODO(S5)` 帕朵族 Lootr 高亮 4 行 + 刷怪笼高亮 3 行：旧工程独有兼容层（`LootrCompat`），新工程无对应。
- `TODO(S5)` 帕朵族「门形彩蛋」`pado_door_easter_egg`（enabled/chance/radius）：纯事件监听器逻辑。
- `TODO(S5)` 需分派器接线：`Eden.applyAura(ServerLevel, wearer)` + `Eden.auraCooldownTicks(stack)`；`Mebius.recordKill(killer, killed)`；`PadoPhilipis.rollFishingBonus(ServerPlayer)` / `applyDropDoubling(attacker, List<ItemEntity>)`。本批 5 个类**零** `@SubscribeEvent`、零 `UnsupportedOperationException`。

## 5. 构建

`mc_gradle` clean（4s）→ build（13s），**exit code 0**，无 error（仅既有 14 条 deprecation 警告）。
产物：`build\libs\xlvergilbaubles-0.1.0.jar`，**191,943 字节**（2026-12-05 01:48）。

## 6. 待补 lang 键（21 个，归 S11）

- `tooltip.xlvergilbaubles.{eden,cuiyao_zhi_ge,huangjin}.aura`（半径、等级）、`.cooldown`（秒）
- `item.xlvergilbaubles.{mebius,shijie_zhi_she,wuxian}.curio_effect`、`.curio_effect_current`（均 `%s` 已格式化百分数）
- `tooltip.xlvergilbaubles.{pado_philipis,lueji_zhi_shou,kongmeng}.fish`、`.loot`
- `item.xlvergilbaubles.{vill_v,yuxi_zhixia,luoxuan}.effect`（间隔秒、吸收量）

华族、`affected_by_imaginary_resistance`、护甲/韧性属性名、绑定行均复用既有键，无需新增。
