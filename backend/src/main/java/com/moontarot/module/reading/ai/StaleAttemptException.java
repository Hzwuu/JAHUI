package com.moontarot.module.reading.ai;

/**
 * 当前 Worker 已不再持有该解读的 claim(租约过期/被新 attempt 接管)。
 */
public class StaleAttemptException extends RuntimeException {

    public StaleAttemptException(String message) {
        super(message);
    }
}
