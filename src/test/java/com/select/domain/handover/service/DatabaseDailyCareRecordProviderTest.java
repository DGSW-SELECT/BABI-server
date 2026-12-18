package com.select.domain.handover.service;

import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class DatabaseDailyCareRecordProviderTest {

    @Test
    void onlyReadsRequestedDetailsAndLoadsTotalsOnce() {
        HandoverStatisticsRepository repository = mock(HandoverStatisticsRepository.class);
        var provider = new DatabaseDailyCareRecordProvider(repository);
        LocalDate date = LocalDate.of(2026, 12, 18);

        provider.findWithDetails(2L, date,
                List.of(Focus.TEMP_DETAILS, Focus.SLEEP_DURATION, Focus.FEEDING_DETAILS, Focus.TEMP_AVERAGE));

        verify(repository).findDailyFacts(2L, date);
        verify(repository).findTemperatures(2L, date);
        verify(repository).findFeedings(2L, date);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void loadsSelectedBabysFactsForRequestedDate() {
        HandoverStatisticsRepository repository = mock(HandoverStatisticsRepository.class);
        DatabaseDailyCareRecordProvider provider = new DatabaseDailyCareRecordProvider(repository);
        LocalDate date = LocalDate.of(2026, 11, 17);
        DailyReportFacts facts = new DailyReportFacts(date, 1, 1, 120,
                0, 0, 0, 0, null, null, null, 0, 0);
        when(repository.findDailyFacts(2L, date)).thenReturn(facts);

        assertSame(facts, provider.findToday(2L, date));
        verify(repository).findDailyFacts(2L, date);
        verifyNoMoreInteractions(repository);
    }
}
