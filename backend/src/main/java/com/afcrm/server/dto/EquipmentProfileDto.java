package com.afcrm.server.dto;

import lombok.*;

import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentProfileDto {
    private Long id;
    private String nombre;
    private String descripcion;
    private Boolean hasHorometro;
    private List<Map<String, Object>> fixedFieldSchemas;
    private List<Map<String, Object>> visitFieldSchemas;
    private Boolean activo;
}
