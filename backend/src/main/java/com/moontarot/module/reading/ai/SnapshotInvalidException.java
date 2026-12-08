package com.moontarot.module.reading.ai;

/**
 * 服务端抽牌快照不完整或不可用。
 *
 * <p>message 只用于内部安全文案,不包含用户问题、牌面正文或任何凭据。
 */
public class SnapshotInvalidException extends RuntimeException {

    public SnapshotInvalidException(String message) {
        super(message);
    }
}
