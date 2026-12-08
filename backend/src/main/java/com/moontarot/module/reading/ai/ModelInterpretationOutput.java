package com.moontarot.module.reading.ai;

import java.util.List;

/**
 * 模型必须返回的最小 JSON 结构。positionName/cardName/cardCode 由服务端补全;
 * orientation 由模型返回并由校验器与真实抽牌核对。
 */
public record ModelInterpretationOutput(
        String overallTheme,
        String summary,
        List<ModelCardInterpretation> cardInterpretations,
        List<String> connections,
        List<String> advice,
        List<String> reflectionQuestions,
        String safetyNote) {

    public record ModelCardInterpretation(
            int positionOrder,
            String orientation,
            String interpretation) {
    }
}
