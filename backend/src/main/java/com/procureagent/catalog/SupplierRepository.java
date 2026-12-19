package com.procureagent.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    java.util.Optional<Supplier> findFirstByCrustdataCompanyId(Long crustdataCompanyId);

    java.util.List<Supplier> findBySource(String source);
}
