package com.procureagent.policy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PolicyCheckRepository extends JpaRepository<PolicyCheck, Long> {
    Optional<PolicyCheck> findFirstByOrderIdOrderByIdDesc(Long orderId);
}
