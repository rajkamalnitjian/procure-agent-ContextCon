package com.procureagent.agent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgentRunRepository extends JpaRepository<AgentRun, Long> {
    List<AgentRun> findByRequestIdOrderByIdDesc(Long requestId);

    boolean existsByRequestIdAndStatus(Long requestId, String status);

    java.util.List<AgentRun> findByRequestIdAndStatus(Long requestId, String status);
}
