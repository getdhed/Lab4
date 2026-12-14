package websocket.chat;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** WebSocket вызывает REST-сервис по HTTP, как требуется во второй части. */
public class CalculatorClient {
    public static String calculate(URI socketUri, String expression) throws IOException {
        String path = socketUri.getPath();
        String context = path.substring(0, path.length() - "/websocket/chat".length());
        // При размещении класса в штатном examples REST остаётся в TimeService.
        if ("/examples".equals(context)) {
            context = "/TimeService";
        }
        String protocol = "wss".equals(socketUri.getScheme()) || "https".equals(socketUri.getScheme())
                ? "https" : "http";
        String address = protocol + "://" + socketUri.getRawAuthority() + context
                + "/api/calculate?expression=" + URLEncoder.encode(expression, StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) URI.create(address).toURL().openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(5000);
        try {
            int status = connection.getResponseCode();
            InputStream stream = status == 200 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null || (status != 200 && status != 400)) {
                throw new IOException("REST-сервис вернул HTTP " + status);
            }
            try (InputStream input = stream) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }
}
