package com.moontarot.module.reading.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.ai.AiUsage;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import com.moontarot.module.reading.dto.InterpretationContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 输出校验器测试:JSON、必填字段、牌数、牌位、正逆位、长度与 finish state。
 */
class InterpretationValidatorTest {
    @Test
    void diagnosesAndRejectsWrappersAndDoubleEncodingWithoutUnwrapping() {
        var raw = InterpretationTestFixtures.validModelOutput();
        for (String wrapper : List.of("data", "result", "response")) {
            String json = jsonMapper.writeValueAsString(Map.of(wrapper, raw));
            String diagnostic = validator.structureSummary(json);
            assertTrue(diagnostic.contains("root=OBJECT"));
            assertTrue(diagnostic.contains("overallTheme=false"));
            assertTrue(diagnostic.contains("nestedExpectedObjects=1"));
            assertFalse(diagnostic.contains("在不确定"));
            assertThrows(InterpretationValidationException.class,
                    () -> validate(Map.of(wrapper, raw)));
        }
        String encoded = jsonMapper.writeValueAsString(jsonMapper.writeValueAsString(raw));
        assertTrue(validator.structureSummary(encoded).contains("root=STRING"));
        assertTrue(validator.structureSummary("[]").contains("root=ARRAY"));
        assertTrue(validator.structureSummary("{").contains("JSON_PARSE_FAILED"));
    }

    @Test
    void realProtocolEnvelopePassesParserThenBusinessValidator() {
        String payload = jsonMapper.writeValueAsString(InterpretationTestFixtures.validModelOutput());
        int split = payload.length() / 2;
        var envelope = Map.of("id", "synthetic-response", "status", "completed",
                "output", List.of(
                    Map.of("type", "reasoning", "content", List.of(
                            Map.of("type", "reasoning_text", "text", "synthetic hidden reasoning"))),
                    Map.of("type", "message", "role", "assistant", "status", "completed",
                            "content", List.of(
                                    Map.of("type", "output_text", "text", payload.substring(0, split)),
                                    Map.of("type", "output_text", "text", payload.substring(split))))));
        var parsed = new com.moontarot.common.ai.DeepSeekResponseParser(jsonMapper)
                .parse(jsonMapper.writeValueAsString(envelope));
        assertEquals(payload, parsed.contentJson());
        assertEquals(3, validator.validate(parsed, snapshot).cardInterpretations().size());
    }

    private final JsonMapper jsonMapper = new JsonMapper();
    private final InterpretationValidator validator = new InterpretationValidator(jsonMapper);
    private final ReadingSnapshot snapshot = InterpretationTestFixtures.threeCardSnapshot();

    @Test
    @DisplayName("合规输出被补全位置/牌名并替换为固定 safetyNote")
    void validatesAndEnrichesValidOutput() throws Exception {
        Map<String, Object> output = InterpretationTestFixtures.validModelOutput();

        InterpretationContent content = validate(output);

        assertEquals(InterpretationConstants.SCHEMA_VERSION, content.schemaVersion());
        assertEquals("在不确定中重新校准方向", content.overallTheme());
        assertEquals(InterpretationConstants.SAFETY_NOTE, content.safetyNote());
        assertEquals(3, content.cardInterpretations().size());

        InterpretationContent.CardInterpretation first = content.cardInterpretations().get(0);
        assertEquals(1, first.positionOrder());
        assertEquals("过去", first.positionName());
        assertEquals("major-00", first.cardCode());
        assertEquals("愚者", first.cardName());
        assertEquals("UPRIGHT", first.orientation());
        assertTrue(first.interpretation().contains("直觉"));
        assertEquals(1, content.connections().size());
        assertEquals(2, content.advice().size());
        assertEquals(2, content.reflectionQuestions().size());
    }

    @Test
    @DisplayName("单张牌阵允许 connections 为空数组")
    void allowsEmptyConnections() throws Exception {
        Map<String, Object> output = InterpretationTestFixtures.validModelOutput();
        output.put("connections", new ArrayList<>());

        InterpretationContent content = validate(output);

        assertTrue(content.connections().isEmpty());
    }

    @Test
    @DisplayName("finish state 截断/过滤/错误分别映射到对应错误码")
    void rejectsBadFinishStates() throws Exception {
        String json = jsonMapper.writeValueAsString(InterpretationTestFixtures.validModelOutput());

        assertError(InterpretationErrorCode.OUTPUT_TRUNCATED,
                response(json, InterpretationFinishState.TRUNCATED));
        assertError(InterpretationErrorCode.CONTENT_FILTERED,
                response(json, InterpretationFinishState.FILTERED));
        assertError(InterpretationErrorCode.CONTENT_FILTERED,
                response(json, InterpretationFinishState.REFUSED));
        assertError(InterpretationErrorCode.PROVIDER_ERROR,
                response(json, InterpretationFinishState.ERROR));
    }

    @Test
    @DisplayName("空内容/非法 JSON/字段过短被拒绝")
    void rejectsEmptyMalformedAndShortContent() throws Exception {
        assertError(InterpretationErrorCode.EMPTY_CONTENT,
                response("   ", InterpretationFinishState.COMPLETED));
        assertError(InterpretationErrorCode.INVALID_OUTPUT,
                response("{bad json", InterpretationFinishState.COMPLETED));

        Map<String, Object> theme = InterpretationTestFixtures.validModelOutput();
        theme.put("overallTheme", "短");
        assertInvalid(theme);

        Map<String, Object> summary = InterpretationTestFixtures.validModelOutput();
        summary.put("summary", "太短");
        assertInvalid(summary);

        Map<String, Object> safety = InterpretationTestFixtures.validModelOutput();
        safety.put("safetyNote", "  ");
        assertInvalid(safety);
    }

    @Test
    @DisplayName("牌数、牌位、重复牌位与正逆位必须精确匹配")
    void rejectsCardSetMismatches() throws Exception {
        Map<String, Object> missing = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(missing).remove(2);
        assertInvalid(missing);

        Map<String, Object> extra = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(extra).add(
                InterpretationTestFixtures.card(4, "UPRIGHT", "这是一个额外的牌位解读,用来测试多余的牌位会被拒绝。"));
        assertInvalid(extra);

        Map<String, Object> missingPosition = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(missingPosition).get(2).put("positionOrder", 99);
        assertInvalid(missingPosition);

        Map<String, Object> duplicate = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(duplicate).get(2).put("positionOrder", 1);
        assertInvalid(duplicate);

        Map<String, Object> wrongOrientation = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(wrongOrientation).get(1).put("orientation", "UPRIGHT");
        assertInvalid(wrongOrientation);

        Map<String, Object> blankInterpretation = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(blankInterpretation).get(0).put("interpretation", "   ");
        assertInvalid(blankInterpretation);
    }

    @Test
    @DisplayName("原样复制基础牌义被拒绝")
    void rejectsBaseMeaningCopy() throws Exception {
        Map<String, Object> output = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(output).get(0).put(
                "interpretation", snapshot.draws().get(0).baseMeaning());

        assertInvalid(output);
    }

    @Test
    @DisplayName("connections/advice/reflectionQuestions 数量边界")
    void rejectsListBoundaryViolations() throws Exception {
        Map<String, Object> tooManyConnections = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.stringList(tooManyConnections, "connections").clear();
        for (int i = 0; i < 6; i++) {
            InterpretationTestFixtures.stringList(tooManyConnections, "connections")
                    .add("第 " + i + " 条牌与牌之间的联系足够长。");
        }
        assertInvalid(tooManyConnections);

        Map<String, Object> tooFewAdvice = InterpretationTestFixtures.validModelOutput();
        List<String> advice = InterpretationTestFixtures.stringList(tooFewAdvice, "advice");
        advice.subList(1, advice.size()).clear();
        assertInvalid(tooFewAdvice);

        Map<String, Object> tooFewQuestions = InterpretationTestFixtures.validModelOutput();
        List<String> questions = InterpretationTestFixtures.stringList(
                tooFewQuestions, "reflectionQuestions");
        questions.subList(1, questions.size()).clear();
        assertInvalid(tooFewQuestions);
    }

    @Test
    @DisplayName("超过 JSON 长度上限被拒绝")
    void rejectsOversizedJson() throws Exception {
        String json = jsonMapper.writeValueAsString(InterpretationTestFixtures.validModelOutput())
                + " ".repeat(InterpretationConstants.MAX_CONTENT_JSON_CHARS);

        InterpretationValidationException exception = assertReason(
                InterpretationErrorCode.INVALID_OUTPUT,
                "OUTPUT_TOO_LONG", json, InterpretationFinishState.COMPLETED);
        assertTrue(exception.getDiagnosticSummary().contains("contentLength="));
    }

    @Test
    @DisplayName("最小合法内容通过,长度边界分别接受 80/40")
    void acceptsMinimumValidContentAndBoundaries() throws Exception {
        Map<String, Object> minimum = InterpretationTestFixtures.validModelOutput();
        minimum.put("overallTheme", "主题");
        minimum.put("summary", "字".repeat(80));
        minimum.put("safetyNote", "安全说明文字");
        minimum.put("connections", new ArrayList<>());
        List<Map<String, Object>> cards = InterpretationTestFixtures.cards(minimum);
        for (Map<String, Object> card : cards) {
            card.put("interpretation", "字".repeat(40));
        }
        List<String> advice = InterpretationTestFixtures.stringList(minimum, "advice");
        advice.clear();
        advice.add("字".repeat(10));
        advice.add("字".repeat(10));
        List<String> questions = InterpretationTestFixtures.stringList(minimum, "reflectionQuestions");
        questions.clear();
        questions.add("字".repeat(5));
        questions.add("字".repeat(5));

        InterpretationContent content = validate(minimum);
        assertEquals(3, content.cardInterpretations().size());
        assertEquals(80, content.summary().length());
        assertEquals(40, content.cardInterpretations().get(0).interpretation().length());
    }

    @Test
    @DisplayName("overallTheme 使用 Unicode code point:2-40 通过,41 拒绝")
    void enforcesOverallThemeLengthContract() throws Exception {
        Map<String, Object> empty = InterpretationTestFixtures.validModelOutput();
        empty.put("overallTheme", "");
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "OVERALL_THEME_MISSING", write(empty), InterpretationFinishState.COMPLETED);

        Map<String, Object> blank = InterpretationTestFixtures.validModelOutput();
        blank.put("overallTheme", "   ");
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "OVERALL_THEME_MISSING", write(blank), InterpretationFinishState.COMPLETED);

        Map<String, Object> one = InterpretationTestFixtures.validModelOutput();
        one.put("overallTheme", "月");
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "OVERALL_THEME_TOO_SHORT", write(one), InterpretationFinishState.COMPLETED);

        for (int length : List.of(2, 28, 30, 34, 40)) {
            Map<String, Object> output = InterpretationTestFixtures.validModelOutput();
            output.put("overallTheme", "字".repeat(length));
            validate(output);
        }

        Map<String, Object> tooLong = InterpretationTestFixtures.validModelOutput();
        tooLong.put("overallTheme", "字".repeat(41));
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "OVERALL_THEME_TOO_LONG", write(tooLong), InterpretationFinishState.COMPLETED);

        Map<String, Object> emoji40 = InterpretationTestFixtures.validModelOutput();
        emoji40.put("overallTheme", "🌙".repeat(40));
        validate(emoji40);

        Map<String, Object> emoji41 = InterpretationTestFixtures.validModelOutput();
        emoji41.put("overallTheme", "🌙".repeat(41));
        InterpretationValidationException exception = assertReason(
                InterpretationErrorCode.INVALID_OUTPUT, "OVERALL_THEME_TOO_LONG",
                write(emoji41), InterpretationFinishState.COMPLETED);
        assertTrue(exception.getDiagnosticSummary().contains("overallThemeLength=41"));
    }

    @Test
    @DisplayName("summary 79 字失败、80 字通过")
    void enforcesSummaryLengthBoundary() throws Exception {
        Map<String, Object> tooShort = InterpretationTestFixtures.validModelOutput();
        tooShort.put("summary", "字".repeat(79));
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "SUMMARY_TOO_SHORT", write(tooShort), InterpretationFinishState.COMPLETED);

        Map<String, Object> exact = InterpretationTestFixtures.validModelOutput();
        exact.put("summary", "字".repeat(80));
        validate(exact);
    }

    @Test
    @DisplayName("单张牌 39 字失败、40 字通过")
    void enforcesCardInterpretationLengthBoundary() throws Exception {
        Map<String, Object> tooShort = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(tooShort).get(0)
                .put("interpretation", "字".repeat(39));
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "CARD_INTERPRETATION_TOO_SHORT", write(tooShort),
                InterpretationFinishState.COMPLETED);

        Map<String, Object> exact = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(exact).get(0)
                .put("interpretation", "字".repeat(40));
        validate(exact);
    }

    @Test
    @DisplayName("advice 1 条失败、2 条通过;reflection 1 条失败、2 条通过")
    void enforcesListCountBoundaries() throws Exception {
        Map<String, Object> adviceOne = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.stringList(adviceOne, "advice")
                .subList(1, 2).clear();
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "ADVICE_COUNT_INVALID", write(adviceOne), InterpretationFinishState.COMPLETED);

        Map<String, Object> adviceTwo = InterpretationTestFixtures.validModelOutput();
        validate(adviceTwo);

        Map<String, Object> questionsOne = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.stringList(questionsOne, "reflectionQuestions")
                .subList(1, 2).clear();
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "REFLECTION_QUESTIONS_COUNT_INVALID", write(questionsOne),
                InterpretationFinishState.COMPLETED);

        Map<String, Object> questionsTwo = InterpretationTestFixtures.validModelOutput();
        validate(questionsTwo);
    }

    @Test
    @DisplayName("牌数、重复位置、orientation、基础牌义复制给出稳定 reason")
    void reportsCardFailureReasons() {
        Map<String, Object> fewer = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(fewer).remove(2);
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "CARD_COUNT_MISMATCH", write(fewer), InterpretationFinishState.COMPLETED);

        Map<String, Object> more = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(more).add(InterpretationTestFixtures.card(
                4, "UPRIGHT", "这是一个额外牌位,长度足够用于测试数量不匹配的情况。"));
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "CARD_COUNT_MISMATCH", write(more), InterpretationFinishState.COMPLETED);

        Map<String, Object> duplicate = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(duplicate).get(2).put("positionOrder", 1);
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "DUPLICATE_POSITION_ORDER", write(duplicate),
                InterpretationFinishState.COMPLETED);

        Map<String, Object> orientation = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(orientation).get(1).put("orientation", "UPRIGHT");
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "ORIENTATION_MISMATCH", write(orientation),
                InterpretationFinishState.COMPLETED);

        Map<String, Object> copied = InterpretationTestFixtures.validModelOutput();
        InterpretationTestFixtures.cards(copied).get(0).put(
                "interpretation", snapshot.draws().get(0).baseMeaning());
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "BASE_MEANING_DUPLICATE", write(copied),
                InterpretationFinishState.COMPLETED);
    }

    @Test
    @DisplayName("JSON 解析失败、顶层 null、Markdown fence 可区分")
    void reportsJsonParseAndTopLevelReasons() {
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "JSON_PARSE_FAILED", "{bad json", InterpretationFinishState.COMPLETED);
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "TOP_LEVEL_NULL", "null", InterpretationFinishState.COMPLETED);

        String fenced = "```json\n"
                + write(InterpretationTestFixtures.validModelOutput()) + "\n```";
        assertReason(InterpretationErrorCode.INVALID_OUTPUT,
                "JSON_PARSE_FAILED", fenced, InterpretationFinishState.COMPLETED);
    }

    @Test
    @DisplayName("诊断摘要不包含模型原文或敏感标记")
    void diagnosticSummaryDoesNotLeakContent() {
        String marker = "SENSITIVE_MARKER_SHOULD_NOT_APPEAR";
        Map<String, Object> output = InterpretationTestFixtures.validModelOutput();
        output.put("summary", marker + "字".repeat(30));

        InterpretationValidationException exception = assertReason(
                InterpretationErrorCode.INVALID_OUTPUT, "SUMMARY_TOO_SHORT",
                write(output), InterpretationFinishState.COMPLETED);

        assertFalse(exception.getDiagnosticSummary().contains(marker));
        assertFalse(exception.getMessage().contains(marker));
        assertTrue(exception.getDiagnosticSummary().contains("summaryLength="));
    }

    private InterpretationContent validate(Map<String, Object> output) throws Exception {
        return validator.validate(
                response(jsonMapper.writeValueAsString(output), InterpretationFinishState.COMPLETED),
                snapshot);
    }

    private AiProviderResponse response(String json, InterpretationFinishState finishState) {
        return new AiProviderResponse(json, finishState, "completed",
                new AiUsage(100, 200, 0, 300), "req-test", "deepseek-v4-pro");
    }

    private void assertInvalid(Map<String, Object> output) {
        assertError(InterpretationErrorCode.INVALID_OUTPUT,
                response(write(output), InterpretationFinishState.COMPLETED));
    }

    private void assertError(InterpretationErrorCode expected, AiProviderResponse response) {
        InterpretationValidationException exception = assertThrows(
                InterpretationValidationException.class,
                () -> validator.validate(response, snapshot));
        assertEquals(expected, exception.getErrorCode());
    }

    private InterpretationValidationException assertReason(
            InterpretationErrorCode expectedCode, String expectedReason,
            String json, InterpretationFinishState finishState) {
        InterpretationValidationException exception = assertThrows(
                InterpretationValidationException.class,
                () -> validator.validate(response(json, finishState), snapshot));
        assertEquals(expectedCode, exception.getErrorCode());
        assertEquals(expectedReason, exception.getDiagnosticReason());
        return exception;
    }

    private String write(Map<String, Object> output) {
        try {
            return jsonMapper.writeValueAsString(output);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
