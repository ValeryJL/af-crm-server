package com.afcrm.server.repository;

import com.afcrm.server.model.EquipmentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EquipmentProfileRepository extends JpaRepository<EquipmentProfile, Long> {
    List<EquipmentProfile> findByActivoTrue();
}
