package com.select.domain.handover.service;

import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseDailyCareRecordProviderTest {

    @Test
    void loadsSelectedBabysFactsForRequestedDate() {
        HandoverStatisticsRepository repository = mock(HandoverStatisticsRepository.class);
        LocalDate date = LocalDate.of(2026, 11, 17);
        Clock utc = Clock.fixed(date.atTime(3, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        DatabaseDailyCareRecordProvider provider = new DatabaseDailyCareRecordProvider(repository, utc);
        DailyReportFacts facts = new DailyReportFacts(date, 1, 1, 120,
                0, 0, 0, 0, null, null, null, 0, 0);
        when(repository.findDailyFacts(2L, date, date.atTime(12, 0))).thenReturn(facts);

        assertSame(facts, provider.findToday(2L, date));
        verify(repository).findDailyFacts(2L, date, date.atTime(12, 0));
    }
}
