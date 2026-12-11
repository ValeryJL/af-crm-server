package com.afcrm.server.service;

import com.afcrm.server.dto.SlaAlertDto;
import com.afcrm.server.model.Equipment;
import com.afcrm.server.model.EquipmentPart;
import com.afcrm.server.model.Service;
import com.afcrm.server.model.ServiceFrequency;
import com.afcrm.server.repository.EquipmentPartRepository;
import com.afcrm.server.repository.EquipmentRepository;
import com.afcrm.server.repository.ServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class SlaAlertService {

    private final ServiceRepository serviceRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentPartRepository partRepository;
    private final ServiceEntityService serviceEntityService;

    @Transactional(readOnly = true)
    public List<SlaAlertDto> calculateAlerts() {
        List<SlaAlertDto> alerts = new ArrayList<>();
        LocalDate today = LocalDate.now();

        // 1. Service Visit SLAs
        List<Service> services = serviceRepository.findByActivoTrue();
        for (Service s : services) {
            if (s.getClient() != null && !s.getClient().isActivo()) {
                continue;
            }
            LocalDate nextVisit = s.getFechaProximaVisitaLimite();
            if (nextVisit == null && s.getFrecuenciaVisita() != null && s.getFrecuenciaVisita() != ServiceFrequency.A_DEMANDA) {
                nextVisit = serviceEntityService.calculateNextVisit(s.getFechaUltimaVisita(), s.getFrecuenciaVisita());
            } else if (nextVisit != null) {
                nextVisit = serviceEntityService.adjustToPreviousBusinessDay(nextVisit);
            }

            if (nextVisit != null) {
                long diff = ChronoUnit.DAYS.between(today, nextVisit);
                int avisoDias = s.getDiasAvisoAlerta() != null ? s.getDiasAvisoAlerta() : 7;

                if (diff < 0) {
                    alerts.add(SlaAlertDto.builder()
                            .tipo("CRITICAL_OVERDUE")
                            .severidad("RED")
                            .titulo("Visita Vencida: " + s.getNombre())
                            .descripcion("El servicio tiene la visita preventiva vencida por " + Math.abs(diff) + " días.")
                            .clientId(s.getClient() != null ? s.getClient().getId() : null)
                            .clientRazonSocial(s.getClient() != null ? s.getClient().getRazonSocial() : null)
                            .serviceId(s.getId())
                            .serviceNombre(s.getNombre())
                            .fechaLimite(nextVisit)
                            .diasDiferencia(diff)
                            .accionSugerida("Agendar Visita Urgente")
                            .build());
                } else if (diff <= avisoDias) {
                    alerts.add(SlaAlertDto.builder()
                            .tipo("UPCOMING_SLA")
                            .severidad("YELLOW")
                            .titulo("Próximo Service: " + s.getNombre())
                            .descripcion("Quedan " + diff + " días para cumplir la ventana de visita programada.")
                            .clientId(s.getClient() != null ? s.getClient().getId() : null)
                            .clientRazonSocial(s.getClient() != null ? s.getClient().getRazonSocial() : null)
                            .serviceId(s.getId())
                            .serviceNombre(s.getNombre())
                            .fechaLimite(nextVisit)
                            .diasDiferencia(diff)
                            .accionSugerida("Crear Orden de Trabajo")
                            .build());
                }
            }
        }

        // 2. Equipment Parts / Consumable Lifespan (Months AND Hours >= 80% / >= 90%)
        List<EquipmentPart> parts = partRepository.findAllWithLifespan();
        for (EquipmentPart part : parts) {
            Equipment eq = part.getEquipment();
            if (eq == null || !eq.isActivo()) {
                continue;
            }
            Service s = eq.getService();
            if (s != null && !s.isActivo()) {
                continue;
            }

            // 2a. Lifespan by calendar months
            if (part.getFechaUltimoCambio() != null && part.getVidaUtilMeses() != null && part.getVidaUtilMeses() > 0) {
                LocalDate expDate = part.getFechaUltimoCambio().plusMonths(part.getVidaUtilMeses());
                long diff = ChronoUnit.DAYS.between(today, expDate);
                int aviso = part.getAlertaTempranaDias() != null ? part.getAlertaTempranaDias() : 15;

                if (diff <= aviso) {
                    String desc = diff < 0 ?
                            "Parte vencida hace " + Math.abs(diff) + " días." :
                            "Consumible por vencer en " + diff + " días.";

                    alerts.add(SlaAlertDto.builder()
                            .tipo("CONSUMABLE_EXPIRED")
                            .severidad(diff < 0 ? "RED" : "ORANGE")
                            .titulo("Consumible (Calendario): " + part.getNombreParte())
                            .descripcion(desc + " (Equipo: " + eq.getNombre() + ")")
                            .clientId(s != null && s.getClient() != null ? s.getClient().getId() : null)
                            .clientRazonSocial(s != null && s.getClient() != null ? s.getClient().getRazonSocial() : null)
                            .serviceId(s != null ? s.getId() : null)
                            .serviceNombre(s != null ? s.getNombre() : null)
                            .equipmentId(eq.getId())
                            .equipmentNombre(eq.getNombre())
                            .fechaLimite(expDate)
                            .diasDiferencia(diff)
                            .accionSugerida("Solicitar Repuesto / Reemplazo")
                            .build());
                }
            }

            // 2b. Lifespan by operating hours (alert at >= 80%, critical RED at >= 90%)
            if (part.getVidaUtilHoras() != null && part.getVidaUtilHoras() > 0 && eq.getHorometroActual() != null) {
                double baseHoras = part.getHorometroUltimoCambio() != null ? part.getHorometroUltimoCambio() : 0.0;
                double horasUsadas = Math.max(0.0, eq.getHorometroActual() - baseHoras);
                double pct = (horasUsadas / part.getVidaUtilHoras()) * 100.0;

                if (pct >= 80.0) {
                    long pctRounded = Math.round(pct);
                    String severidad = pct >= 90.0 ? "RED" : "ORANGE";
                    String titulo = pct >= 100.0
                            ? "Consumible Vencido por Horas (" + pctRounded + "%): " + part.getNombreParte()
                            : "Consumible al " + pctRounded + "% de Vida Útil: " + part.getNombreParte();
                    String desc = String.format(
                            "Uso acumulado: %.0f / %.0f hs (%d%%). Equipo: %s.",
                            horasUsadas, part.getVidaUtilHoras(), pctRounded, eq.getNombre()
                    );

                    alerts.add(SlaAlertDto.builder()
                            .tipo("CONSUMABLE_EXPIRED")
                            .severidad(severidad)
                            .titulo(titulo)
                            .descripcion(desc)
                            .clientId(s != null && s.getClient() != null ? s.getClient().getId() : null)
                            .clientRazonSocial(s != null && s.getClient() != null ? s.getClient().getRazonSocial() : null)
                            .serviceId(s != null ? s.getId() : null)
                            .serviceNombre(s != null ? s.getNombre() : null)
                            .equipmentId(eq.getId())
                            .equipmentNombre(eq.getNombre())
                            .diasDiferencia(pct >= 100.0 ? -1L : 0L)
                            .accionSugerida(pct >= 90.0 ? "Reemplazo Urgente en Próxima Visita" : "Preparar Repuesto para Recambio")
                            .build());
                }
            }
        }

        return alerts;
    }
}
