package com.example.kafka;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class KafkaSettings {
    private final Properties values = new Properties();

    public KafkaSettings() throws IOException {
        String file = System.getProperty("lab4.kafka.config");
        if (file != null) {
            try (var reader = Files.newBufferedReader(Path.of(file), StandardCharsets.UTF_8)) {
                values.load(reader);
            }
        }
        if (!role().matches("both|producer|consumer")) {
            throw new IllegalArgumentException("Kafka role must be both, producer or consumer.");
        }
        if (consumerCount() < 1 || consumerCount() > 10) {
            throw new IllegalArgumentException("consumer.count must be between 1 and 10.");
        }
        if (producerCount() < 1 || producerCount() > 10) {
            throw new IllegalArgumentException("producer.count must be between 1 and 10.");
        }
    }

    public String broker() { return values.getProperty("bootstrap.servers", "127.0.0.1:9092").trim(); }
    public String topic() { return values.getProperty("topic", "lab4-calculations").trim(); }
    public String group() { return values.getProperty("group.id", "lab4-team-consumers").trim(); }
    public String member() { return values.getProperty("member.id", "member").trim(); }
    public String role() { return values.getProperty("role", "both").trim(); }
    public int consumerCount() { return Integer.parseInt(values.getProperty("consumer.count", "2").trim()); }
    public int producerCount() { return Integer.parseInt(values.getProperty("producer.count", "2").trim()); }
    public boolean createTopic() { return Boolean.parseBoolean(values.getProperty("create.topic", "false")); }
    public boolean produces() { return !"consumer".equals(role()); }
    public boolean consumes() { return !"producer".equals(role()); }

    public Properties client(String clientId) {
        Properties result = new Properties();
        result.setProperty("bootstrap.servers", broker());
        result.setProperty("client.id", clientId);
        result.setProperty("request.timeout.ms", "5000");
        result.setProperty("default.api.timeout.ms", "7000");
        result.setProperty("metadata.recovery.strategy", "none");
        return result;
    }
}
