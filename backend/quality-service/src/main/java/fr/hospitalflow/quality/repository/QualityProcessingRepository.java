package fr.hospitalflow.quality.repository;

import java.util.UUID;
import fr.hospitalflow.quality.entity.QualityProcessingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QualityProcessingRepository extends JpaRepository<QualityProcessingEntity, UUID> {

    boolean existsBySourceTopicAndSourcePartitionAndSourceOffset(
            String sourceTopic,
            Integer sourcePartition,
            Long sourceOffset);
}
