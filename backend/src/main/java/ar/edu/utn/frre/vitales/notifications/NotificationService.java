package ar.edu.utn.frre.vitales.notifications;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;

/** Creates notices and lists them per user (RSW 1.2.5, 1.3.5, 1.5.1, 1.7.2). */
@Service
public class NotificationService {

    public record NotificationOut(Long id, Instant createdAt, String kind, String title, String body, String link,
                                  boolean read) {}

    private final NotificationRepository repository;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public void toUser(Long userId, String kind, String title, String body, String link, String dedupeKey) {
        if (dedupeKey == null || !repository.existsByDedupeKey(dedupeKey)) {
            repository.save(new Notification(clock.instant(), userId, null, kind, title, body, link, dedupeKey));
        }
    }

    /** One notice per role (each user with that role sees it). Returns false if it already existed. */
    public boolean toRoles(List<Role> roles, String kind, String title, String body, String link, String dedupeKey) {
        boolean created = false;
        for (Role role : roles) {
            String key = dedupeKey == null ? null : dedupeKey + ":" + role.name();
            if (key == null || !repository.existsByDedupeKey(key)) {
                repository.save(new Notification(clock.instant(), null, role, kind, title, body, link, key));
                created = true;
            }
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<NotificationOut> forUser(AppUser user, int limit) {
        Set<Long> read = repository.readBy(user.getId());
        return repository.visibleTo(user.getId(), user.getRole(), PageRequest.of(0, limit)).stream()
                .map(n -> new NotificationOut(n.getId(), n.getCreatedAt(), n.getKind(), n.getTitle(), n.getBody(),
                        n.getLink(), read.contains(n.getId())))
                .toList();
    }

    @Transactional
    public void markRead(Long notificationId, Long userId) {
        repository.markRead(notificationId, userId);
    }

    @Transactional
    public void markAllRead(AppUser user) {
        forUser(user, 500).stream().filter(n -> !n.read()).forEach(n -> repository.markRead(n.id(), user.getId()));
    }

    public Instant now() {
        return clock.instant();
    }
}
