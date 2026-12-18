package com.procureagent.negotiation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NegotiationRoundRepository extends JpaRepository<NegotiationRound, Long> {
    List<NegotiationRound> findByNegotiationIdOrderByIdAsc(Long negotiationId);
}
