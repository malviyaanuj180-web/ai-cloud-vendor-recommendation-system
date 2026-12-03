package com.cloudrecommendation.history;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RecommendationRunRepository extends JpaRepository<RecommendationRun, Long> {

    List<RecommendationRun> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<RecommendationRun> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("delete from RecommendationRun r where r.user.id = :userId")
    int deleteAllForUser(Long userId);
}
