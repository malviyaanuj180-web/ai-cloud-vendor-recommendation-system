package com.cloudrecommendation.userdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CostEstimateRecordRepository extends JpaRepository<CostEstimateRecord, Long> {
    List<CostEstimateRecord> findTop30ByUserIdOrderByCreatedAtDesc(Long userId);

    @Modifying
    @Query("delete from CostEstimateRecord c where c.user.id = :userId")
    int deleteAllForUser(Long userId);
}
