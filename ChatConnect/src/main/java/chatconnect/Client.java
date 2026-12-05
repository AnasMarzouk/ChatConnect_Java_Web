package chatconnect;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Interface Swing et communication TCP côté client. */
public class Client extends JFrame {
    final JTextField host = new JTextField("localhost");
    final JTextField username = new JTextField();
    final JPasswordField password = new JPasswordField();
    final JButton login = new JButton("Se connecter");
    final JTextArea messages = new JTextArea();
    final JTextField input = new JTextField();
    final JButton send = new JButton("Envoyer");
    final JButton logout = new JButton("Se déconnecter");
    private final JLabel status = new JLabel("Connectez-vous pour accéder au salon.");
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private volatile Socket socket;
    private volatile PrintWriter out;

    public Client() {
        super("ChatConnect | Client");
        setSize(540, 470);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) { disconnect(); }
        });
        JPanel loginPanel = new JPanel(new BorderLayout(14, 14));
        loginPanel.setBorder(BorderFactory.createEmptyBorder(25, 30, 25, 30));
        JLabel title = new JLabel("ChatConnect");
        title.setFont(new Font("SansSerif", Font.BOLD, 32));
        loginPanel.add(title, BorderLayout.NORTH);
        JPanel form = new JPanel(new GridLayout(6, 1, 0, 6));
        form.add(new JLabel("Adresse du serveur (IP ou localhost)")); form.add(host);
        form.add(new JLabel("Nom d’utilisateur")); form.add(username);
        form.add(new JLabel("Mot de passe")); form.add(password);
        loginPanel.add(form, BorderLayout.CENTER);
        JPanel actions = new JPanel(new GridLayout(2, 1, 0, 8));
        actions.add(status); actions.add(login);
        loginPanel.add(actions, BorderLayout.SOUTH);
        content.add(loginPanel, "login");

        JPanel chatPanel = new JPanel(new BorderLayout(10, 10));
        chatPanel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JPanel header = new JPanel(new BorderLayout());
        JLabel salon = new JLabel("Salon commun");
        salon.setFont(new Font("SansSerif", Font.BOLD, 23));
        header.add(salon, BorderLayout.WEST); header.add(logout, BorderLayout.EAST);
        chatPanel.add(header, BorderLayout.NORTH);
        messages.setEditable(false); messages.setLineWrap(true); messages.setWrapStyleWord(true);
        messages.setFont(new Font("SansSerif", Font.PLAIN, 15));
        chatPanel.add(new JScrollPane(messages), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.add(input, BorderLayout.CENTER); bottom.add(send, BorderLayout.EAST);
        chatPanel.add(bottom, BorderLayout.SOUTH);
        content.add(chatPanel, "chat");
        setContentPane(content);
        login.addActionListener(e -> connect()); password.addActionListener(e -> connect());
        send.addActionListener(e -> sendMessage()); input.addActionListener(e -> sendMessage());
        logout.addActionListener(e -> disconnect());
    }

    private void connect() {
        if (!login.isEnabled()) return;
        String address = host.getText().trim();
        String name = username.getText().trim();
        String pass = new String(password.getPassword());
        if (address.isEmpty() || name.isEmpty() || pass.isEmpty() || name.contains("|") || pass.contains("|")) {
            status.setText("Veuillez vérifier les champs."); return;
        }
        login.setEnabled(false); status.setText("Connexion en cours...");
        // Le réseau s'exécute hors du thread graphique Swing.
        new Thread(() -> communicate(address, name, pass)).start();
    }

    private void communicate(String address, String name, String pass) {
        String reason = "Connexion fermée.";
        try (Socket connection = new Socket()) {
            socket = connection;
            connection.connect(new InetSocketAddress(address, Server.PORT), 5000);
            connection.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8), true);
            out.println("LOGIN|" + name + "|" + pass);
            String response = in.readLine();
            if (!"OK".equals(response)) {
                reason = response != null && response.startsWith("ERROR|") ? response.substring(6) : "Authentification impossible.";
                return;
            }
            connection.setSoTimeout(0);
            SwingUtilities.invokeLater(() -> {
                messages.setText(""); input.setText(""); password.setText("");
                setTitle("ChatConnect | " + name); cards.show(content, "chat");
                input.requestFocusInWindow();
            });
            String line;
            // Boucle de réception : les messages arrivent à tout moment.
            while ((line = in.readLine()) != null) {
                String display = line;
                if (line.startsWith("MSG|")) {
                    String[] p = line.split("\\|", 3);
                    if (p.length == 3) display = p[1] + " : " + p[2];
                } else if (line.startsWith("INFO|")) display = "[Salon] " + line.substring(5);
                String text = display;
                SwingUtilities.invokeLater(() -> { messages.append(text + "\n"); messages.setCaretPosition(messages.getDocument().getLength()); });
            }
        } catch (IOException e) { reason = "Connexion interrompue ou serveur inaccessible."; }
        finally {
            out = null; socket = null;
            String text = reason;
            SwingUtilities.invokeLater(() -> {
                cards.show(content, "login"); setTitle("ChatConnect | Client");
                status.setText(text); login.setEnabled(true);
            });
        }
    }

    private void sendMessage() {
        String text = input.getText().trim();
        PrintWriter writer = out;
        if (writer != null && !text.isEmpty() && text.length() <= 500) {
            writer.println("MSG|" + text); input.setText("");
        } else if (text.length() > 500) JOptionPane.showMessageDialog(this, "500 caractères maximum.");
    }

    private void disconnect() {
        try {
            if (out != null) out.println("QUIT");
            if (socket != null) socket.close();
        } catch (IOException ignored) { }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Client().setVisible(true));
    }
}
