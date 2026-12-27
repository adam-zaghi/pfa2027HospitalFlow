package fr.hospitalflow.quality.messaging;

import fr.hospitalflow.quality.dto.ProcessingOutcome;
import fr.hospitalflow.quality.service.QualityEventProcessingService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class QualityEventConsumer {

    private static final Logger LOGGER = LoggerFactory.getLogger(QualityEventConsumer.class);

    private final QualityEventProcessingService processingService;

    public QualityEventConsumer(QualityEventProcessingService processingService) {
        this.processingService = processingService;
    }

    @KafkaListener(topics = "${hospitalflow.quality.raw-topic}")
    public void consume(ConsumerRecord<String, String> record) {
        ProcessingOutcome outcome = processingService.process(record);
        LOGGER.info(
                "Quality processing status={} eventId={} deduplicated={} reason={} topic={} partition={} offset={}",
                outcome.status(),
                outcome.eventId(),
                outcome.deduplicated(),
                outcome.rejectionReason(),
                record.topic(),
                record.partition(),
                record.offset());
    }
}
