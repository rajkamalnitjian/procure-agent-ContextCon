package com.procureagent.policy;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Long> {
    Optional<Budget> findByCostCenterAndPeriod(String costCenter, String period);

    /** SELECT ... FOR UPDATE, so two parallel orders cannot overspend the same budget. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Budget b where b.costCenter = :cc and b.period = :period")
    Optional<Budget> lockByCostCenterAndPeriod(@Param("cc") String costCenter, @Param("period") String period);
}
