package com.cloudrecommendation.userdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {
    List<AiChatMessage> findByUserIdOrderByCreatedAtAscIdAsc(Long userId);

    @Modifying
    @Query("delete from AiChatMessage m where m.user.id = :userId")
    int deleteAllForUser(Long userId);
}
