package com.example.kafka;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KafkaSettingsTest {
    @TempDir Path directory;

    @Test
    void teamConfigurationAndRoles() throws Exception {
        String previous = System.getProperty("lab4.kafka.config");
        try {
            Path config = directory.resolve("kafka.properties");
            System.setProperty("lab4.kafka.config", config.toString());
            Files.writeString(config, "bootstrap.servers=192.168.1.5:9092\nmember.id=test\n"
                    + "role=producer\nconsumer.count=1\ncreate.topic=false\n");
            KafkaSettings settings = new KafkaSettings();
            assertEquals("192.168.1.5:9092", settings.broker());
            assertEquals("test", settings.member());
            assertTrue(settings.produces());
            assertFalse(settings.consumes());
            assertFalse(settings.createTopic());
            assertEquals("192.168.1.5:9092", settings.client("sender").getProperty("bootstrap.servers"));
            Files.writeString(config, "role=consumer\nconsumer.count=2\n");
            assertTrue(new KafkaSettings().consumes());
            assertFalse(new KafkaSettings().produces());
            Files.writeString(config, "role=unknown\n");
            assertThrows(IllegalArgumentException.class, KafkaSettings::new);
            Files.writeString(config, "consumer.count=0\n");
            assertThrows(IllegalArgumentException.class, KafkaSettings::new);
        } finally {
            if (previous == null) System.clearProperty("lab4.kafka.config");
            else System.setProperty("lab4.kafka.config", previous);
        }
    }
}
