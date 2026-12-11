package com.afcrm.server.controller;

import com.afcrm.server.dto.WorkOrderDto;
import com.afcrm.server.model.WorkOrderStatus;
import com.afcrm.server.security.CustomUserDetails;
import com.afcrm.server.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/work-orders")
@RequiredArgsConstructor
public class WorkOrderController {

    private final WorkOrderService workOrderService;

    @GetMapping
    public ResponseEntity<List<WorkOrderDto>> getAllWorkOrders(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(workOrderService.getAllWorkOrders(userDetails != null ? userDetails.getUser() : null));
    }

    @GetMapping("/service/{serviceId}")
    public ResponseEntity<List<WorkOrderDto>> getWorkOrdersByService(@PathVariable Long serviceId) {
        return ResponseEntity.ok(workOrderService.getWorkOrdersByService(serviceId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<WorkOrderDto> getWorkOrderById(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(workOrderService.getWorkOrderById(id, userDetails != null ? userDetails.getUser() : null));
    }

    @PostMapping
    public ResponseEntity<WorkOrderDto> createWorkOrder(@RequestBody WorkOrderDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workOrderService.createWorkOrder(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<WorkOrderDto> updateWorkOrder(@PathVariable Long id, @RequestBody WorkOrderDto dto) {
        return ResponseEntity.ok(workOrderService.updateWorkOrder(id, dto));
    }

    @PatchMapping("/{id}/schedule")
    public ResponseEntity<WorkOrderDto> updateSchedule(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fechaProgramada,
            @RequestParam(required = false) Long tecnicoId,
            @RequestParam(defaultValue = "false") boolean clearDate,
            @RequestParam(defaultValue = "false") boolean clearTecnico) {
        return ResponseEntity.ok(workOrderService.updateSchedule(id, fechaProgramada, tecnicoId, clearDate, clearTecnico));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteWorkOrder(@PathVariable Long id) {
        workOrderService.deleteWorkOrder(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<WorkOrderDto> updateStatus(
            @PathVariable Long id,
            @RequestParam WorkOrderStatus status,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(workOrderService.updateStatus(id, status, userDetails != null ? userDetails.getUser() : null));
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<WorkOrderDto> completeWorkOrder(
            @PathVariable Long id,
            @RequestBody WorkOrderDto closeData,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(workOrderService.completeWorkOrder(id, closeData, userDetails != null ? userDetails.getUser() : null));
    }
}
