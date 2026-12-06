package com.fitly.app.persistence.repository;

import com.fitly.app.persistence.entity.NotificationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Spring Data writes the SQL for these methods from their names, or from the @Query text. */
public interface NotificationJpaRepository extends JpaRepository<NotificationEntity, Long> {

    /** The newest notifications of one user. Uses index ix_notifications_user_created. */
    List<NotificationEntity> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable page);

    /** How many notifications the user has not seen yet. */
    long countByUserIdAndReadAtIsNull(Long userId);

    /** Marks every unread notification of the user as read, in one UPDATE. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update NotificationEntity n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
