package com.xlxyvergil.xlvergilbaubles.weapon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * xlvb 逐火之蛾 → 神之键联动卸载的空位门槛纯 Java 验证。
 *
 * <p>槽位变动事件、卸载 API 与事务回滚由 XLVLib 承担；这里只验证 xlvb 自己的“卸下逐火之蛾前
 * 背包+快捷栏至少两格空位”判断。</p>
 */
class XlvbUninstallLinkageTest {

    @Test
    void uninstallingFlameMothRequiresAtLeastTwoEmptyStorageSlotsBeforeClick() {
        assertFalse(XlvbModUninstallRules.mayUninstallFlame(0));
        assertFalse(XlvbModUninstallRules.mayUninstallFlame(1));
        assertTrue(XlvbModUninstallRules.mayUninstallFlame(2));
        assertTrue(XlvbModUninstallRules.mayUninstallFlame(36));
    }
}
