package com.afcrm.server.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentDto {
    private Long id;
    private String nombre;
    private String marca;
    private String modelo;
    private String numeroSerie;
    private String ubicacion;
    private Double horometroActual;

    // Periodicidades en equipos (visitas obligatorias por calendario)
    private String periodicidadRegular;
    private Integer intervaloHorasRegular;
    private LocalDate fechaUltimaVisitaRegular;
    private LocalDate fechaProximaVisitaRegular;

    private String periodicidadServiceMayor;
    private LocalDate fechaUltimoServiceMayor;
    private LocalDate fechaProximoServiceMayor;
    private Integer intervaloHorasService;

    private Map<String, Object> specs;
    private Long profileId;
    private String profileNombre;
    private Boolean hasHorometro;
    private List<Map<String, Object>> visitFieldsOverride;
    private List<Map<String, Object>> effectiveVisitFields;
    private String notas;
    private Boolean activo;
    private Long serviceId;
    private String serviceNombre;
    private String clientRazonSocial;
    private List<EquipmentPartDto> parts;
}
