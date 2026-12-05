package chatconnect;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Serveur TCP : accepte les connexions et diffuse les messages. */
public class Server {
    public static final int PORT = 5000;
    private final Map<String, String> users = new HashMap<>();
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final Consumer<String> logger;

    public Server(Consumer<String> logger) throws IOException {
        this.logger = logger;
        // Les identifiants restent sur la machine serveur.
        for (String line : Files.readAllLines(Path.of("data/users.txt"), StandardCharsets.UTF_8)) {
            String[] parts = line.split(":", 2);
            if (parts.length == 2) users.put(parts[0], parts[1]);
        }
    }

    public void start() throws IOException {
        try (ServerSocket server = new ServerSocket(PORT);
             WebServer web = new WebServer()) {
            web.start();
            log("Site web : http://localhost:" + WebServer.PORT);
            log("Serveur TCP en écoute sur le port " + PORT);
            while (true) {
                Socket socket = server.accept();
                log("Connexion TCP : " + socket.getInetAddress().getHostAddress());
                // Un thread indépendant par client.
                new Thread(new ClientHandler(socket, this)).start();
            }
        }
    }

    public boolean authenticate(String username, String password) {
        return password.equals(users.get(username));
    }

    public synchronized boolean join(String name, ClientHandler client) {
        if (clients.containsKey(name)) return false;
        client.send("OK");
        clients.put(name, client);
        broadcast("INFO|" + name + " a rejoint le salon.");
        log(name + " connecté(e) | " + clients.size() + " client(s)");
        return true;
    }

    public synchronized void leave(String name, ClientHandler client) {
        if (clients.remove(name, client)) {
            broadcast("INFO|" + name + " a quitté le salon.");
            log(name + " déconnecté(e) | " + clients.size() + " client(s)");
        }
    }

    public synchronized void broadcast(String message) {
        for (ClientHandler client : clients.values()) client.send(message);
    }

    public void log(String text) { logger.accept(text); }

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--console")) {
            try { new Server(System.out::println).start(); }
            catch (IOException e) { System.err.println(e.getMessage()); }
        } else {
            javax.swing.SwingUtilities.invokeLater(() -> new ServerWindow().setVisible(true));
        }
    }
}
