package ar.edu.utn.frre.vitales.notifications;

import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.security.Role;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    boolean existsByDedupeKey(String dedupeKey);

    @Query("select n from Notification n where n.userId = :userId or n.role = :role order by n.createdAt desc, n.id desc")
    List<Notification> visibleTo(Long userId, Role role, Pageable pageable);

    @Query(value = "select notification_id from notification_read where user_id = :userId", nativeQuery = true)
    Set<Long> readBy(Long userId);

    @Modifying
    @Query(value = "insert into notification_read (notification_id, user_id) values (:notificationId, :userId) "
            + "on conflict do nothing", nativeQuery = true)
    void markRead(Long notificationId, Long userId);
}
