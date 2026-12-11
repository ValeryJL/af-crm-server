package com.afcrm.server.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "equipment_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentProfile extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Column(columnDefinition = "text")
    private String descripcion;

    @Builder.Default
    @Column(name = "has_horometro", nullable = false)
    private boolean hasHorometro = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fixed_field_schemas", columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> fixedFieldSchemas = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "visit_field_schemas", columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> visitFieldSchemas = new ArrayList<>();

    @Builder.Default
    @Column(nullable = false)
    private boolean activo = true;
}
