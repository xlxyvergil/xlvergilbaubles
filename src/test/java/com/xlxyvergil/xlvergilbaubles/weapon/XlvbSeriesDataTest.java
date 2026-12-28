package com.xlxyvergil.xlvergilbaubles.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.xlxyvergil.xlvergilbaubles.weapon.XlvbSeriesTable.Series;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbSeriesTable.Side;

/**
 * 用真实数据包 {@code data/xlvergilbaubles/weapon_mods/*.json} 校验宿主映射：每个变体定义指向的 icon 宿主必须
 * 在 {@link XlvbSeriesTable} 中且侧别与 slotGroups 一致；每个宿主都必须有对应定义，系列名与预期配对吻合。
 * 纯 Java 读取项目资源文本，不启动 Minecraft。
 */
class XlvbSeriesDataTest {

    private static final String FLAME_SLOT = "xlvergilbaubles:flame_moth";
    private static final String DIVINE_SLOT = "xlvergilbaubles:divine_key";
    private static final String EVENT_SLOT = "xlvergilbaubles:event_record";
    private static final String EVENT_ICON = "xlvergilbaubles:event_charm";

    private static final Pattern SERIES = Pattern.compile("\"series\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ICON = Pattern.compile("\"icon\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SLOT_GROUPS = Pattern.compile("\"slotGroups\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");

    private record Definition(String id, String series, String icon, List<String> slotGroups) {
    }

    private static List<Definition> definitions() throws IOException {
        Path dir = Path.of("src", "main", "resources", "data", "xlvergilbaubles", "weapon_mods");
        assertTrue(Files.isDirectory(dir), "应在工程根目录运行测试；找不到 " + dir.toAbsolutePath());
        List<Path> files;
        try (Stream<Path> listed = Files.list(dir)) {
            files = listed.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted().collect(Collectors.toList());
        }
        List<Definition> out = new ArrayList<>();
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            String id = fileName.substring(0, fileName.length() - ".json".length());
            String json = Files.readString(file, StandardCharsets.UTF_8);
            String series = field(SERIES, json, id, "series");
            String icon = field(ICON, json, id, "icon");
            Matcher groups = SLOT_GROUPS.matcher(json);
            assertTrue(groups.find(), id + ".json 缺少 slotGroups");
            List<String> slotGroups = new ArrayList<>();
            Matcher quoted = QUOTED.matcher(groups.group(1));
            while (quoted.find()) {
                slotGroups.add(quoted.group(1));
            }
            out.add(new Definition(id, series, icon, List.copyOf(slotGroups)));
        }
        return out;
    }

    private static String field(Pattern pattern, String json, String id, String name) {
        Matcher matcher = pattern.matcher(json);
        assertTrue(matcher.find(), id + ".json 缺少 " + name);
        return matcher.group(1);
    }

    /** 数据文件声明的系列名（宿主自己的定义）→ 预期宿主；同时验证 13 组逐火 _3rd ↔ 神之键 _tdk 的既有主题配对。 */
    private static Map<String, String> expectedHostSeries() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("xiora", "raven_3rd");
        expected.put("seven_thunders", "seven_thunders_tdk");
        expected.put("mebius", "mebius_3rd");
        expected.put("wangshi_de_sheying", "sheying_tdk");
        expected.put("eden", "eden_3rd");
        expected.put("eden_star", "eden_tdk");
        expected.put("summer_beach", "heaven_fire_3rd");
        expected.put("heaven_fire_judgment", "heaven_fire_tdk");
        expected.put("griseo", "griseo_3rd");
        expected.put("qianjie_yicheng", "qianjie_tdk");
        expected.put("su", "su_3rd");
        expected.put("wanwu_xiumian", "wanwu_tdk");
        expected.put("vill_v", "vill_v_3rd");
        expected.put("xukong_wancang", "xukong_tdk");
        expected.put("hua", "hua_3rd");
        expected.put("yuduchen", "yuduchen_tdk");
        expected.put("kosma", "kosma_3rd");
        expected.put("dizang_yuhun", "dizang_tdk");
        expected.put("kalpas", "kalpas_3rd");
        expected.put("imer", "imer_tdk");
        expected.put("aponia", "aponia_3rd");
        expected.put("wangshi_de_kuqiu", "kuqiu_tdk");
        expected.put("pado_philipis", "pado_3rd");
        expected.put("wangshi_de_huanmeng", "huanmeng_tdk");
        expected.put("zhen_wo", "finale_3rd");
        expected.put("heiyuan_baihua", "finale_tdk");
        return expected;
    }

    @Test
    void everySeriesVariantTargetsAMappedHostWithMatchingSideAndSeries() throws IOException {
        List<Definition> definitions = definitions();
        Map<String, String> expectedSeries = expectedHostSeries();

        assertEquals(136, definitions.size(), "weapon_mods 定义总数（37 逐火 + 37 神之键 + 62 事件）");
        assertEquals(expectedSeries.keySet(), XlvbSeriesTable.hosts().keySet(), "映射表宿主集合与数据包预期不一致");

        Map<String, String> seriesSeenByHost = new HashMap<>();
        Map<String, Integer> variantCountByHost = new HashMap<>();
        int flameDefinitions = 0;
        int divineDefinitions = 0;
        int eventDefinitions = 0;
        for (Definition definition : definitions) {
            assertEquals(1, definition.slotGroups().size(),
                    definition.id() + ".json 应只声明一个 slotGroups 目标，实际 " + definition.slotGroups());
            String slot = definition.slotGroups().get(0);
            if (EVENT_SLOT.equals(slot)) {
                eventDefinitions++;
                assertEquals("event", definition.series(), definition.id() + " 事件计数件系列");
                assertEquals(EVENT_ICON, definition.icon(), definition.id() + " 事件计数件宿主图标");
                assertNull(XlvbSeriesTable.seriesOfPath("event_charm"), "事件计数件不得进入配对表");
                continue;
            }
            Side expectedSide;
            if (FLAME_SLOT.equals(slot)) {
                expectedSide = Side.FLAME_MOTH;
                flameDefinitions++;
            } else if (DIVINE_SLOT.equals(slot)) {
                expectedSide = Side.DIVINE_KEY;
                divineDefinitions++;
            } else {
                fail(definition.id() + ".json 出现未知 slotGroups：" + slot);
                continue;
            }
            String prefix = "xlvergilbaubles:";
            assertTrue(definition.icon().startsWith(prefix),
                    definition.id() + ".json 的 icon 应指向 xlvb 宿主物品：" + definition.icon());
            String host = definition.icon().substring(prefix.length());
            Series mapped = XlvbSeriesTable.seriesOfPath(host);
            assertNotNull(mapped, definition.id() + ".json 的宿主 " + host + " 未登记到配对表");
            assertEquals(expectedSide, mapped.side(),
                    definition.id() + ".json 的 slotGroups=" + slot + " 与映射表宿主 " + host + " 的侧别不一致");
            String previousSeries = seriesSeenByHost.putIfAbsent(host, definition.series());
            if (previousSeries != null) {
                assertEquals(previousSeries, definition.series(),
                        "同一宿主 " + host + " 的所有变体定义必须共享同一 series");
            }
            variantCountByHost.merge(host, 1, Integer::sum);
        }

        assertEquals(37, flameDefinitions, "逐火之蛾变体定义数");
        assertEquals(37, divineDefinitions, "神之键变体定义数");
        assertEquals(62, eventDefinitions, "事件计数件定义数");

        for (Map.Entry<String, String> expected : expectedSeries.entrySet()) {
            String host = expected.getKey();
            Series mapped = XlvbSeriesTable.seriesOfPath(host);
            assertNotNull(mapped, host);
            assertEquals(expected.getValue(), seriesSeenByHost.get(host),
                    "宿主 " + host + " 的数据 series 与预期主题配对不一致");
            int expectedVariants = mapped.group() == 13 ? 1 : 3;
            assertEquals(expectedVariants, variantCountByHost.getOrDefault(host, 0),
                    "宿主 " + host + " 的变体定义数量");
        }
    }

    @Test
    void eachHostHasItsOwnSelfNamedDefinitionWithRightSlotGroup() throws IOException {
        List<Definition> definitions = definitions();
        Map<String, Definition> byId = new HashMap<>();
        for (Definition definition : definitions) {
            assertNull(byId.put(definition.id(), definition), "重复定义 " + definition.id());
        }
        Map<String, String> expectedSeries = expectedHostSeries();
        for (Map.Entry<String, Series> entry : XlvbSeriesTable.hosts().entrySet()) {
            String host = entry.getKey();
            Definition own = byId.get(host);
            assertNotNull(own, "缺少宿主自身定义 " + host + ".json");
            assertEquals("xlvergilbaubles:" + host, own.icon(), host + ".json 的 icon 应指向自身宿主物品");
            assertEquals(expectedSeries.get(host), own.series(), host + ".json 的 series");
            String expectedSlot = entry.getValue().side() == Side.FLAME_MOTH ? FLAME_SLOT : DIVINE_SLOT;
            assertEquals(List.of(expectedSlot), own.slotGroups(),
                    host + ".json 的 slotGroups 必须与映射表侧别一致");
        }
    }
}
