package ar.edu.utn.frre.vitales.common;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            select a from AuditLog a
            where (:entity is null or a.entity = :entity)
              and (:entityId is null or a.entityId = :entityId)
              and (:userId is null or a.userId = :userId)
            order by a.at desc, a.id desc""")
    Page<AuditLog> search(String entity, Long entityId, Long userId, Pageable pageable);

    List<AuditLog> findByEntityAndEntityIdOrderByAtDesc(String entity, Long entityId);
}
