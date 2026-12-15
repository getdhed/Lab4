package com.example.ejb;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

public class RemoteEjbClient {
    private final Path config;
    private final Properties settings = new Properties();

    public RemoteEjbClient() throws IOException {
        String file = System.getProperty("lab4.ejb.config");
        config = file == null ? null : Path.of(file);
        if (config != null) {
            try (var reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
                settings.load(reader);
            }
        }
    }

    public boolean enabled() { return Boolean.parseBoolean(settings.getProperty("enabled", "false")); }

    public Map<String, Object> status() {
        return Map.of("enabled", enabled(), "host", settings.getProperty("host", ""),
                "port", settings.getProperty("port", "3700"),
                "jndi", settings.getProperty("jndi.name", ""),
                "interface", CalculatorRemote.class.getName());
    }

    public String calculate(String expression, Path classes) throws Exception {
        if (!enabled()) {
            throw new IllegalStateException("Remote EJB выключен. Сначала настройте config/ejb.properties.");
        }
        if (settings.getProperty("host", "").isBlank() || settings.getProperty("jndi.name", "").isBlank()) {
            throw new IllegalStateException("Укажите host и jndi.name сервера одногруппника.");
        }
        int port = Integer.parseInt(settings.getProperty("port", "3700"));
        int timeout = Integer.parseInt(settings.getProperty("timeout.seconds", "15"));
        if (port < 1 || port > 65535 || timeout < 1 || timeout > 120) {
            throw new IllegalStateException("Неверный порт или timeout.seconds (допустимо 1–120).");
        }
        Path home = Path.of(settings.getProperty("glassfish.home", ""));
        Path javaExecutable = Path.of(settings.getProperty("java.executable", ""));
        Path clientJar = home.resolve("lib/gf-client.jar");
        if (!Files.isRegularFile(javaExecutable) || !Files.isRegularFile(clientJar)) {
            throw new IllegalStateException("Проверьте java.executable и glassfish.home в настройках EJB.");
        }
        List<String> command = new ArrayList<>();
        command.add(javaExecutable.toString());
        command.add("-Dfile.encoding=UTF-8");
        command.add("-Djava.net.preferIPv4Stack=true");
        command.addAll(List.of("--add-opens", "java.base/java.lang=ALL-UNNAMED"));
        if (Boolean.parseBoolean(settings.getProperty("bootstrap.modules", "false"))) {
            command.addAll(List.of("--module-path", home.resolve("lib/bootstrap").toString(),
                    "--add-modules", "ALL-MODULE-PATH"));
        }
        command.addAll(List.of("-cp", classes + java.io.File.pathSeparator + clientJar
                + java.io.File.pathSeparator + home.resolve("modules") + java.io.File.separator + "*",
                RemoteEjbRunner.class.getName(), config.toAbsolutePath().toString()));
        Path output = Files.createTempFile("lab4-ejb-result-", ".txt");
        Path log = Files.createTempFile("lab4-ejb-client-", ".log");
        Process process = null;
        try {
            command.add(output.toString());
            process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            try (var input = process.getOutputStream()) {
                input.write(expression.getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
                throw new IOException("Сервер EJB не ответил за " + timeout + " секунд.");
            }
            if (process.exitValue() != 0) {
                // Detailed diagnostics stay in the server log, not in the browser response.
                java.util.logging.Logger.getLogger(RemoteEjbClient.class.getName())
                        .warning(Files.readString(log, StandardCharsets.UTF_8));
                throw new IOException("Не удалось вызвать EJB. Проверьте адрес, JNDI, интерфейс и версию GlassFish.");
            }
            return Files.readString(output, StandardCharsets.UTF_8);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
            Files.deleteIfExists(output);
            Files.deleteIfExists(log);
        }
    }
}
