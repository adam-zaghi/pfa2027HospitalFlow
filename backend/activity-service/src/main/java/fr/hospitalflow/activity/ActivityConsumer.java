package fr.hospitalflow.activity;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ActivityConsumer {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActivityConsumer.class);
    private final ActivityProcessor processor;

    public ActivityConsumer(ActivityProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(topics = {"${hospitalflow.activity.validated-topic}", "${hospitalflow.activity.heartbeat-topic}"})
    public void consume(ConsumerRecord<String, String> record) {
        String outcome = processor.process(record.key(), record.value());
        LOGGER.info("Activity outcome={} topic={} partition={} offset={} key={}",
                outcome, record.topic(), record.partition(), record.offset(), record.key());
    }
}
