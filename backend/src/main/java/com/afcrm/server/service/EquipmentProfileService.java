package com.afcrm.server.service;

import com.afcrm.server.dto.EquipmentProfileDto;
import com.afcrm.server.model.EquipmentProfile;
import com.afcrm.server.repository.EquipmentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EquipmentProfileService {

    private final EquipmentProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public List<EquipmentProfileDto> getAllActiveProfiles() {
        return profileRepository.findByActivoTrue().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EquipmentProfileDto getProfileById(Long id) {
        EquipmentProfile profile = profileRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Perfil de equipo no encontrado con ID: " + id));
        return toDto(profile);
    }

    @Transactional
    public EquipmentProfileDto createProfile(EquipmentProfileDto dto) {
        EquipmentProfile profile = EquipmentProfile.builder()
                .nombre(dto.getNombre())
                .descripcion(dto.getDescripcion())
                .hasHorometro(Boolean.TRUE.equals(dto.getHasHorometro()))
                .fixedFieldSchemas(dto.getFixedFieldSchemas() != null ? new ArrayList<>(dto.getFixedFieldSchemas()) : new ArrayList<>())
                .visitFieldSchemas(dto.getVisitFieldSchemas() != null ? new ArrayList<>(dto.getVisitFieldSchemas()) : new ArrayList<>())
                .activo(true)
                .build();
        return toDto(profileRepository.save(profile));
    }

    @Transactional
    public EquipmentProfileDto updateProfile(Long id, EquipmentProfileDto dto) {
        EquipmentProfile profile = profileRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Perfil de equipo no encontrado con ID: " + id));

        if (dto.getNombre() != null) profile.setNombre(dto.getNombre());
        profile.setDescripcion(dto.getDescripcion());
        if (dto.getHasHorometro() != null) profile.setHasHorometro(dto.getHasHorometro());
        if (dto.getFixedFieldSchemas() != null) {
            profile.setFixedFieldSchemas(new ArrayList<>(dto.getFixedFieldSchemas()));
        }
        if (dto.getVisitFieldSchemas() != null) {
            profile.setVisitFieldSchemas(new ArrayList<>(dto.getVisitFieldSchemas()));
        }
        if (dto.getActivo() != null) {
            profile.setActivo(dto.getActivo());
        }

        return toDto(profileRepository.save(profile));
    }

    @Transactional
    public void deleteProfile(Long id) {
        EquipmentProfile profile = profileRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Perfil de equipo no encontrado con ID: " + id));
        profile.setActivo(false);
        profileRepository.save(profile);
    }

    public EquipmentProfileDto toDto(EquipmentProfile profile) {
        return EquipmentProfileDto.builder()
                .id(profile.getId())
                .nombre(profile.getNombre())
                .descripcion(profile.getDescripcion())
                .hasHorometro(profile.isHasHorometro())
                .fixedFieldSchemas(profile.getFixedFieldSchemas() != null ? profile.getFixedFieldSchemas() : List.of())
                .visitFieldSchemas(profile.getVisitFieldSchemas() != null ? profile.getVisitFieldSchemas() : List.of())
                .activo(profile.isActivo())
                .build();
    }
}
