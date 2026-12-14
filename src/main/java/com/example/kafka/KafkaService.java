package com.example.kafka;

import com.example.service.Calculator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

/** One application can demonstrate two producers and two consumers. */
@WebListener
public class KafkaService implements ServletContextListener {
    private static final Logger LOG = Logger.getLogger(KafkaService.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();
    private static volatile KafkaService instance;
    private KafkaSettings settings;
    private final List<KafkaProducer<String, String>> producers = new ArrayList<>();
    private final List<Thread> workers = new ArrayList<>();
    private final Map<String, KafkaConsumer<String, String>> consumers = new ConcurrentHashMap<>();
    private final Map<String, List<Integer>> assignments = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> counts = new ConcurrentHashMap<>();
    private final ArrayDeque<Map<String, Object>> received = new ArrayDeque<>();
    private volatile boolean running;
    private volatile String lastError = "";

    public static KafkaService get() {
        if (instance == null || instance.settings == null) {
            throw new IllegalStateException("Kafka не настроена. Проверьте журнал Tomcat.");
        }
        return instance;
    }

    @Override
    public void contextInitialized(ServletContextEvent event) {
        instance = this;
        try {
            settings = new KafkaSettings();
            if (settings.produces()) {
                for (int i = 1; i <= settings.producerCount(); i++) {
                    var properties = settings.client(settings.member() + "-producer-" + i);
                    properties.setProperty("key.serializer", StringSerializer.class.getName());
                    properties.setProperty("value.serializer", StringSerializer.class.getName());
                    properties.setProperty("acks", "all");
                    properties.setProperty("max.block.ms", "7000");
                    properties.setProperty("delivery.timeout.ms", "10000");
                    producers.add(new KafkaProducer<>(properties));
                }
            }
            running = true;
            Thread initializer = new Thread(() -> {
                if (settings.createTopic()) {
                    while (running) {
                        try { createTopic(); lastError = ""; break; }
                        catch (Exception ex) {
                            rememberError(ex);
                            try { Thread.sleep(3000); }
                            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
                        }
                    }
                }
                if (running && settings.consumes()) {
                    for (int i = 1; i <= settings.consumerCount(); i++) {
                        if (!running) { break; }
                        String id = settings.member() + "-consumer-" + i;
                        Thread worker = new Thread(() -> consume(id), id);
                        worker.setDaemon(true);
                        synchronized (workers) { workers.add(worker); }
                        worker.start();
                    }
                }
            }, "lab4-kafka-initializer");
            initializer.setDaemon(true);
            synchronized (workers) { workers.add(initializer); }
            initializer.start();
        } catch (Exception ex) {
            rememberError(ex);
        }
    }

    private void createTopic() throws Exception {
        try (AdminClient admin = AdminClient.create(settings.client(settings.member() + "-admin"))) {
            try {
                admin.createTopics(List.of(new NewTopic(settings.topic(), 2, (short) 1)))
                        .all().get(8, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException ex) {
                if (!(ex.getCause() instanceof TopicExistsException)) { throw ex; }
            }
        }
    }

    public Map<String, Object> publish(String expression, int producerNumber) throws Exception {
        if (!settings.produces()) {
            throw new IllegalStateException("Этот участник работает только как consumer.");
        }
        if (producerNumber < 1 || producerNumber > settings.producerCount()) {
            throw new IllegalArgumentException("Номер producer: от 1 до " + settings.producerCount() + ".");
        }
        BigDecimal result = Calculator.calculate(expression);
        String id = UUID.randomUUID().toString();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("id", id);
        message.put("producer", settings.member() + "-producer-" + producerNumber);
        message.put("expression", expression);
        message.put("result", result);
        message.put("time", Instant.now().toString());
        var record = new ProducerRecord<String, String>(settings.topic(), id, JSON.writeValueAsString(message));
        record.headers().add("type", "text".getBytes(StandardCharsets.UTF_8));
        record.headers().add("from", settings.member().getBytes(StandardCharsets.UTF_8));
        var metadata = producers.get(producerNumber - 1).send(record).get(12, TimeUnit.SECONDS);
        lastError = "";
        return Map.of("message", message, "topic", metadata.topic(),
                "partition", metadata.partition(), "offset", metadata.offset());
    }

    private void consume(String id) {
        var properties = settings.client(id);
        properties.setProperty(ConsumerConfig.GROUP_ID_CONFIG, settings.group());
        properties.setProperty(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        properties.setProperty(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        properties.setProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.setProperty(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        counts.put(id, new AtomicLong());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties)) {
            consumers.put(id, consumer);
            consumer.subscribe(List.of(settings.topic()));
            while (running) {
                var records = consumer.poll(Duration.ofMillis(500));
                assignments.put(id, consumer.assignment().stream().map(partition -> partition.partition()).sorted().toList());
                for (var record : records) {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("consumer", id);
                    entry.put("topic", record.topic());
                    entry.put("partition", record.partition());
                    entry.put("offset", record.offset());
                    // Keep the original string too: peers can send any valid text message.
                    entry.put("value", record.value());
                    entry.put("receivedAt", Instant.now().toString());
                    synchronized (received) {
                        received.addFirst(entry);
                        while (received.size() > 100) { received.removeLast(); }
                    }
                    counts.get(id).incrementAndGet();
                    LOG.info(id + " received " + record.topic() + " partition=" + record.partition()
                            + " offset=" + record.offset() + " " + record.value());
                }
                if (!records.isEmpty()) {
                    consumer.commitSync();
                    lastError = "";
                }
            }
        } catch (WakeupException ex) {
            if (running) { rememberError(ex); }
        } catch (Exception ex) {
            if (running) { rememberError(ex); }
        } finally {
            consumers.remove(id);
            assignments.remove(id);
        }
    }

    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("broker", settings.broker());
        result.put("topic", settings.topic());
        result.put("group", settings.group());
        result.put("member", settings.member());
        result.put("role", settings.role());
        result.put("canProduce", settings.produces());
        result.put("canConsume", settings.consumes());
        result.put("producerCount", producers.size());
        result.put("assignments", new LinkedHashMap<>(assignments));
        Map<String, Long> totals = new LinkedHashMap<>();
        counts.forEach((id, count) -> totals.put(id, count.get()));
        result.put("consumed", totals);
        result.put("activeConsumers", consumers.size());
        result.put("lastError", lastError);
        return result;
    }

    public List<Map<String, Object>> messages() {
        synchronized (received) { return new ArrayList<>(received); }
    }

    private void rememberError(Exception ex) {
        lastError = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        LOG.log(Level.WARNING, "Kafka: " + lastError, ex);
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        running = false;
        consumers.values().forEach(KafkaConsumer::wakeup);
        List<Thread> snapshot;
        synchronized (workers) { snapshot = new ArrayList<>(workers); }
        for (Thread worker : snapshot) {
            try { worker.join(10000); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); break; }
        }
        producers.forEach(producer -> producer.close(Duration.ofSeconds(3)));
        instance = null;
    }
}
