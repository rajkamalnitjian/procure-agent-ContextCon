package com.procureagent.escalation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EscalationTicketRepository extends JpaRepository<EscalationTicket, Long> {
    List<EscalationTicket> findAllByOrderByIdDesc();

    List<EscalationTicket> findByRequestId(Long requestId);
}
