package fr.hospitalflow.quality.repository;

import fr.hospitalflow.quality.entity.QualityOutboxEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QualityOutboxRepository extends JpaRepository<QualityOutboxEntity, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO app.quality_outbox (event_id, service_code, event_json, created_at)
            VALUES (:eventId, :serviceCode, :eventJson, :createdAt)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int enqueueIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("serviceCode") String serviceCode,
            @Param("eventJson") String eventJson,
            @Param("createdAt") Instant createdAt);

    @Query(value = """
            SELECT event.*
            FROM app.quality_outbox event
            WHERE event.published_at IS NULL
            ORDER BY event.created_at, event.event_id
            LIMIT :batchSize
            FOR UPDATE OF event SKIP LOCKED
            """, nativeQuery = true)
    List<QualityOutboxEntity> lockPending(@Param("batchSize") int batchSize);
}
