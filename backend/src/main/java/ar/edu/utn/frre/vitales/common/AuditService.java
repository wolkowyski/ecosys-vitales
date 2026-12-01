package ar.edu.utn.frre.vitales.common;

import java.time.Clock;
import java.util.Map;

import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

/** Records critical actions in the same transaction as the change (RNF 1.5, RSW 1.1.8, RSW 1.6.7). */
@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final JsonMapper json;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, JsonMapper json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    public void record(Long userId, String action, String entity, Long entityId, Map<String, ?> detail) {
        String text = detail == null ? null : json.writeValueAsString(detail);
        repository.save(new AuditLog(clock.instant(), userId, action, entity, entityId, text));
    }
}
