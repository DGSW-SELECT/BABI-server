package com.select.domain.growth.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GrowthRecordCreateRequest(

        @NotNull
        LocalDate measuredDate,

        @DecimalMin("0.01")
        @Digits(integer = 3, fraction = 2)
        BigDecimal heightCm,

        @DecimalMin("0.01")
        @Digits(integer = 3, fraction = 2)
        BigDecimal weightKg,

        @Size(max = 255)
        String memo
) {
}
