package com.moontarot.module.reading.dto;

import com.moontarot.common.enums.InterpretationApiStatus;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Read-only history responses. Draw and save responses retain their existing timestamp contract. */
public final class HistoryReadingView {

    private HistoryReadingView() {}

    public record Summary(Long sessionId, String spreadCode, String spreadNameZh, String question,
                          int drawCount, String createdAt, InterpretationApiStatus interpretationStatus) {
        public static Summary of(ReadingSummary row, ZoneId storageZone) {
            return new Summary(row.sessionId(), row.spreadCode(), row.spreadNameZh(), row.question(),
                    row.drawCount(), formatCreatedAt(row.createdAt(), storageZone), row.interpretationStatus());
        }
    }

    public record Detail(Long sessionId, String spreadCode, String spreadNameZh, String question,
                         String createdAt, List<ReadingDetail.DrawDetail> draws) {
        public static Detail of(ReadingDetail row, ZoneId storageZone) {
            return new Detail(row.sessionId(), row.spreadCode(), row.spreadNameZh(), row.question(),
                    formatCreatedAt(row.createdAt(), storageZone), row.draws());
        }
    }

    private static String formatCreatedAt(LocalDateTime value, ZoneId storageZone) {
        if (value == null) return null;
        // DATETIME has no offset. Keep the original wall time when its origin is unknown or ambiguous.
        List<ZoneOffset> offsets = storageZone == null ? List.of() : storageZone.getRules().getValidOffsets(value);
        return offsets.size() == 1
                ? value.toInstant(offsets.getFirst()).toString()
                : value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }
}
