package chatconnect;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Queue;

/** Client TCP utilisé par une session du navigateur. */
public class WebSession implements Runnable, AutoCloseable {
    private final Socket socket = new Socket();
    private final BufferedReader in;
    private final PrintWriter out;
    private final Queue<String> messages = new ArrayDeque<>();
    volatile boolean active = true;
    volatile long lastSeen = System.currentTimeMillis();

    public static class LoginException extends IOException {
        public LoginException(String message) { super(message); }
    }

    public WebSession(String username, String password) throws IOException {
        try {
            socket.connect(new InetSocketAddress("127.0.0.1", Server.PORT), 5000);
            socket.setSoTimeout(5000);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            out.println("LOGIN|" + username + "|" + password);
            String response = in.readLine();
            if (!"OK".equals(response)) {
                throw new LoginException(response != null && response.startsWith("ERROR|") ? response.substring(6) : "Connexion refusée.");
            }
            socket.setSoTimeout(0);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    public void start() { new Thread(this, "web-tcp-receiver").start(); }

    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                synchronized (messages) {
                    if (messages.size() >= 1000) messages.poll();
                    messages.add(line);
                }
            }
        } catch (IOException ignored) { }
        finally { close(); }
    }

    public synchronized void send(String line) { if (active) out.println(line); }

    public String drain() {
        synchronized (messages) {
            String result = String.join("\n", messages);
            messages.clear();
            return result;
        }
    }

    public synchronized void close() {
        if (!active) return;
        active = false;
        out.println("QUIT");
        try { socket.close(); } catch (IOException ignored) { }
    }
}
