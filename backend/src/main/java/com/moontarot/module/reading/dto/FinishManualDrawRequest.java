package com.moontarot.module.reading.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record FinishManualDrawRequest(
        @NotEmpty @Size(max = 3) List<@NotNull @Min(0) @Max(77) Integer> slots) {}
