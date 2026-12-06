package com.fitly.app.service;

import com.fitly.app.persistence.entity.NotificationEntity;
import com.fitly.app.persistence.entity.UserEntity;
import com.fitly.app.persistence.repository.NotificationJpaRepository;
import com.fitly.app.persistence.repository.UserJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Stores and reads the messages a user sees under the bell icon. */
@Service
public class NotificationService {

    private static final int MAX_LENGTH = 300;
    private static final int LIST_SIZE = 30;

    /** One notification as the web layer shows it. */
    public record NotificationView(Long id, String message, String link, LocalDateTime createdAt, boolean read) {
    }

    private final UserJpaRepository users;
    private final NotificationJpaRepository notifications;

    public NotificationService(UserJpaRepository users, NotificationJpaRepository notifications) {
        this.users = users;
        this.notifications = notifications;
    }

    /** Sends a message to a user. Unknown emails are ignored, a notification is never worth an error. */
    @Transactional
    public void notify(String email, String message, String link) {
        users.findByEmail(email).ifPresent(user -> notify(user, message, link));
    }

    /** Sends a message to a user. */
    @Transactional
    public void notify(UserEntity user, String message, String link) {
        String text = message.length() > MAX_LENGTH ? message.substring(0, MAX_LENGTH - 1) + "…" : message;
        notifications.save(new NotificationEntity(user, text, link));
    }

    /** The newest notifications, newest first. */
    @Transactional(readOnly = true)
    public List<NotificationView> list(String email) {
        return notifications.findByUserIdOrderByCreatedAtDescIdDesc(userId(email), PageRequest.of(0, LIST_SIZE))
                .stream()
                .map(n -> new NotificationView(n.getId(), n.getMessage(), n.getLink(), n.getCreatedAt(),
                        n.getReadAt() != null))
                .toList();
    }

    /** How many notifications are unread. */
    @Transactional(readOnly = true)
    public long unreadCount(String email) {
        return notifications.countByUserIdAndReadAtIsNull(userId(email));
    }

    /** Marks everything as read. */
    @Transactional
    public void markAllRead(String email) {
        notifications.markAllRead(userId(email), LocalDateTime.now());
    }

    private Long userId(String email) {
        return users.findByEmail(email).orElseThrow(() -> new NotFoundException("Unknown user")).getId();
    }
}
