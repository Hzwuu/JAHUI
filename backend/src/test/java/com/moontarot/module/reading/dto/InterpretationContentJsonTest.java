package com.moontarot.module.reading.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * InterpretationContent 的 JSON 序列化/反序列化测试:
 * 中文、Emoji、引号、换行、反斜杠与数组边界。
 */
class InterpretationContentJsonTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    @DisplayName("序列化后反序列化,内容完全一致且无双重转义")
    void roundTripPreservesUnicodeAndEscapes() throws Exception {
        InterpretationContent content = sampleContent();

        String json = jsonMapper.writeValueAsString(content);

        assertTrue(json.startsWith("{"), "顶层必须是 JSON 对象,而不是被再次编码的字符串");
        assertFalse(json.startsWith("\""), "不能出现双重编码");
        assertTrue(json.contains("在不确定中重新校准方向"));
        assertTrue(json.contains("😀"));
        assertTrue(json.contains("\\\\"), "反斜杠应被正常转义");
        assertTrue(json.contains("\\n"), "换行应被正常转义");

        InterpretationContent parsed = jsonMapper.readValue(json, InterpretationContent.class);

        assertEquals(content, parsed);
        assertEquals(content.summary(), parsed.summary());
        assertEquals(content.cardInterpretations(), parsed.cardInterpretations());
    }

    @Test
    @DisplayName("缺失/空数组字段规范化为空列表")
    void nullArraysBecomeEmptyLists() throws Exception {
        String json = """
                {
                  "schemaVersion": 1,
                  "overallTheme": "主题",
                  "summary": "摘要",
                  "cardInterpretations": null,
                  "connections": null,
                  "advice": null,
                  "reflectionQuestions": null,
                  "safetyNote": "娱乐与自我探索说明"
                }
                """;

        InterpretationContent parsed = jsonMapper.readValue(json, InterpretationContent.class);

        assertNotNull(parsed.cardInterpretations());
        assertNotNull(parsed.connections());
        assertNotNull(parsed.advice());
        assertNotNull(parsed.reflectionQuestions());
        assertTrue(parsed.cardInterpretations().isEmpty());
        assertTrue(parsed.connections().isEmpty());
        assertTrue(parsed.advice().isEmpty());
        assertTrue(parsed.reflectionQuestions().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> parsed.connections().add("不可变"));
    }

    private InterpretationContent sampleContent() {
        return new InterpretationContent(
                1,
                "在不确定中重新校准方向",
                "牌面说:\"慢一点\"。\n下一行 🌙 有反斜杠 \\ 和 Emoji 😀。",
                List.of(
                        new InterpretationContent.CardInterpretation(
                                1, "过去", "major-00", "愚者", "UPRIGHT",
                                "过去的你凭直觉迈出一步,纯真而勇敢。"),
                        new InterpretationContent.CardInterpretation(
                                2, "现在", "cups-01", "圣杯一", "REVERSED",
                                "现在的情绪像倒置的杯子,需要先照顾自己的感受。")),
                List.of("过去的天真与现在的迟疑形成张力"),
                List.of("先完成最小的一步,再决定方向"),
                List.of("如果不再等待,会发生什么?", "你最想保护的是什么?"),
                "塔罗解读仅供自我探索与娱乐参考,不构成医疗、法律、投资或心理诊断建议。");
    }
}
