package com.afcrm.server;

import com.afcrm.server.dto.SlaAlertDto;
import com.afcrm.server.model.Equipment;
import com.afcrm.server.model.EquipmentPart;
import com.afcrm.server.model.ServiceFrequency;
import com.afcrm.server.repository.EquipmentPartRepository;
import com.afcrm.server.repository.EquipmentRepository;
import com.afcrm.server.repository.ServiceRepository;
import com.afcrm.server.service.ServiceEntityService;
import com.afcrm.server.service.SlaAlertService;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServiceAndAlertLogicTests {

    private final ServiceEntityService serviceEntityService = new ServiceEntityService(null, null, null);

    @Test
    void semanalShouldBeFridayOfNextWeek() {
        // Martes 2026-05-05 -> viernes de la semana siguiente: 2026-05-15
        LocalDate next = serviceEntityService.calculateNextVisit(LocalDate.of(2026, 5, 5), ServiceFrequency.SEMANAL);
        assertEquals(LocalDate.of(2026, 5, 15), next);
        assertEquals(DayOfWeek.FRIDAY, next.getDayOfWeek());
    }

    @Test
    void quincenalShouldTargetNextFortnightAndAdjustWeekendToFriday() {
        // 1ª quincena mayo 2026 (2026-05-10) -> 31/05/2026 cae domingo -> viernes 2026-05-29
        LocalDate next1 = serviceEntityService.calculateNextVisit(LocalDate.of(2026, 5, 10), ServiceFrequency.QUINCENAL);
        assertEquals(LocalDate.of(2026, 5, 29), next1);
        assertEquals(DayOfWeek.FRIDAY, next1.getDayOfWeek());

        // 2ª quincena julio 2026 (2026-07-20) -> 15/08/2026 cae sábado -> viernes 2026-08-14
        LocalDate next2 = serviceEntityService.calculateNextVisit(LocalDate.of(2026, 7, 20), ServiceFrequency.QUINCENAL);
        assertEquals(LocalDate.of(2026, 8, 14), next2);
        assertEquals(DayOfWeek.FRIDAY, next2.getDayOfWeek());
    }

    @Test
    void mensualShouldTargetEndOfNextMonthOnBusinessDay() {
        // Abril 2026 -> 31/05/2026 es domingo -> viernes 2026-05-29
        LocalDate next = serviceEntityService.calculateNextVisit(LocalDate.of(2026, 4, 10), ServiceFrequency.MENSUAL);
        assertEquals(LocalDate.of(2026, 5, 29), next);
        assertNotEquals(DayOfWeek.SATURDAY, next.getDayOfWeek());
        assertNotEquals(DayOfWeek.SUNDAY, next.getDayOfWeek());
    }

    @Test
    void hoursAlertShouldTriggerOrangeAt80PercentAndRedAt90Percent() {
        ServiceRepository serviceRepo = mock(ServiceRepository.class);
        EquipmentPartRepository partRepo = mock(EquipmentPartRepository.class);
        when(serviceRepo.findByActivoTrue()).thenReturn(List.of());

        Equipment eq = Equipment.builder().id(1L).nombre("GE 150").horometroActual(1210.0).activo(true).build();
        EquipmentPart p84 = EquipmentPart.builder()
                .id(10L).nombreParte("Filtro Aceite").horometroUltimoCambio(1000.0).vidaUtilHoras(250.0).equipment(eq).build();
        EquipmentPart p92 = EquipmentPart.builder()
                .id(11L).nombreParte("Correa").horometroUltimoCambio(980.0).vidaUtilHoras(250.0).equipment(eq).build();
        EquipmentPart p40 = EquipmentPart.builder()
                .id(12L).nombreParte("Filtro Aire").horometroUltimoCambio(1110.0).vidaUtilHoras(250.0).equipment(eq).build();

        when(partRepo.findAllWithLifespan()).thenReturn(List.of(p84, p92, p40));

        SlaAlertService alertService = new SlaAlertService(serviceRepo, mock(EquipmentRepository.class), partRepo, serviceEntityService);
        List<SlaAlertDto> alerts = alertService.calculateAlerts();

        assertEquals(2, alerts.size());
        assertTrue(alerts.stream().anyMatch(a -> a.getTitulo().contains("Filtro Aceite") && "ORANGE".equals(a.getSeveridad())));
        assertTrue(alerts.stream().anyMatch(a -> a.getTitulo().contains("Correa") && "RED".equals(a.getSeveridad())));
    }
}
