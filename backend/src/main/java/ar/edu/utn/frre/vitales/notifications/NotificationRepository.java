package ar.edu.utn.frre.vitales.notifications;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.security.Role;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("select n from Notification n where n.userId = :userId or n.role = :role order by n.createdAt desc, n.id desc")
    List<Notification> visibleTo(Long userId, Role role, Pageable pageable);

    @Query(value = "select notification_id from notification_read where user_id = :userId and notification_id in (:ids)",
            nativeQuery = true)
    Set<Long> readAmong(Long userId, List<Long> ids);

    /** The unique key decides, so two processes that notice the same thing at the same time write it once. */
    @Modifying
    @Query(value = """
            insert into notification (created_at, role, kind, title, body, link, dedupe_key)
            values (:at, :role, :kind, :title, cast(:body as text), :link, :key)
            on conflict (dedupe_key) do nothing""", nativeQuery = true)
    void insertOnce(Instant at, String role, String kind, String title, String body, String link, String key);

    @Modifying
    @Query(value = """
            insert into notification_read (notification_id, user_id)
            select id, :userId from notification where id = :notificationId and (user_id = :userId or role = :role)
            on conflict do nothing""", nativeQuery = true)
    void markRead(Long notificationId, Long userId, String role);

    @Modifying
    @Query(value = """
            insert into notification_read (notification_id, user_id)
            select id, :userId from notification where user_id = :userId or role = :role
            on conflict do nothing""", nativeQuery = true)
    void markAllRead(Long userId, String role);
}
