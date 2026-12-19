package com.procureagent.approval;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailIgnoreCase(String email);

    List<AppUser> findByPasswordHashIsNullAndIdLessThanEqual(Long maxId);

    List<AppUser> findByRoleAndCostCenterOrderByIdAsc(String role, String costCenter);
}
