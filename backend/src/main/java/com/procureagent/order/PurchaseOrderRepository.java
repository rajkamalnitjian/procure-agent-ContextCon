package com.procureagent.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    List<PurchaseOrder> findAllByOrderByIdDesc();

    List<PurchaseOrder> findByStatusIn(List<String> statuses);

    List<PurchaseOrder> findByRequestId(Long requestId);
}
