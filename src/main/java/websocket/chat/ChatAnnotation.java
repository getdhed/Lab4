package websocket.chat;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.atomic.AtomicInteger;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpoint;
import org.apache.juli.logging.Log;
import org.apache.juli.logging.LogFactory;

@ServerEndpoint(value = "/websocket/chat")
public class ChatAnnotation {
    private static final Log log = LogFactory.getLog(ChatAnnotation.class);
    private static final String GUEST_PREFIX = "Guest";
    private static final AtomicInteger connectionIds = new AtomicInteger(0);
    private static final Set<ChatAnnotation> connections = new CopyOnWriteArraySet<>();

    private final String nickname;
    private Session session;
    private final Queue<String> messageBacklog = new ArrayDeque<>();
    private boolean messageInProgress = false;

    public ChatAnnotation() {
        nickname = GUEST_PREFIX + connectionIds.getAndIncrement();
    }

    @OnOpen
    public void start(Session session) {
        this.session = session;
        connections.add(this);
        broadcast(String.format("* %s %s", nickname, "has joined."));
    }

    @OnClose
    public void end() {
        connections.remove(this);
        broadcast(String.format("* %s %s", nickname, "has disconnected."));
    }

    @OnMessage
    public void incoming(String message) {
        String command = message.trim();
        if ("time".equalsIgnoreCase(command)) {
            broadcast("Current time: " + getCurrentTime());
        } else if (command.contains("dol")) {
            broadcast("2.86");
        } else if (command.contains("eu")) {
            broadcast("3.26");
        } else if (command.startsWith("calc ") || command.matches(".*[0-9+*/()=-].*")) {
            String expression = command.startsWith("calc ") ? command.substring(5) : command;
            try {
                broadcast(CalculatorClient.calculate(session.getRequestURI(), expression));
            } catch (IOException ex) {
                log.error("REST service error", ex);
                broadcast("Ошибка: REST-сервис недоступен.");
            }
        } else if ("rate".equalsIgnoreCase(command)) {
            broadcast("0.0");
        } else {
            broadcast(String.format("%s: %s", nickname, message));
        }
    }

    @OnError
    public void onError(Throwable t) {
        log.error("Chat Error: " + t, t);
    }

    private String getCurrentTime() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");
        return LocalTime.now().format(formatter);
    }

    private void sendMessage(String msg) throws IOException {
        synchronized (this) {
            if (messageInProgress) {
                messageBacklog.add(msg);
                return;
            }
            messageInProgress = true;
        }
        boolean queueHasMessagesToBeSent = true;
        String messageToSend = msg;
        do {
            session.getBasicRemote().sendText(messageToSend);
            synchronized (this) {
                messageToSend = messageBacklog.poll();
                if (messageToSend == null) {
                    messageInProgress = false;
                    queueHasMessagesToBeSent = false;
                }
            }
        } while (queueHasMessagesToBeSent);
    }

    private static void broadcast(String msg) {
        for (ChatAnnotation client : connections) {
            try {
                client.sendMessage(msg);
            } catch (IOException ioe) {
                if (log.isDebugEnabled()) {
                    log.debug("Chat Error: Failed to send message to client", ioe);
                }
                if (connections.remove(client)) {
                    try {
                        client.session.close();
                    } catch (IOException ignore) {
                        // Соединение уже закрыто.
                    }
                    broadcast(String.format("* %s %s", client.nickname, "has been disconnected."));
                }
            }
        }
    }
}
