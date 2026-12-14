package com.example.ejb;

import com.example.service.RemoteEjbResource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RemoteEjbClientTest {
    @TempDir Path directory;

    @Test
    void disabledClientDoesNotContactServer() throws Exception {
        String previous = System.getProperty("lab4.ejb.config");
        try {
            Path config = directory.resolve("ejb.properties");
            Files.writeString(config, "enabled=false\n");
            System.setProperty("lab4.ejb.config", config.toString());
            RemoteEjbClient client = new RemoteEjbClient();
            assertFalse(client.enabled());
            assertThrows(IllegalStateException.class, () -> client.calculate("2+4*7", directory));
            RemoteEjbResource resource = new RemoteEjbResource();
            assertEquals(503, resource.calculate(Map.of("expression", "2+4*7")).getStatus());
            assertEquals(400, resource.calculate(Map.of("expression", " ")).getStatus());
            assertEquals(400, resource.calculate(Map.of("expression", 123)).getStatus());
            assertEquals(400, resource.calculate(null).getStatus());
            Files.writeString(config, "enabled=true\nhost=\n");
            assertThrows(IllegalStateException.class,
                    () -> new RemoteEjbClient().calculate("2+4*7", directory));
        } finally {
            if (previous == null) System.clearProperty("lab4.ejb.config");
            else System.setProperty("lab4.ejb.config", previous);
        }
    }
}
