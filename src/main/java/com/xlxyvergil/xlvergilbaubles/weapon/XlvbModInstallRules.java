package com.xlxyvergil.xlvergilbaubles.weapon;

import java.util.Map;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自己的武器改装件系列配对规则（双端通用安装校验器，不改动 TCCLib）。
 *
 * <p><b>判定粒度是宿主物品 ID</b>：同一系列的三个档位/变体共用一个物品 id，因此同组内允许任意变体互相搭配；
 * 不使用变体 NBT、等级或系列字符串参与判定。逐火之蛾与神之键按主题及武器限制配成 13 组：</p>
 * <ol>
 *   <li>狙击：{@code xiora} ↔ {@code seven_thunders}</li>
 *   <li>狙击：{@code mebius} ↔ {@code wangshi_de_sheying}</li>
 *   <li>手枪：{@code eden} ↔ {@code eden_star}</li>
 *   <li>手枪：{@code summer_beach} ↔ {@code heaven_fire_judgment}</li>
 *   <li>冲锋枪：{@code griseo} ↔ {@code qianjie_yicheng}</li>
 *   <li>步枪：{@code su} ↔ {@code wanwu_xiumian}</li>
 *   <li>重武器：{@code vill_v} ↔ {@code xukong_wancang}</li>
 *   <li>近战：{@code hua} ↔ {@code yuduchen}</li>
 *   <li>近战：{@code kosma} ↔ {@code dizang_yuhun}</li>
 *   <li>近战：{@code kalpas} ↔ {@code imer}</li>
 *   <li>霰弹：{@code aponia} ↔ {@code wangshi_de_kuqiu}</li>
 *   <li>霰弹：{@code pado_philipis} ↔ {@code wangshi_de_huanmeng}</li>
 *   <li>终章特殊件：{@code zhen_wo} ↔ {@code heiyuan_baihua}</li>
 * </ol>
 *
 * <p>安装逐火之蛾件时检查当前神之键槽的全部已安装件，安装神之键件时反向检查逐火之蛾槽；另一槽为空、或只有同组
 * 物品时放行，跨组拒绝。事件计数件与 TCC 的普通/特殊/赋能组不参与本规则。同组不同变体按物品 ID 自然放行。</p>
 */
public final class XlvbModInstallRules {

    /** TCC 自己的容量规则为 100；xlvb 系列配对随后执行，不改其它校验器。 */
    public static final int PRIORITY = 200;

    private static final String FLAME_MOTH_GROUP = "flame_moth";
    private static final String DIVINE_KEY_GROUP = "divine_key";

    /** 宿主物品注册名（命名空间固定为 xlvergilbaubles）→ 系列组号 1..13。 */
    private static final Map<String, Integer> ITEM_GROUP = Map.ofEntries(
            // 1: 狙击 · 渡鸦 ↔ 裁决（整个七雷物品）
            Map.entry("xiora", 1), Map.entry("seven_thunders", 1),
            // 2: 狙击 · 梅比乌斯 ↔ 往世的蛇影
            Map.entry("mebius", 2), Map.entry("wangshi_de_sheying", 2),
            // 3: 手枪 · 伊甸 ↔ 伊甸之星
            Map.entry("eden", 3), Map.entry("eden_star", 3),
            // 4: 手枪 · 凯文 ↔ 天火
            Map.entry("summer_beach", 4), Map.entry("heaven_fire_judgment", 4),
            // 5: 冲锋枪 · 格蕾修 ↔ 千界一乘
            Map.entry("griseo", 5), Map.entry("qianjie_yicheng", 5),
            // 6: 步枪 · 苏 ↔ 万物休眠
            Map.entry("su", 6), Map.entry("wanwu_xiumian", 6),
            // 7: 重武器 · 维尔薇 ↔ 虚空万藏
            Map.entry("vill_v", 7), Map.entry("xukong_wancang", 7),
            // 8: 近战 · 华 ↔ 羽渡尘
            Map.entry("hua", 8), Map.entry("yuduchen", 8),
            // 9: 近战 · 科斯魔 ↔ 地藏御魂
            Map.entry("kosma", 9), Map.entry("dizang_yuhun", 9),
            // 10: 近战 · 千劫 ↔ 伊默尔
            Map.entry("kalpas", 10), Map.entry("imer", 10),
            // 11: 霰弹 · 阿波尼亚 ↔ 往世的苦囚
            Map.entry("aponia", 11), Map.entry("wangshi_de_kuqiu", 11),
            // 12: 霰弹 · 帕朵菲利斯 ↔ 往世的幻梦
            Map.entry("pado_philipis", 12), Map.entry("wangshi_de_huanmeng", 12),
            // 13: 终章特殊件 · 真我 ↔ 黑渊白花
            Map.entry("zhen_wo", 13), Map.entry("heiyuan_baihua", 13)
    );

    private static boolean registered;

    private XlvbModInstallRules() {
    }

    /** 在模组公共构造期调用一次：双端注册到 TCCLib 的通用安装校验器链。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WeaponModInstallRules.register(PRIORITY, XlvbModInstallRules::canInstall);
    }

    /**
     * 宿主物品注册 ID → 系列组号；非 xlvb 宿主、事件计数件或尚未注册的物品返回 0（本规则不限制）。
     * 仅看物品注册 ID，同物品不同档位/NBT 得到相同组号。
     */
    public static int groupOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !Xlvergilbaubles.MODID.equals(id.getNamespace())) {
            return 0;
        }
        return ITEM_GROUP.getOrDefault(id.getPath(), 0);
    }

    /**
     * TCCLib 通用校验器入口。仅当候选卡进入 xlvb 的逐火之蛾或神之键组时检查另一侧槽位；
     * 其它目标组、移除/空候选、未知宿主一律放行，交由库原本的准入检查处理。
     */
    public static boolean canInstall(WeaponModInstallContext context) {
        if (context == null) {
            return true;
        }
        boolean allowed = checkSeriesPair(context);
        if (allowed) {
            // 只入队，不在这里改物品；服务端 tick 末尾等改装件真正进入槽位后再按绑定者属性生成快照。
            com.xlxyvergil.xlvergilbaubles.event.XlvbBoundSnapshotInstaller.queue(context);
        }
        return allowed;
    }

    private static boolean checkSeriesPair(WeaponModInstallContext context) {
        boolean targetFlame = isOwnGroup(context.group(), FLAME_MOTH_GROUP);
        boolean targetDivine = isOwnGroup(context.group(), DIVINE_KEY_GROUP);
        if (!targetFlame && !targetDivine) {
            return true;
        }
        int candidateGroup = groupOf(context.candidate());
        if (candidateGroup == 0) {
            return true;
        }
        String oppositePath = targetFlame ? DIVINE_KEY_GROUP : FLAME_MOTH_GROUP;
        for (int ordinal = 0; ordinal < context.slotCount(); ordinal++) {
            WeaponModSlotGroup installedGroup = WeaponModSlots.groupOfOrdinal(ordinal);
            if (installedGroup == null || !isOwnGroup(installedGroup.id(), oppositePath)) {
                continue;
            }
            ItemStack installed = context.slot(ordinal);
            int installedGroupNumber = groupOf(installed);
            if (installedGroupNumber != 0 && installedGroupNumber != candidateGroup) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOwnGroup(ResourceLocation id, String path) {
        return id != null && Xlvergilbaubles.MODID.equals(id.getNamespace()) && path.equals(id.getPath());
    }
}
