package fr.hospitalflow.reference.messaging;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReferenceOutboxRepository extends JpaRepository<ReferenceOutboxEntity, UUID> {

    @Query(value = """
            SELECT event.*
            FROM app.reference_outbox event
            WHERE event.published_at IS NULL
              AND NOT EXISTS (
                  SELECT 1
                  FROM app.reference_outbox earlier
                  WHERE earlier.service_code = event.service_code
                    AND earlier.published_at IS NULL
                    AND earlier.sequence_id < event.sequence_id
              )
            ORDER BY event.sequence_id
            LIMIT :batchSize
            FOR UPDATE OF event SKIP LOCKED
            """, nativeQuery = true)
    List<ReferenceOutboxEntity> lockPending(@Param("batchSize") int batchSize);
}
