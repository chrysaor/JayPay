package com.jaypay.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class KafkaWarmUp implements SmartInitializingSingleton {

    private final KafkaAdmin kafkaAdmin;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final List<String> topics;

    public KafkaWarmUp(KafkaAdmin kafkaAdmin, KafkaTemplate<String, String> kafkaTemplate,
                       @Value("${logging.topic}") String loggingTopic, @Value("${flow.topic}") String flowTopic) {
        this.kafkaAdmin = kafkaAdmin;
        this.kafkaTemplate = kafkaTemplate;
        this.topics = List.of(loggingTopic, flowTopic);
    }

    @Override
    public void afterSingletonsInstantiated() {
        kafkaAdmin.clusterId();
        for (String topic : topics) {
            try {
                kafkaTemplate.partitionsFor(topic);
            } catch (RuntimeException e) {
                log.warn("Could not read the partitions of {} before taking requests", topic, e);
            }
        }
    }
}
