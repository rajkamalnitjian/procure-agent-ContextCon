package com.procureagent.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuoteRepository extends JpaRepository<Quote, Long> {
    /** The request's current quotes, best first. */
    List<Quote> findByRequestIdAndSupersededFalseOrderByScoreDesc(Long requestId);
}
