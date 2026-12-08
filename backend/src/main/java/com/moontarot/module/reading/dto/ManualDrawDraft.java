package com.moontarot.module.reading.dto;

import java.util.List;

/** The deck order stays on the server. The client draws by opaque slot index. */
public record ManualDrawDraft(String draftId, int deckSize, List<String> positions) {}
