package com.afcrm.server.service;

import com.afcrm.server.model.ServiceFrequency;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ServiceEntityServiceTest {

    private final ServiceEntityService service = new ServiceEntityService(null, null, null);

    @Test
    void semanalShouldBeFridayOfNextWeek() {
        // Wednesday 2026-04-08 -> next week Friday is 2026-04-17
        LocalDate next = service.calculateNextVisit(LocalDate.of(2026, 4, 8), ServiceFrequency.SEMANAL);
        assertEquals(LocalDate.of(2026, 4, 17), next);
        assertEquals(DayOfWeek.FRIDAY, next.getDayOfWeek());
    }

    @Test
    void quincenalFirstHalfShouldBeEndOfMonthBusinessDay() {
        // 2026-05-10 (1st half) -> 2026-05-31 is Sunday -> adjusted to Friday 2026-05-29
        LocalDate next = service.calculateNextVisit(LocalDate.of(2026, 5, 10), ServiceFrequency.QUINCENAL);
        assertEquals(LocalDate.of(2026, 5, 29), next);
        assertEquals(DayOfWeek.FRIDAY, next.getDayOfWeek());
    }

    @Test
    void quincenalSecondHalfShouldBeDay15OfNextMonthBusinessDay() {
        // 2026-07-20 (2nd half) -> 2026-08-15 is Saturday -> adjusted to Friday 2026-08-14
        LocalDate next = service.calculateNextVisit(LocalDate.of(2026, 7, 20), ServiceFrequency.QUINCENAL);
        assertEquals(LocalDate.of(2026, 8, 14), next);
        assertEquals(DayOfWeek.FRIDAY, next.getDayOfWeek());
    }

    @Test
    void mensualShouldBeLastBusinessDayOfNextMonth() {
        // 2026-04-12 -> next month end is 2026-05-31 (Sunday) -> Friday 2026-05-29
        LocalDate next = service.calculateNextVisit(LocalDate.of(2026, 4, 12), ServiceFrequency.MENSUAL);
        assertEquals(LocalDate.of(2026, 5, 29), next);
        assertTrue(next.getDayOfWeek() != DayOfWeek.SATURDAY && next.getDayOfWeek() != DayOfWeek.SUNDAY);
    }

    @Test
    void aDemandaShouldReturnNull() {
        assertNull(service.calculateNextVisit(LocalDate.of(2026, 4, 12), ServiceFrequency.A_DEMANDA));
    }
}
