package com.procureagent.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DecisionEventRepository extends JpaRepository<DecisionEvent, Long> {
    List<DecisionEvent> findByRequestIdOrderByIdAsc(Long requestId);
}
