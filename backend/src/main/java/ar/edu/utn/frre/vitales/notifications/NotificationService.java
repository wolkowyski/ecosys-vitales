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

    private static final int TITLE_LENGTH = 200;

    private final NotificationRepository repository;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public void toUser(Long userId, String kind, String title, String body, String link) {
        repository.save(new Notification(clock.instant(), userId, null, kind, fit(title), body, link));
    }

    /** One notice per role; each user with that role sees it. */
    public void toRoles(List<Role> roles, String kind, String title, String body, String link) {
        for (Role role : roles) {
            repository.save(new Notification(clock.instant(), null, role, kind, fit(title), body, link));
        }
    }

    /** Like {@link #toRoles}, but only the first time for each {@code key}. */
    public void toRolesOnce(List<Role> roles, String kind, String title, String body, String link, String key) {
        for (Role role : roles) {
            repository.insertOnce(clock.instant(), role.name(), kind, fit(title), body, link, key + ":" + role.name());
        }
    }

    private static String fit(String title) {
        return title.length() <= TITLE_LENGTH ? title : title.substring(0, TITLE_LENGTH - 1) + "…";
    }

    @Transactional(readOnly = true)
    public List<NotificationOut> forUser(AppUser user, int limit) {
        List<Notification> found = repository.visibleTo(user.getId(), user.getRole(), PageRequest.of(0, limit));
        Set<Long> read = repository.readAmong(user.getId(), found.stream().map(Notification::getId).toList());
        return found.stream().map(n -> new NotificationOut(n.getId(), n.getCreatedAt(), n.getKind(), n.getTitle(),
                n.getBody(), n.getLink(), read.contains(n.getId()))).toList();
    }

    @Transactional
    public void markRead(Long notificationId, AppUser user) {
        repository.markRead(notificationId, user.getId(), user.getRole().name());
    }

    @Transactional
    public void markAllRead(AppUser user) {
        repository.markAllRead(user.getId(), user.getRole().name());
    }
}
