package ar.edu.utn.frre.vitales.notifications;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.security.CurrentUser;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notifications;
    private final AlertService alerts;
    private final CurrentUser current;

    public NotificationController(NotificationService notifications, AlertService alerts, CurrentUser current) {
        this.notifications = notifications;
        this.alerts = alerts;
        this.current = current;
    }

    @GetMapping
    public List<NotificationService.NotificationOut> mine(@RequestParam(defaultValue = "50") int limit) {
        alerts.syncIfStale();
        return notifications.forUser(current.get(), Math.clamp(limit, 1, 200));
    }

    @PostMapping("/{id}/read")
    public void read(@PathVariable Long id) {
        notifications.markRead(id, current.get());
    }

    @PostMapping("/read-all")
    public void readAll() {
        notifications.markAllRead(current.get());
    }
}
