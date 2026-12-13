package com.cloudrecommendation.userdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SavedRecommendationRepository extends JpaRepository<SavedRecommendation, Long> {
    List<SavedRecommendation> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<SavedRecommendation> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("delete from SavedRecommendation s where s.user.id = :userId")
    int deleteAllForUser(Long userId);
}
