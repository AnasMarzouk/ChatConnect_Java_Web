package chatconnect;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Passerelle HTTP : chaque session web possède un vrai client TCP. */
public class WebServer implements AutoCloseable {
    public static final int PORT = Integer.getInteger("chatconnect.web.port", 8080);
    private final HttpServer http;
    private final Map<String, WebSession> sessions = new ConcurrentHashMap<>();
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private final ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor();

    public WebServer() throws IOException {
        http = HttpServer.create(new InetSocketAddress(PORT), 0);
        http.setExecutor(workers);
        http.createContext("/", this::handle);
    }

    public void start() {
        http.start();
        // Libère les comptes dont le navigateur ne contacte plus le serveur.
        cleaner.scheduleAtFixedRate(() -> {
            long now = System.currentTimeMillis();
            sessions.forEach((token, session) -> {
                if (now - session.lastSeen > 60000 && sessions.remove(token, session)) session.close();
            });
        }, 10, 10, TimeUnit.SECONDS);
    }

    private void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            if (method.equals("GET") && path.equals("/")) { asset(ex, "index.html", "text/html"); return; }
            if (method.equals("GET") && path.equals("/style.css")) { asset(ex, "style.css", "text/css"); return; }
            if (method.equals("GET") && path.equals("/script.js")) { asset(ex, "script.js", "text/javascript"); return; }
            if (method.equals("GET") && path.equals("/api/status")) { reply(ex, 200, "OK"); return; }
            if (method.equals("POST") && path.equals("/api/login")) { login(ex); return; }
            if (!path.startsWith("/api/")) { reply(ex, 404, "Page introuvable."); return; }
            String token = ex.getRequestHeaders().getFirst("X-Session");
            WebSession session = token == null ? null : sessions.get(token);
            if (session == null || !session.active) {
                if (session != null && sessions.remove(token, session)) session.close();
                reply(ex, 401, "Session terminée. Reconnectez-vous."); return;
            }
            session.lastSeen = System.currentTimeMillis();
            if (method.equals("GET") && path.equals("/api/messages")) {
                reply(ex, 200, session.drain());
            } else if (method.equals("POST") && path.equals("/api/send")) {
                String message = body(ex).trim();
                if (message.isEmpty() || message.length() > 500 || message.contains("\n") || message.contains("\r")) {
                    reply(ex, 400, "Message invalide (1 à 500 caractères, une ligne)."); return;
                }
                session.send("MSG|" + message);
                reply(ex, 200, "OK");
            } else if (method.equals("POST") && path.equals("/api/logout")) {
                sessions.remove(token, session);
                session.close();
                reply(ex, 200, "OK");
            } else reply(ex, 404, "Route inconnue.");
        } catch (IllegalArgumentException e) {
            reply(ex, 400, "Requête invalide.");
        } finally { ex.close(); }
    }

    private void login(HttpExchange ex) throws IOException {
        String[] credentials = body(ex).split("\n", -1);
        if (credentials.length != 2 || credentials[0].isBlank() || credentials[1].isBlank()
                || credentials[0].length() > 100 || credentials[1].length() > 100
                || credentials[0].contains("|") || credentials[1].contains("|") || credentials[0].contains("\r") || credentials[1].contains("\r")) {
            reply(ex, 400, "Identifiants invalides."); return;
        }
        WebSession session;
        try {
            // La passerelle ne lit jamais users.txt : le serveur TCP vérifie le compte.
            session = new WebSession(credentials[0], credentials[1]);
        } catch (WebSession.LoginException e) {
            reply(ex, 401, e.getMessage()); return;
        } catch (IOException e) {
            reply(ex, 503, "Serveur TCP indisponible."); return;
        }
        String token = UUID.randomUUID().toString();
        sessions.put(token, session);
        session.start();
        reply(ex, 200, token);
    }

    private String body(HttpExchange ex) throws IOException {
        byte[] data = ex.getRequestBody().readNBytes(4097);
        if (data.length > 4096) throw new IllegalArgumentException("Requête trop longue");
        return new String(data, StandardCharsets.UTF_8);
    }

    private void asset(HttpExchange ex, String file, String type) throws IOException {
        try (InputStream in = WebServer.class.getResourceAsStream("/web/" + file)) {
            if (in == null) { reply(ex, 404, "Fichier introuvable."); return; }
            write(ex, 200, in.readAllBytes(), type);
        }
    }

    private void reply(HttpExchange ex, int status, String text) throws IOException {
        write(ex, status, text.getBytes(StandardCharsets.UTF_8), "text/plain");
    }

    private void write(HttpExchange ex, int status, byte[] data, String type) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(status, data.length);
        ex.getResponseBody().write(data);
    }

    public void close() {
        http.stop(0);
        cleaner.shutdownNow();
        sessions.values().forEach(WebSession::close);
        sessions.clear();
        workers.shutdownNow();
    }
}
