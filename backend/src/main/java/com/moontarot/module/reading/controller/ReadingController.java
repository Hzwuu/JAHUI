package com.moontarot.module.reading.controller;

import com.moontarot.common.api.PageResult;
import com.moontarot.common.api.Result;
import com.moontarot.common.security.CurrentUser;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.FinishManualDrawRequest;
import com.moontarot.module.reading.dto.HistoryReadingView;
import com.moontarot.module.reading.dto.ManualDrawDraft;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.dto.ReadingSummary;
import com.moontarot.module.reading.service.ReadingService;
import com.moontarot.module.reading.service.ManualDrawService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 抽牌与历史 API(需登录)。
 *
 * <ul>
 *   <li>POST /api/readings 按牌阵抽牌并保存</li>
 *   <li>GET /api/readings?page=1&amp;size=10 历史分页</li>
 *   <li>GET /api/readings/{id} 历史详情(仅限所属用户)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/readings")
@Validated
public class ReadingController {

    private final ReadingService readingService;
    private final ManualDrawService manualDrawService;
    private final ZoneId historyStorageZone;

    public ReadingController(ReadingService readingService, ManualDrawService manualDrawService,
                             @Value("${app.history.created-at-zone:}") String historyStorageZone) {
        this.readingService = readingService;
        this.manualDrawService = manualDrawService;
        this.historyStorageZone = historyStorageZone.isBlank() ? null : ZoneId.of(historyStorageZone);
    }

    @PostMapping
    public Result<ReadingDetail> create(@Valid @RequestBody CreateReadingRequest request) {
        return Result.ok(readingService.create(CurrentUser.userId(), request));
    }

    @PostMapping("/manual")
    public Result<ManualDrawDraft> startManual(@Valid @RequestBody CreateReadingRequest request) {
        return Result.ok(manualDrawService.start(CurrentUser.userId(), request));
    }

    @PostMapping("/manual/{draftId}/finish")
    public Result<ReadingDetail> finishManual(@PathVariable @Size(min = 36, max = 36) String draftId,
                                              @Valid @RequestBody FinishManualDrawRequest request) {
        return Result.ok(manualDrawService.finish(CurrentUser.userId(), draftId, request.slots()));
    }

    @GetMapping
    public Result<PageResult<HistoryReadingView.Summary>> list(
            @RequestParam(defaultValue = "1") @Min(1) long page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) long size) {
        PageResult<ReadingSummary> result = readingService.list(CurrentUser.userId(), page, size);
        return Result.ok(new PageResult<>(result.total(), result.page(), result.size(), result.records().stream()
                .map(row -> HistoryReadingView.Summary.of(row, historyStorageZone))
                .toList()));
    }

    @GetMapping("/{id}")
    public Result<HistoryReadingView.Detail> detail(@PathVariable Long id) {
        return Result.ok(HistoryReadingView.Detail.of(readingService.detail(CurrentUser.userId(), id),
                historyStorageZone));
    }
}
