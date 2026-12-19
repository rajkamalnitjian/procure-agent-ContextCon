package com.procureagent.crustdata;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "crustdata_cache")
public class CrustdataCacheEntry extends BaseEntity {
    @Column(name = "cache_key")
    public String cacheKey;
    public String endpoint;
    @Column(name = "response_json")
    public String responseJson;
    @Column(name = "fetched_at")
    public Instant fetchedAt;
}
