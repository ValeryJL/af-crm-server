package com.afcrm.server.service;

import com.afcrm.server.dto.ContactDto;
import com.afcrm.server.dto.EquipmentDto;
import com.afcrm.server.dto.ServiceDto;
import com.afcrm.server.model.Client;
import com.afcrm.server.model.Equipment;
import com.afcrm.server.model.Service;
import com.afcrm.server.model.ServiceFrequency;
import com.afcrm.server.repository.ClientRepository;
import com.afcrm.server.repository.ServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class ServiceEntityService {

    private final ServiceRepository serviceRepository;
    private final ClientRepository clientRepository;
    private final EquipmentService equipmentService;

    @Transactional(readOnly = true)
    public List<ServiceDto> getAllServices() {
        return serviceRepository.findByActivoTrue().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ServiceDto> getServicesByClient(Long clientId) {
        return serviceRepository.findByClientId(clientId).stream()
                .filter(Service::isActivo)
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ServiceDto getServiceById(Long id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado con ID: " + id));
        return toDto(service);
    }

    @Transactional
    public ServiceDto createService(ServiceDto dto) {
        Client client = clientRepository.findById(dto.getClientId())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado con ID: " + dto.getClientId()));

        ServiceFrequency freq = dto.getFrecuenciaVisita() != null ? dto.getFrecuenciaVisita() : ServiceFrequency.MENSUAL;

        Service service = Service.builder()
                .nombre(dto.getNombre())
                .direccionFisica(dto.getDireccionFisica())
                .localidad(dto.getLocalidad())
                .provincia(dto.getProvincia())
                .frecuenciaVisita(freq)
                .diasAvisoAlerta(dto.getDiasAvisoAlerta() != null ? dto.getDiasAvisoAlerta() : 7)
                .fechaUltimaVisita(dto.getFechaUltimaVisita())
                .fechaProximaVisitaLimite(dto.getFechaProximaVisitaLimite() != null
                        ? adjustToPreviousBusinessDay(dto.getFechaProximaVisitaLimite())
                        : calculateNextVisit(dto.getFechaUltimaVisita(), freq))
                .notas(dto.getNotas())
                .activo(true)
                .client(client)
                .build();

        return toDto(serviceRepository.save(service));
    }

    @Transactional
    public ServiceDto updateService(Long id, ServiceDto dto) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado con ID: " + id));

        ServiceFrequency previousFreq = service.getFrecuenciaVisita();
        LocalDate previousLastVisit = service.getFechaUltimaVisita();

        service.setNombre(dto.getNombre());
        service.setDireccionFisica(dto.getDireccionFisica());
        service.setLocalidad(dto.getLocalidad());
        service.setProvincia(dto.getProvincia());
        service.setFrecuenciaVisita(dto.getFrecuenciaVisita());
        service.setDiasAvisoAlerta(dto.getDiasAvisoAlerta());
        service.setNotas(dto.getNotas());
        if (dto.getActivo() != null) {
            service.setActivo(dto.getActivo());
        }

        boolean lastVisitChanged = dto.getFechaUltimaVisita() != null && !dto.getFechaUltimaVisita().equals(previousLastVisit);
        boolean freqChanged = dto.getFrecuenciaVisita() != null && dto.getFrecuenciaVisita() != previousFreq;

        if (lastVisitChanged) {
            service.setFechaUltimaVisita(dto.getFechaUltimaVisita());
            service.setFechaProximaVisitaLimite(calculateNextVisit(dto.getFechaUltimaVisita(), dto.getFrecuenciaVisita()));
        } else if (freqChanged) {
            service.setFechaProximaVisitaLimite(calculateNextVisit(service.getFechaUltimaVisita(), dto.getFrecuenciaVisita()));
        } else if (dto.getFechaProximaVisitaLimite() != null) {
            service.setFechaProximaVisitaLimite(adjustToPreviousBusinessDay(dto.getFechaProximaVisitaLimite()));
        }

        return toDto(serviceRepository.save(service));
    }

    @Transactional
    public void deleteService(Long id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado con ID: " + id));
        service.setActivo(false);
        serviceRepository.save(service);
    }

    /**
     * Ajusta cualquier fecha que caiga sábado o domingo al viernes hábil anterior.
     */
    public LocalDate adjustToPreviousBusinessDay(LocalDate date) {
        if (date == null) {
            return null;
        }
        DayOfWeek dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY) {
            return date.minusDays(1);
        }
        if (dow == DayOfWeek.SUNDAY) {
            return date.minusDays(2);
        }
        return date;
    }

    /**
     * Calcula la próxima fecha límite de visita según frecuencia contractual,
     * garantizando siempre que el vencimiento caiga en un día laboral (Lunes a Viernes).
     */
    public LocalDate calculateNextVisit(LocalDate lastVisit, ServiceFrequency frequency) {
        return calculateNextVisit(lastVisit, frequency, LocalDate.now());
    }

    public LocalDate calculateNextVisit(LocalDate lastVisit, ServiceFrequency frequency, LocalDate referenceToday) {
        if (frequency == null || frequency == ServiceFrequency.A_DEMANDA) {
            return null;
        }

        LocalDate today = referenceToday != null ? referenceToday : LocalDate.now();
        LocalDate rawDate;

        if (lastVisit == null) {
            rawDate = switch (frequency) {
                case SEMANAL -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
                case QUINCENAL -> today.getDayOfMonth() <= 15
                        ? today.withDayOfMonth(15)
                        : today.with(TemporalAdjusters.lastDayOfMonth());
                case MENSUAL -> today.with(TemporalAdjusters.lastDayOfMonth());
                case BIMESTRAL -> today.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
                case TRIMESTRAL -> today.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth());
                case SEMESTRAL -> today.plusMonths(5).with(TemporalAdjusters.lastDayOfMonth());
                case ANUAL -> today.plusMonths(11).with(TemporalAdjusters.lastDayOfMonth());
                default -> today.with(TemporalAdjusters.lastDayOfMonth());
            };
            return adjustToPreviousBusinessDay(rawDate);
        }

        rawDate = switch (frequency) {
            // Viernes de la semana siguiente a la última visita
            case SEMANAL -> {
                LocalDate mondayOfVisitWeek = lastVisit.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield mondayOfVisitWeek.plusWeeks(1).with(DayOfWeek.FRIDAY);
            }
            // Quincena siguiente: si fue en días 1-15 -> fin de mes; si fue 16-31 -> día 15 del mes siguiente
            case QUINCENAL -> lastVisit.getDayOfMonth() <= 15
                    ? lastVisit.with(TemporalAdjusters.lastDayOfMonth())
                    : lastVisit.plusMonths(1).withDayOfMonth(15);
            // Último día del mes siguiente
            case MENSUAL -> lastVisit.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
            // Períodos multi-mes: fin del mes objetivo
            case BIMESTRAL -> lastVisit.plusMonths(2).with(TemporalAdjusters.lastDayOfMonth());
            case TRIMESTRAL -> lastVisit.plusMonths(3).with(TemporalAdjusters.lastDayOfMonth());
            case SEMESTRAL -> lastVisit.plusMonths(6).with(TemporalAdjusters.lastDayOfMonth());
            case ANUAL -> lastVisit.plusYears(1).with(TemporalAdjusters.lastDayOfMonth());
            default -> lastVisit.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
        };

        return adjustToPreviousBusinessDay(rawDate);
    }

    public ServiceDto toDto(Service s) {
        LocalDate today = LocalDate.now();
        String slaStatus = "ON_TIME";
        Long diasParaVisita = null;

        LocalDate nextVisit = s.getFechaProximaVisitaLimite();
        if (nextVisit == null && s.getFrecuenciaVisita() != null && s.getFrecuenciaVisita() != ServiceFrequency.A_DEMANDA) {
            nextVisit = calculateNextVisit(s.getFechaUltimaVisita(), s.getFrecuenciaVisita());
        } else if (nextVisit != null) {
            nextVisit = adjustToPreviousBusinessDay(nextVisit);
        }

        if (s.getFrecuenciaVisita() == ServiceFrequency.A_DEMANDA) {
            slaStatus = "A_DEMANDA";
        } else if (nextVisit != null) {
            diasParaVisita = ChronoUnit.DAYS.between(today, nextVisit);
            if (diasParaVisita < 0) {
                slaStatus = "OVERDUE";
            } else if (diasParaVisita <= (s.getDiasAvisoAlerta() != null ? s.getDiasAvisoAlerta() : 7)) {
                slaStatus = "UPCOMING";
            } else {
                slaStatus = "ON_TIME";
            }
        }

        List<EquipmentDto> equipments = s.getEquipments() != null ?
                s.getEquipments().stream()
                        .filter(Equipment::isActivo)
                        .map(equipmentService::toDto)
                        .collect(Collectors.toList()) : List.of();

        List<ContactDto> contacts = s.getContacts() != null ?
                s.getContacts().stream().map(c -> ContactDto.builder()
                        .id(c.getId())
                        .nombre(c.getNombre())
                        .cargo(c.getCargo())
                        .telefono(c.getTelefono())
                        .email(c.getEmail())
                        .notas(c.getNotas())
                        .clientId(s.getClient() != null ? s.getClient().getId() : null)
                        .serviceId(s.getId())
                        .build()
                ).collect(Collectors.toList()) : List.of();

        return ServiceDto.builder()
                .id(s.getId())
                .nombre(s.getNombre())
                .direccionFisica(s.getDireccionFisica())
                .localidad(s.getLocalidad())
                .provincia(s.getProvincia())
                .frecuenciaVisita(s.getFrecuenciaVisita())
                .diasAvisoAlerta(s.getDiasAvisoAlerta())
                .fechaUltimaVisita(s.getFechaUltimaVisita())
                .fechaProximaVisitaLimite(nextVisit)
                .notas(s.getNotas())
                .activo(s.isActivo())
                .clientId(s.getClient() != null ? s.getClient().getId() : null)
                .clientRazonSocial(s.getClient() != null ? s.getClient().getRazonSocial() : null)
                .totalEquipos(equipments.size())
                .slaStatus(slaStatus)
                .diasParaVisita(diasParaVisita)
                .equipments(equipments)
                .contacts(contacts)
                .build();
    }
}
