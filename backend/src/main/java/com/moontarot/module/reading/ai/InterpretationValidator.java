package com.moontarot.module.reading.ai;

import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import com.moontarot.module.reading.dto.InterpretationContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 校验模型返回的 JSON,并补全服务端已知的牌位、牌名与牌码。
 *
 * <p>校验范围:JSON 可解析、必填字段、长度、牌数、牌位集合、正逆位一致、
 * 内容完整性、finish state。失败时抛出带内部错误码的安全异常。
 *
 * <p>诊断信息只包含长度、数量、位置序号和布尔判断,不包含模型原文、
 * 用户问题、Prompt 或凭据。
 */
@Component
public class InterpretationValidator {

    private static final int THEME_MIN = 2;
    private static final int THEME_MAX = 40;
    private static final int SUMMARY_MIN = 80;
    private static final int SUMMARY_MAX = 600;
    private static final int CARD_MIN = 40;
    private static final int CARD_MAX = 300;
    private static final int CONNECTION_MIN = 10;
    private static final int CONNECTION_MAX = 200;
    private static final int ADVICE_MIN = 10;
    private static final int ADVICE_MAX = 150;
    private static final int QUESTION_MIN = 5;
    private static final int QUESTION_MAX = 100;
    private static final int SAFETY_MIN = 5;
    private static final int SAFETY_MAX = 200;

    private enum Reason {
        RESPONSE_NULL,
        OUTPUT_TOO_LONG,
        JSON_PARSE_FAILED,
        TOP_LEVEL_NULL,
        OVERALL_THEME_MISSING,
        OVERALL_THEME_TOO_SHORT,
        OVERALL_THEME_TOO_LONG,
        SUMMARY_MISSING,
        SUMMARY_TOO_SHORT,
        SUMMARY_TOO_LONG,
        SAFETY_NOTE_MISSING,
        SAFETY_NOTE_TOO_SHORT,
        SAFETY_NOTE_TOO_LONG,
        CARD_INTERPRETATIONS_EMPTY,
        CARD_COUNT_MISMATCH,
        CARD_NULL,
        UNEXPECTED_POSITION_ORDER,
        DUPLICATE_POSITION_ORDER,
        MISSING_POSITION_ORDER,
        ORIENTATION_MISMATCH,
        CARD_INTERPRETATION_MISSING,
        CARD_INTERPRETATION_TOO_SHORT,
        CARD_INTERPRETATION_TOO_LONG,
        BASE_MEANING_DUPLICATE,
        CONNECTIONS_COUNT_INVALID,
        CONNECTION_LENGTH_INVALID,
        ADVICE_COUNT_INVALID,
        ADVICE_LENGTH_INVALID,
        REFLECTION_QUESTIONS_COUNT_INVALID,
        REFLECTION_QUESTION_LENGTH_INVALID
    }

    private final JsonMapper jsonMapper;

    public InterpretationValidator(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public InterpretationContent validate(AiProviderResponse response, ReadingSnapshot snapshot) {
        validateSnapshot(snapshot);
        if (response == null) {
            throw invalidOutput(Reason.RESPONSE_NULL, null, snapshot, 0);
        }
        rejectBadFinishState(response.finishState());

        String contentJson = response.contentJson();
        int contentLength = contentJson == null ? 0 : contentJson.length();
        if (contentJson == null || contentJson.isBlank()) {
            throw new InterpretationValidationException(InterpretationErrorCode.EMPTY_CONTENT,
                    "AI 返回内容为空", "EMPTY_CONTENT",
                    diagnosticSummary(null, snapshot, contentLength));
        }
        if (contentLength > InterpretationConstants.MAX_CONTENT_JSON_CHARS) {
            throw invalidOutput(Reason.OUTPUT_TOO_LONG, null, snapshot, contentLength);
        }

        ModelInterpretationOutput output;
        org.slf4j.LoggerFactory.getLogger(InterpretationValidator.class).info(
                "AI output structure {}", structureSummary(contentJson));
        try {
            output = jsonMapper.readValue(contentJson, ModelInterpretationOutput.class);
        } catch (RuntimeException e) {
            throw invalidOutput(Reason.JSON_PARSE_FAILED, null, snapshot, contentLength);
        }
        if (output == null) {
            throw invalidOutput(Reason.TOP_LEVEL_NULL, null, snapshot, contentLength);
        }

        requireTheme(output.overallTheme(), output, snapshot, contentLength);
        requireText(output.summary(), SUMMARY_MIN, SUMMARY_MAX,
                Reason.SUMMARY_MISSING, Reason.SUMMARY_TOO_SHORT,
                Reason.SUMMARY_TOO_LONG, output, snapshot, contentLength);
        requireText(output.safetyNote(), SAFETY_MIN, SAFETY_MAX,
                Reason.SAFETY_NOTE_MISSING, Reason.SAFETY_NOTE_TOO_SHORT,
                Reason.SAFETY_NOTE_TOO_LONG, output, snapshot, contentLength);

        List<InterpretationContent.CardInterpretation> cards =
                validateCards(output, snapshot, contentLength);
        requireList(output.connections(), 0, 5, CONNECTION_MIN, CONNECTION_MAX,
                Reason.CONNECTIONS_COUNT_INVALID, Reason.CONNECTION_LENGTH_INVALID,
                output, snapshot, contentLength);
        requireList(output.advice(), 2, 5, ADVICE_MIN, ADVICE_MAX,
                Reason.ADVICE_COUNT_INVALID, Reason.ADVICE_LENGTH_INVALID,
                output, snapshot, contentLength);
        requireList(output.reflectionQuestions(), 2, 5, QUESTION_MIN, QUESTION_MAX,
                Reason.REFLECTION_QUESTIONS_COUNT_INVALID,
                Reason.REFLECTION_QUESTION_LENGTH_INVALID,
                output, snapshot, contentLength);

        return new InterpretationContent(
                InterpretationConstants.SCHEMA_VERSION,
                output.overallTheme(),
                output.summary(),
                cards,
                output.connections(),
                output.advice(),
                output.reflectionQuestions(),
                InterpretationConstants.SAFETY_NOTE);
    }

    String structureSummary(String contentJson) {
        try {
            Object root = jsonMapper.readValue(contentJson, Object.class);
            String type = root == null ? "NULL" : root instanceof Map ? "OBJECT"
                    : root instanceof List ? "ARRAY" : root instanceof String ? "STRING" : "SCALAR";
            Map<?, ?> fields = root instanceof Map<?, ?> map ? map : Map.of();
            List<String> required = List.of("overallTheme", "summary", "cardInterpretations",
                    "connections", "advice", "reflectionQuestions", "safetyNote");
            String presence = required.stream().map(name -> name + "=" + fields.containsKey(name))
                    .collect(java.util.stream.Collectors.joining(","));
            long nestedCandidates = fields.values().stream()
                    .filter(value -> value instanceof Map<?, ?> map
                            && required.stream().allMatch(map::containsKey)).count();
            return "root=" + type + " layer=message.output_text/json depth=0 fields=[" + presence
                    + "] nestedExpectedObjects=" + nestedCandidates;
        } catch (RuntimeException e) {
            return "root=INVALID_JSON layer=message.output_text/json depth=0 reason=JSON_PARSE_FAILED";
        }
    }

    private List<InterpretationContent.CardInterpretation> validateCards(
            ModelInterpretationOutput output, ReadingSnapshot snapshot, int contentLength) {
        List<ModelInterpretationOutput.ModelCardInterpretation> cardOutputs =
                output.cardInterpretations();
        if (cardOutputs == null || cardOutputs.isEmpty()) {
            throw invalidOutput(Reason.CARD_INTERPRETATIONS_EMPTY, output, snapshot, contentLength);
        }
        if (cardOutputs.size() != snapshot.draws().size()) {
            throw invalidOutput(Reason.CARD_COUNT_MISMATCH, output, snapshot, contentLength);
        }

        Map<Integer, ReadingSnapshot.DrawSnapshot> drawsByOrder = new HashMap<>();
        for (ReadingSnapshot.DrawSnapshot draw : snapshot.draws()) {
            drawsByOrder.put(draw.positionOrder(), draw);
        }

        Map<Integer, ModelInterpretationOutput.ModelCardInterpretation> cardsByOrder =
                new HashMap<>();
        for (ModelInterpretationOutput.ModelCardInterpretation card : cardOutputs) {
            if (card == null) {
                throw invalidOutput(Reason.CARD_NULL, output, snapshot, contentLength);
            }
            ReadingSnapshot.DrawSnapshot draw = drawsByOrder.get(card.positionOrder());
            if (draw == null) {
                throw invalidOutput(Reason.UNEXPECTED_POSITION_ORDER, output, snapshot,
                        contentLength);
            }
            if (cardsByOrder.put(card.positionOrder(), card) != null) {
                throw invalidOutput(Reason.DUPLICATE_POSITION_ORDER, output, snapshot,
                        contentLength);
            }
            if (!draw.orientation().equals(card.orientation())) {
                throw invalidOutput(Reason.ORIENTATION_MISMATCH, output, snapshot, contentLength);
            }
            requireText(card.interpretation(), CARD_MIN, CARD_MAX,
                    Reason.CARD_INTERPRETATION_MISSING, Reason.CARD_INTERPRETATION_TOO_SHORT,
                    Reason.CARD_INTERPRETATION_TOO_LONG, output, snapshot, contentLength);
            if (draw.baseMeaning() != null && !draw.baseMeaning().isBlank()
                    && draw.baseMeaning().trim().equals(card.interpretation().trim())) {
                // 明确拒绝把基础牌义原样复制当作 AI 解读
                throw invalidOutput(Reason.BASE_MEANING_DUPLICATE, output, snapshot, contentLength);
            }
        }
        if (cardsByOrder.size() != drawsByOrder.size()) {
            throw invalidOutput(Reason.MISSING_POSITION_ORDER, output, snapshot, contentLength);
        }

        List<InterpretationContent.CardInterpretation> enriched =
                new ArrayList<>(snapshot.draws().size());
        for (ReadingSnapshot.DrawSnapshot draw : snapshot.draws()) {
            ModelInterpretationOutput.ModelCardInterpretation card =
                    cardsByOrder.get(draw.positionOrder());
            enriched.add(new InterpretationContent.CardInterpretation(
                    draw.positionOrder(),
                    draw.positionName(),
                    draw.cardCode(),
                    draw.cardNameZh(),
                    draw.orientation(),
                    card.interpretation()));
        }
        return enriched;
    }

    private void rejectBadFinishState(InterpretationFinishState finishState) {
        if (finishState == null) {
            throw new InterpretationValidationException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务返回未知结束状态");
        }
        switch (finishState) {
            case COMPLETED -> {
                // 继续解析
            }
            case TRUNCATED -> throw new InterpretationValidationException(
                    InterpretationErrorCode.OUTPUT_TRUNCATED, "AI 输出被截断");
            case FILTERED -> throw new InterpretationValidationException(
                    InterpretationErrorCode.CONTENT_FILTERED, "AI 输出被过滤");
            case REFUSED -> throw new InterpretationValidationException(
                    InterpretationErrorCode.CONTENT_FILTERED, "AI 输出被拒绝");
            case ERROR -> throw new InterpretationValidationException(
                    InterpretationErrorCode.PROVIDER_ERROR, "AI 服务返回错误结束状态");
        }
    }

    /**
     * overallTheme 使用 Unicode code point 计数:emoji/代理对按一个用户可见字符计。
     * 其他字段仍沿用 Java String.length() 的既有约定。
     */
    private void requireTheme(String value, ModelInterpretationOutput output,
                              ReadingSnapshot snapshot, int contentLength) {
        if (value == null || value.isBlank()) {
            throw invalidOutput(Reason.OVERALL_THEME_MISSING, output, snapshot, contentLength);
        }
        int length = codePointLength(value);
        if (length < THEME_MIN) {
            throw invalidOutput(Reason.OVERALL_THEME_TOO_SHORT, output, snapshot, contentLength);
        }
        if (length > THEME_MAX) {
            throw invalidOutput(Reason.OVERALL_THEME_TOO_LONG, output, snapshot, contentLength);
        }
    }

    private void requireText(String value, int min, int max,
                             Reason missingReason, Reason shortReason, Reason longReason,
                             ModelInterpretationOutput output, ReadingSnapshot snapshot,
                             int contentLength) {
        if (value == null || value.isBlank()) {
            throw invalidOutput(missingReason, output, snapshot, contentLength);
        }
        if (value.length() < min) {
            throw invalidOutput(shortReason, output, snapshot, contentLength);
        }
        if (value.length() > max) {
            throw invalidOutput(longReason, output, snapshot, contentLength);
        }
    }

    private void requireList(List<String> values, int minCount, int maxCount,
                             int minLength, int maxLength,
                             Reason countReason, Reason lengthReason,
                             ModelInterpretationOutput output, ReadingSnapshot snapshot,
                             int contentLength) {
        if (values == null || values.size() < minCount || values.size() > maxCount) {
            throw invalidOutput(countReason, output, snapshot, contentLength);
        }
        for (String value : values) {
            requireText(value, minLength, maxLength,
                    lengthReason, lengthReason, lengthReason, output, snapshot, contentLength);
        }
    }

    private void validateSnapshot(ReadingSnapshot snapshot) {
        if (snapshot == null || snapshot.draws().isEmpty()) {
            throw new IllegalArgumentException("抽牌快照不能为空");
        }
    }

    private InterpretationValidationException invalidOutput(
            Reason reason, ModelInterpretationOutput output, ReadingSnapshot snapshot,
            int contentLength) {
        return new InterpretationValidationException(InterpretationErrorCode.INVALID_OUTPUT,
                "AI 解读内容不完整或不合法", reason.name(),
                diagnosticSummary(output, snapshot, contentLength));
    }

    /**
     * 只生成安全诊断摘要:长度、数量、位置序号和布尔判断,不包含任何原文。
     */
    private String diagnosticSummary(ModelInterpretationOutput output, ReadingSnapshot snapshot,
                                     int contentLength) {
        List<ModelInterpretationOutput.ModelCardInterpretation> cards =
                output == null ? null : output.cardInterpretations();
        List<Integer> positionOrders = new ArrayList<>();
        List<Integer> interpretationLengths = new ArrayList<>();
        boolean orientationsMatch = true;
        if (cards != null) {
            Map<Integer, ReadingSnapshot.DrawSnapshot> drawsByOrder = new HashMap<>();
            if (snapshot != null && snapshot.draws() != null) {
                for (ReadingSnapshot.DrawSnapshot draw : snapshot.draws()) {
                    drawsByOrder.put(draw.positionOrder(), draw);
                }
            }
            for (ModelInterpretationOutput.ModelCardInterpretation card : cards) {
                if (card == null) {
                    orientationsMatch = false;
                    continue;
                }
                positionOrders.add(card.positionOrder());
                interpretationLengths.add(card.interpretation() == null
                        ? -1 : card.interpretation().length());
                ReadingSnapshot.DrawSnapshot draw = drawsByOrder.get(card.positionOrder());
                if (draw == null || card.orientation() == null
                        || !card.orientation().equals(draw.orientation())) {
                    orientationsMatch = false;
                }
            }
        }
        List<Integer> expectedPositionOrders = new ArrayList<>();
        if (snapshot != null && snapshot.draws() != null) {
            for (ReadingSnapshot.DrawSnapshot draw : snapshot.draws()) {
                expectedPositionOrders.add(draw.positionOrder());
            }
        }

        return "contentLength=" + contentLength
                + " overallThemePresent=" + present(output == null ? null : output.overallTheme())
                + " overallThemeLength=" + codePointLength(
                        output == null ? null : output.overallTheme())
                + " summaryPresent=" + present(output == null ? null : output.summary())
                + " summaryLength=" + length(output == null ? null : output.summary())
                + " safetyNotePresent=" + present(output == null ? null : output.safetyNote())
                + " safetyNoteLength=" + length(output == null ? null : output.safetyNote())
                + " cardInterpretationsCount=" + (cards == null ? -1 : cards.size())
                + " expectedCardCount="
                + (snapshot == null || snapshot.draws() == null ? -1 : snapshot.draws().size())
                + " connectionsCount=" + listSize(output == null ? null : output.connections())
                + " adviceCount=" + listSize(output == null ? null : output.advice())
                + " reflectionQuestionsCount="
                + listSize(output == null ? null : output.reflectionQuestions())
                + " positionOrders=" + positionOrders
                + " expectedPositionOrders=" + expectedPositionOrders
                + " orientationsMatch=" + orientationsMatch
                + " interpretationLengths=" + interpretationLengths;
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static int codePointLength(String value) {
        return value == null ? -1 : value.codePointCount(0, value.length());
    }

    private static int length(String value) {
        return value == null ? -1 : value.length();
    }

    private static int listSize(List<?> values) {
        return values == null ? -1 : values.size();
    }
}
