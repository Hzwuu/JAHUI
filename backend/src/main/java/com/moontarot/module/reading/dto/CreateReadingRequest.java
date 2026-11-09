package com.moontarot.module.reading.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 创建占卜请求。
 *
 * @param spreadCode 牌阵唯一标识(如 single / three / celtic-cross)
 * @param question   占卜提问(可选)
 */
public record CreateReadingRequest(
        @NotBlank(message = "牌阵不能为空") String spreadCode,
        @Size(max = 200, message = "提问最长 200 个字符") String question) {
}
