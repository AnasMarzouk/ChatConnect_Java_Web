package chatconnect;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Traitement d'un client dans son propre thread. */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final Server server;
    private PrintWriter out;

    public ClientHandler(Socket socket, Server server) {
        this.socket = socket;
        this.server = server;
    }

    @Override
    public void run() {
        String username = null;
        try (Socket connection = socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8), true)) {
            out = writer;
            String first = in.readLine();
            if (first == null) return;
            String[] parts = first.split("\\|", 3);
            // La première requête doit obligatoirement être LOGIN.
            if (parts.length != 3 || !parts[0].equals("LOGIN") || !server.authenticate(parts[1], parts[2])) {
                send("ERROR|Identifiants incorrects.");
                server.log("Authentification refusée");
                return;
            }
            if (!server.join(parts[1], this)) {
                send("ERROR|Ce compte est déjà connecté.");
                return;
            }
            username = parts[1];
            String line;
            while ((line = in.readLine()) != null) {
                if (line.equals("QUIT")) break;
                if (line.startsWith("MSG|")) {
                    String text = line.substring(4).trim();
                    if (!text.isEmpty() && text.length() <= 500) {
                        server.broadcast("MSG|" + username + "|" + text);
                        server.log("Message transmis : " + username);
                    }
                }
            }
        } catch (IOException e) {
            server.log("Connexion interrompue : " + e.getMessage());
        } finally {
            if (username != null) server.leave(username, this);
        }
    }

    public synchronized void send(String message) {
        if (out != null) out.println(message);
    }
}
