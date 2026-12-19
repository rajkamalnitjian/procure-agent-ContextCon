package com.procureagent.crustdata;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CrustdataCacheRepository extends JpaRepository<CrustdataCacheEntry, Long> {
    Optional<CrustdataCacheEntry> findByCacheKey(String cacheKey);
}
