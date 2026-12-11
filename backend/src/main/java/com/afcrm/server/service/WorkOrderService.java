package com.afcrm.server.service;

import com.afcrm.server.dto.EquipmentDto;
import com.afcrm.server.dto.WorkOrderDto;
import com.afcrm.server.model.*;
import com.afcrm.server.repository.EquipmentPartRepository;
import com.afcrm.server.repository.EquipmentRepository;
import com.afcrm.server.repository.ServiceRepository;
import com.afcrm.server.repository.UserRepository;
import com.afcrm.server.repository.WorkOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class WorkOrderService {

    private final WorkOrderRepository workOrderRepository;
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final EquipmentPartRepository partRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentService equipmentService;
    private final ServiceEntityService serviceEntityService;

    @Transactional(readOnly = true)
    public List<WorkOrderDto> getAllWorkOrders(User currentUser) {
        List<WorkOrder> list = (currentUser != null && currentUser.getRole() == Role.TECH)
                ? workOrderRepository.findByTecnicoAsignadoId(currentUser.getId())
                : workOrderRepository.findAll();
        return list.stream()
                .map(wo -> toDto(wo, false))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<WorkOrderDto> getWorkOrdersByService(Long serviceId) {
        return workOrderRepository.findByServiceId(serviceId).stream()
                .map(wo -> toDto(wo, false))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public WorkOrderDto getWorkOrderById(Long id, User currentUser) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id));
        validateTechAccess(wo, currentUser);
        return toDto(wo, true);
    }

    @Transactional
    public WorkOrderDto createWorkOrder(WorkOrderDto dto) {
        Service service = serviceRepository.findById(dto.getServiceId())
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado con ID: " + dto.getServiceId()));

        User tecnico = null;
        if (dto.getTecnicoId() != null) {
            tecnico = userRepository.findById(dto.getTecnicoId()).orElse(null);
        }

        String otNumber = dto.getNumeroOt();
        if (otNumber == null || otNumber.isBlank()) {
            otNumber = "OT-" + System.currentTimeMillis() % 1000000;
        }

        WorkOrderStatus estadoInicial = (dto.getFechaProgramada() != null && tecnico != null)
                ? WorkOrderStatus.ASIGNADA
                : WorkOrderStatus.PENDIENTE;

        WorkOrder wo = WorkOrder.builder()
                .numeroOt(otNumber)
                .tipo(dto.getTipo() != null ? dto.getTipo() : WorkOrderType.PREVENTIVO)
                .estado(estadoInicial)
                .fechaProgramada(dto.getFechaProgramada())
                .descripcion(dto.getDescripcion())
                .service(service)
                .tecnicoAsignado(tecnico)
                .formDataReporte(dto.getFormDataReporte() != null ? new HashMap<>(dto.getFormDataReporte()) : new HashMap<>())
                .partesReemplazadas(dto.getPartesReemplazadas() != null ? new HashMap<>(dto.getPartesReemplazadas()) : new HashMap<>())
                .build();

        return toDto(workOrderRepository.save(wo), false);
    }

    @Transactional
    public WorkOrderDto updateWorkOrder(Long id, WorkOrderDto dto) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id));

        if (wo.getEstado() == WorkOrderStatus.COMPLETADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede modificar una Orden de Trabajo completada.");
        }

        if (dto.getServiceId() != null && (wo.getService() == null || !dto.getServiceId().equals(wo.getService().getId()))) {
            Service service = serviceRepository.findById(dto.getServiceId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Servicio no encontrado con ID: " + dto.getServiceId()));
            wo.setService(service);
        }

        if (dto.getTipo() != null) wo.setTipo(dto.getTipo());
        if (dto.getDescripcion() != null) wo.setDescripcion(dto.getDescripcion());

        LocalDateTime nextFecha = dto.getFechaProgramada();
        User nextTecnico = null;
        if (dto.getTecnicoId() != null) {
            nextTecnico = userRepository.findById(dto.getTecnicoId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Técnico no encontrado con ID: " + dto.getTecnicoId()));
        }

        WorkOrderStatus targetEstado = dto.getEstado() != null ? dto.getEstado() : wo.getEstado();
        if (targetEstado == WorkOrderStatus.COMPLETADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para completar una OT debe cerrar el Reporte de Campo.");
        }

        if (targetEstado == WorkOrderStatus.EN_CURSO) {
            if (nextFecha == null || nextTecnico == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Una OT en curso debe tener fecha programada y técnico asignado.");
            }
            if (wo.getFechaInicioReal() == null) {
                wo.setFechaInicioReal(LocalDateTime.now());
            }
        } else if (targetEstado != WorkOrderStatus.CANCELADA) {
            targetEstado = (nextFecha != null && nextTecnico != null)
                    ? WorkOrderStatus.ASIGNADA
                    : WorkOrderStatus.PENDIENTE;
        }

        wo.setFechaProgramada(nextFecha);
        wo.setTecnicoAsignado(nextTecnico);
        wo.setEstado(targetEstado);

        if (dto.getFormDataReporte() != null) wo.setFormDataReporte(new HashMap<>(dto.getFormDataReporte()));
        if (dto.getPartesReemplazadas() != null) wo.setPartesReemplazadas(new HashMap<>(dto.getPartesReemplazadas()));

        return toDto(workOrderRepository.save(wo), false);
    }

    @Transactional
    public WorkOrderDto updateSchedule(Long id, LocalDateTime fechaProgramada, Long tecnicoId, boolean clearDate, boolean clearTecnico) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id));

        if (wo.getEstado() == WorkOrderStatus.COMPLETADA || wo.getEstado() == WorkOrderStatus.CANCELADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede reprogramar ni reasignar una OT en estado " + wo.getEstado() + ".");
        }

        if (wo.getEstado() == WorkOrderStatus.EN_CURSO) {
            if (clearDate || (fechaProgramada != null && !fechaProgramada.equals(wo.getFechaProgramada()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede cambiar ni quitar la fecha de una OT que ya está EN_CURSO.");
            }
            if (clearTecnico) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Una OT EN_CURSO no puede quedar sin técnico asignado.");
            }
            if (tecnicoId != null) {
                User tecnico = userRepository.findById(tecnicoId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Técnico no encontrado con ID: " + tecnicoId));
                wo.setTecnicoAsignado(tecnico);
            }
            return toDto(workOrderRepository.save(wo), false);
        }

        if (clearDate) {
            wo.setFechaProgramada(null);
        } else if (fechaProgramada != null) {
            wo.setFechaProgramada(fechaProgramada);
        }

        if (clearTecnico) {
            wo.setTecnicoAsignado(null);
        } else if (tecnicoId != null) {
            User tecnico = userRepository.findById(tecnicoId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Técnico no encontrado con ID: " + tecnicoId));
            wo.setTecnicoAsignado(tecnico);
        }

        // Sincronizar estado: solo pasa a ASIGNADA cuando tiene fecha programada Y técnico asignado
        if (wo.getFechaProgramada() != null && wo.getTecnicoAsignado() != null) {
            wo.setEstado(WorkOrderStatus.ASIGNADA);
        } else {
            wo.setEstado(WorkOrderStatus.PENDIENTE);
        }

        return toDto(workOrderRepository.save(wo), false);
    }

    @Transactional
    public void deleteWorkOrder(Long id) {
        if (!workOrderRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id);
        }
        workOrderRepository.deleteById(id);
    }

    @Transactional
    public WorkOrderDto updateStatus(Long id, WorkOrderStatus nuevoEstado, User currentUser) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id));
        validateTechAccess(wo, currentUser);

        if (wo.getEstado() == WorkOrderStatus.COMPLETADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede cambiar el estado de una OT completada.");
        }
        if (nuevoEstado == WorkOrderStatus.COMPLETADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para completar la OT debe cerrarla desde el Reporte de Campo.");
        }

        if (nuevoEstado == WorkOrderStatus.EN_CURSO) {
            if (wo.getEstado() == WorkOrderStatus.CANCELADA) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede iniciar una OT cancelada.");
            }
            if (wo.getFechaProgramada() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede iniciar una OT sin fecha programada.");
            }
            if (wo.getTecnicoAsignado() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede iniciar una OT sin un técnico asignado.");
            }
            if (wo.getFechaInicioReal() == null) {
                wo.setFechaInicioReal(LocalDateTime.now());
            }
            wo.setEstado(WorkOrderStatus.EN_CURSO);
        } else if (nuevoEstado == WorkOrderStatus.ASIGNADA) {
            if (wo.getFechaProgramada() == null || wo.getTecnicoAsignado() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para pasar a ASIGNADA la OT debe tener fecha programada y técnico asignado.");
            }
            wo.setEstado(WorkOrderStatus.ASIGNADA);
        } else if (nuevoEstado == WorkOrderStatus.PENDIENTE) {
            // Volver a pendiente implica desasignar fecha para mantener consistencia operativa
            wo.setFechaProgramada(null);
            wo.setEstado(WorkOrderStatus.PENDIENTE);
        } else if (nuevoEstado == WorkOrderStatus.CANCELADA) {
            wo.setEstado(WorkOrderStatus.CANCELADA);
        }

        return toDto(workOrderRepository.save(wo), false);
    }

    @Transactional
    public WorkOrderDto completeWorkOrder(Long id, WorkOrderDto closeData, User currentUser) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Work Order no encontrada con ID: " + id));
        validateTechAccess(wo, currentUser);

        if (wo.getEstado() == WorkOrderStatus.COMPLETADA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esta Orden de Trabajo ya está completada.");
        }
        if (wo.getEstado() != WorkOrderStatus.EN_CURSO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se puede cerrar una OT que esté EN_CURSO.");
        }
        if (wo.getFechaProgramada() == null || wo.getTecnicoAsignado() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La OT debe tener fecha programada y técnico asignado para completarse.");
        }

        wo.setEstado(WorkOrderStatus.COMPLETADA);
        wo.setFechaFinalizacion(LocalDateTime.now());

        if (closeData.getFormDataReporte() != null) {
            wo.setFormDataReporte(new HashMap<>(closeData.getFormDataReporte()));
        }
        if (closeData.getPartesReemplazadas() != null) {
            wo.setPartesReemplazadas(new HashMap<>(closeData.getPartesReemplazadas()));
        }
        if (closeData.getFirmaClienteNombre() != null) {
            wo.setFirmaClienteNombre(closeData.getFirmaClienteNombre());
        }
        if (closeData.getFirmaClienteDni() != null) {
            wo.setFirmaClienteDni(closeData.getFirmaClienteDni());
        }
        if (closeData.getObservacionesCierre() != null) {
            wo.setObservacionesCierre(closeData.getObservacionesCierre());
        }

        // 1. Correlate visit fields to Equipment attributes (ThingsBoard-style)
        applyEquipmentAttributeCorrelations(wo);

        // 2. Automatic SLA Recalculation on Parent Service (business-day aware)
        Service service = wo.getService();
        if (service != null) {
            LocalDate today = LocalDate.now();
            service.setFechaUltimaVisita(today);
            service.setFechaProximaVisitaLimite(serviceEntityService.calculateNextVisit(today, service.getFrecuenciaVisita()));
            serviceRepository.save(service);
        }

        // 3. Automatic update of replaced parts (calendar date + updated horometro base)
        if (wo.getPartesReemplazadas() != null && !wo.getPartesReemplazadas().isEmpty()) {
            for (Map.Entry<String, Object> entry : wo.getPartesReemplazadas().entrySet()) {
                if (!isTruthy(entry.getValue())) {
                    continue;
                }
                try {
                    Long partId = Long.parseLong(entry.getKey());
                    partRepository.findById(partId).ifPresent(part -> {
                        part.setFechaUltimoCambio(LocalDate.now());
                        if (part.getEquipment() != null && part.getEquipment().getHorometroActual() != null) {
                            part.setHorometroUltimoCambio(part.getEquipment().getHorometroActual());
                        }
                        partRepository.save(part);
                    });
                } catch (Exception ignored) {
                }
            }
        }

        return toDto(workOrderRepository.save(wo), true);
    }

    @SuppressWarnings("unchecked")
    private void applyEquipmentAttributeCorrelations(WorkOrder wo) {
        if (wo.getFormDataReporte() == null || wo.getService() == null) {
            return;
        }
        Object eqReportsObj = wo.getFormDataReporte().get("equipmentReports");
        if (!(eqReportsObj instanceof Map<?, ?> eqReportsMap)) {
            return;
        }

        for (Map.Entry<?, ?> entry : eqReportsMap.entrySet()) {
            if (entry.getKey() == null || !(entry.getValue() instanceof Map<?, ?> fieldValuesRaw)) {
                continue;
            }
            Long eqId;
            try {
                eqId = Long.parseLong(entry.getKey().toString());
            } catch (NumberFormatException e) {
                continue;
            }

            Equipment eq = equipmentRepository.findById(eqId).orElse(null);
            if (eq == null) {
                continue;
            }

            Map<String, Object> fieldValues = (Map<String, Object>) fieldValuesRaw;
            boolean modified = false;

            // Direct optional horometroActual field if provided explicitly
            Object directHorometro = fieldValues.get("__horometroActual");
            Double parsedDirect = parseOptionalDouble(directHorometro);
            if (parsedDirect != null) {
                eq.setHorometroActual(parsedDirect);
                modified = true;
            }

            // Correlated fields defined in EquipmentProfile + visitFieldsOverride
            List<Map<String, Object>> effectiveFields = equipmentService.resolveEffectiveVisitFields(eq);
            Map<String, Object> specs = eq.getSpecs() != null ? new HashMap<>(eq.getSpecs()) : new HashMap<>();

            for (Map<String, Object> fieldSchema : effectiveFields) {
                Object keyObj = fieldSchema.get("key");
                Object targetObj = fieldSchema.get("targetAttribute");
                if (keyObj == null || targetObj == null) {
                    continue;
                }
                String key = keyObj.toString();
                String target = targetObj.toString().trim();
                if (target.isEmpty() || !fieldValues.containsKey(key)) {
                    continue;
                }
                Object submittedVal = fieldValues.get(key);
                if (submittedVal == null || submittedVal.toString().isBlank()) {
                    continue;
                }

                if ("horometroActual".equals(target)) {
                    Double numVal = parseOptionalDouble(submittedVal);
                    if (numVal != null) {
                        eq.setHorometroActual(numVal);
                        modified = true;
                    }
                } else if (target.startsWith("spec:")) {
                    String specKey = target.substring(5).trim();
                    if (!specKey.isEmpty()) {
                        Object unitObj = fieldSchema.get("unit");
                        String unit = unitObj != null ? unitObj.toString().trim() : "";
                        if (!unit.isEmpty() && !(submittedVal instanceof Boolean)) {
                            specs.put(specKey, submittedVal + " " + unit);
                        } else {
                            specs.put(specKey, submittedVal);
                        }
                        eq.setSpecs(specs);
                        modified = true;
                    }
                }
            }

            if (modified) {
                equipmentRepository.save(eq);
            }
        }
    }

    private Double parseOptionalDouble(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.doubleValue();
        String s = val.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isTruthy(Object val) {
        if (val == null) return false;
        if (val instanceof Boolean b) return b;
        String s = val.toString().trim();
        return !s.isEmpty() && !"false".equalsIgnoreCase(s) && !"0".equals(s);
    }

    private void validateTechAccess(WorkOrder wo, User currentUser) {
        if (currentUser != null && currentUser.getRole() == Role.TECH) {
            if (wo.getTecnicoAsignado() == null || !wo.getTecnicoAsignado().getId().equals(currentUser.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo podés acceder a tus órdenes de trabajo asignadas.");
            }
        }
    }

    public WorkOrderDto toDto(WorkOrder wo, boolean includeEquipments) {
        List<EquipmentDto> equipments = null;
        if (includeEquipments && wo.getService() != null && wo.getService().getEquipments() != null) {
            equipments = wo.getService().getEquipments().stream()
                    .filter(Equipment::isActivo)
                    .map(equipmentService::toDto)
                    .collect(Collectors.toList());
        }

        return WorkOrderDto.builder()
                .id(wo.getId())
                .numeroOt(wo.getNumeroOt())
                .tipo(wo.getTipo())
                .estado(wo.getEstado())
                .fechaProgramada(wo.getFechaProgramada())
                .fechaInicioReal(wo.getFechaInicioReal())
                .fechaFinalizacion(wo.getFechaFinalizacion())
                .descripcion(wo.getDescripcion())
                .serviceId(wo.getService() != null ? wo.getService().getId() : null)
                .serviceNombre(wo.getService() != null ? wo.getService().getNombre() : null)
                .clientRazonSocial(wo.getService() != null && wo.getService().getClient() != null ?
                        wo.getService().getClient().getRazonSocial() : null)
                .direccionFisica(wo.getService() != null ? wo.getService().getDireccionFisica() : null)
                .tecnicoId(wo.getTecnicoAsignado() != null ? wo.getTecnicoAsignado().getId() : null)
                .tecnicoNombre(wo.getTecnicoAsignado() != null ?
                        (wo.getTecnicoAsignado().getNombre() + " " + wo.getTecnicoAsignado().getApellido()).trim() : null)
                .formDataReporte(wo.getFormDataReporte())
                .partesReemplazadas(wo.getPartesReemplazadas())
                .firmaClienteNombre(wo.getFirmaClienteNombre())
                .firmaClienteDni(wo.getFirmaClienteDni())
                .observacionesCierre(wo.getObservacionesCierre())
                .equipments(equipments)
                .build();
    }
}
