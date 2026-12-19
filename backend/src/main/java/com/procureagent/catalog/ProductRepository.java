package com.procureagent.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByCategory(String category);

    java.util.Optional<Product> findFirstBySupplierIdAndSku(Long supplierId, String sku);

    @Query("select p from Product p where (:category is null or p.category = :category) "
            + "and (:query is null or lower(p.name) like lower(concat('%', :query, '%')))")
    List<Product> search(@Param("category") String category, @Param("query") String query);
}
