package com.procureagent.catalog;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "product")
public class Product extends BaseEntity {
    @Column(name = "supplier_id")
    public Long supplierId;
    public String sku;
    public String name;
    public String category;
    @Column(columnDefinition = "json")
    public String specs;
    @Column(name = "unit_price_paise")
    public long unitPricePaise;
    public int stock;
}
