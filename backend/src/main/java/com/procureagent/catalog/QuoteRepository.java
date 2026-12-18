package com.procureagent.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuoteRepository extends JpaRepository<Quote, Long> {
    List<Quote> findByRequestIdOrderByScoreDesc(Long requestId);
}
