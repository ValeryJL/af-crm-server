package com.afcrm.server.service;

import com.afcrm.server.dto.WorkOrderDto;
import com.afcrm.server.model.*;
import com.afcrm.server.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorkOrderServiceTest {

    private WorkOrderRepository workOrderRepository;
    private ServiceRepository serviceRepository;
    private UserRepository userRepository;
    private EquipmentPartRepository partRepository;
    private EquipmentRepository equipmentRepository;
    private EquipmentService equipmentService;
    private ServiceEntityService serviceEntityService;
    private WorkOrderService workOrderService;

    private User admin;
    private User tech1;
    private User tech2;

    @BeforeEach
    void setUp() {
        workOrderRepository = mock(WorkOrderRepository.class);
        serviceRepository = mock(ServiceRepository.class);
        userRepository = mock(UserRepository.class);
        partRepository = mock(EquipmentPartRepository.class);
        equipmentRepository = mock(EquipmentRepository.class);
        equipmentService = mock(EquipmentService.class);
        serviceEntityService = mock(ServiceEntityService.class);

        workOrderService = new WorkOrderService(
                workOrderRepository,
                serviceRepository,
                userRepository,
                partRepository,
                equipmentRepository,
                equipmentService,
                serviceEntityService
        );

        admin = User.builder().id(1L).nombre("Admin").apellido("User").role(Role.ADMIN).build();
        tech1 = User.builder().id(2L).nombre("Juan").apellido("Perez").role(Role.TECH).build();
        tech2 = User.builder().id(3L).nombre("Maria").apellido("Lopez").role(Role.TECH).build();

        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(2L)).thenReturn(Optional.of(tech1));
        when(userRepository.findById(3L)).thenReturn(Optional.of(tech2));
    }

    @Test
    void schedulingWithoutTechnicianKeepsPendienteAndAllowsCalendarPlacement() {
        WorkOrder wo = WorkOrder.builder().id(10L).estado(WorkOrderStatus.PENDIENTE).build();
        when(workOrderRepository.findById(10L)).thenReturn(Optional.of(wo));

        LocalDateTime date = LocalDateTime.of(2026, 6, 10, 9, 0);
        WorkOrderDto res = workOrderService.updateSchedule(10L, date, null, false, false);

        assertEquals(date, res.getFechaProgramada());
        assertNull(res.getTecnicoId());
        assertEquals(WorkOrderStatus.PENDIENTE, res.getEstado());
    }

    @Test
    void assigningTechnicianToScheduledOrderPromotesToAsignada() {
        LocalDateTime date = LocalDateTime.of(2026, 6, 10, 9, 0);
        WorkOrder wo = WorkOrder.builder().id(11L).fechaProgramada(date).estado(WorkOrderStatus.PENDIENTE).build();
        when(workOrderRepository.findById(11L)).thenReturn(Optional.of(wo));

        WorkOrderDto res = workOrderService.updateSchedule(11L, null, 2L, false, false);

        assertEquals(date, res.getFechaProgramada());
        assertEquals(2L, res.getTecnicoId());
        assertEquals(WorkOrderStatus.ASIGNADA, res.getEstado());
    }

    @Test
    void cannotStartWithoutDateOrWithoutTechnician() {
        WorkOrder noDate = WorkOrder.builder().id(12L).tecnicoAsignado(tech1).estado(WorkOrderStatus.PENDIENTE).build();
        when(workOrderRepository.findById(12L)).thenReturn(Optional.of(noDate));

        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class,
                () -> workOrderService.updateStatus(12L, WorkOrderStatus.EN_CURSO, admin));
        assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatusCode());

        WorkOrder noTech = WorkOrder.builder()
                .id(13L)
                .fechaProgramada(LocalDateTime.of(2026, 6, 10, 9, 0))
                .estado(WorkOrderStatus.PENDIENTE)
                .build();
        when(workOrderRepository.findById(13L)).thenReturn(Optional.of(noTech));

        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> workOrderService.updateStatus(13L, WorkOrderStatus.EN_CURSO, admin));
        assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatusCode());
    }

    @Test
    void canStartWithDateAndTechnicianAndReassignTechnicianWhileInProgress() {
        LocalDateTime date = LocalDateTime.of(2026, 6, 10, 9, 0);
        WorkOrder wo = WorkOrder.builder()
                .id(14L)
                .fechaProgramada(date)
                .tecnicoAsignado(tech1)
                .estado(WorkOrderStatus.ASIGNADA)
                .build();
        when(workOrderRepository.findById(14L)).thenReturn(Optional.of(wo));

        WorkOrderDto started = workOrderService.updateStatus(14L, WorkOrderStatus.EN_CURSO, admin);
        assertEquals(WorkOrderStatus.EN_CURSO, started.getEstado());
        assertNotNull(started.getFechaInicioReal());

        // Reassign technician while EN_CURSO should work
        WorkOrderDto reassigned = workOrderService.updateSchedule(14L, null, 3L, false, false);
        assertEquals(3L, reassigned.getTecnicoId());
        assertEquals(WorkOrderStatus.EN_CURSO, reassigned.getEstado());

        // Clearing technician or date while EN_CURSO must fail
        assertThrows(ResponseStatusException.class,
                () -> workOrderService.updateSchedule(14L, null, null, false, true));
        assertThrows(ResponseStatusException.class,
                () -> workOrderService.updateSchedule(14L, null, null, true, false));
    }

    @Test
    void cannotCompleteOrderThatIsNotInProgressOrRescheduleCompleted() {
        LocalDateTime date = LocalDateTime.of(2026, 6, 10, 9, 0);
        WorkOrder assigned = WorkOrder.builder()
                .id(15L)
                .fechaProgramada(date)
                .tecnicoAsignado(tech1)
                .estado(WorkOrderStatus.ASIGNADA)
                .build();
        when(workOrderRepository.findById(15L)).thenReturn(Optional.of(assigned));

        assertThrows(ResponseStatusException.class,
                () -> workOrderService.completeWorkOrder(15L, new WorkOrderDto(), admin));

        WorkOrder completed = WorkOrder.builder()
                .id(16L)
                .fechaProgramada(date)
                .tecnicoAsignado(tech1)
                .estado(WorkOrderStatus.COMPLETADA)
                .build();
        when(workOrderRepository.findById(16L)).thenReturn(Optional.of(completed));

        assertThrows(ResponseStatusException.class,
                () -> workOrderService.updateSchedule(16L, date.plusDays(1), null, false, false));
    }
}
