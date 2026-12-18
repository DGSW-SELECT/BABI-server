package com.select.domain.handover.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public record HandoverCareDetails(List<Temperature> temperatures, List<Sleep> sleeps, List<Cry> cries) {
    public boolean isEmpty() {
        return temperatures.isEmpty() && sleeps.isEmpty() && cries.isEmpty();
    }

    public record Temperature(LocalTime time, BigDecimal celsius) {
    }

    public record Sleep(LocalDateTime start, LocalDateTime end) {
    }

    public record Cry(LocalTime time, String type) {
    }
}
