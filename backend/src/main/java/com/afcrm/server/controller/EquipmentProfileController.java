package com.afcrm.server.controller;

import com.afcrm.server.dto.EquipmentProfileDto;
import com.afcrm.server.service.EquipmentProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/equipment-profiles")
@RequiredArgsConstructor
public class EquipmentProfileController {

    private final EquipmentProfileService profileService;

    @GetMapping
    public ResponseEntity<List<EquipmentProfileDto>> getAllProfiles() {
        return ResponseEntity.ok(profileService.getAllActiveProfiles());
    }

    @GetMapping("/{id}")
    public ResponseEntity<EquipmentProfileDto> getProfileById(@PathVariable Long id) {
        return ResponseEntity.ok(profileService.getProfileById(id));
    }

    @PostMapping
    public ResponseEntity<EquipmentProfileDto> createProfile(@RequestBody EquipmentProfileDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(profileService.createProfile(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EquipmentProfileDto> updateProfile(@PathVariable Long id, @RequestBody EquipmentProfileDto dto) {
        return ResponseEntity.ok(profileService.updateProfile(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProfile(@PathVariable Long id) {
        profileService.deleteProfile(id);
        return ResponseEntity.noContent().build();
    }
}
