package chatconnect;

import javax.swing.*;
import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Fenêtre de supervision du serveur. */
public class ServerWindow extends JFrame {
    private final JTextArea logs = new JTextArea();
    final JButton start = new JButton("Démarrer le serveur");
    private final JLabel status = new JLabel("En attente de démarrage");

    public ServerWindow() {
        super("ChatConnect | Serveur");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(680, 450);
        setLocationRelativeTo(null);
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JPanel header = new JPanel(new GridLayout(2, 1, 0, 5));
        JLabel title = new JLabel("Supervision du serveur TCP");
        title.setFont(new Font("SansSerif", Font.BOLD, 23));
        header.add(title); header.add(status);
        panel.add(header, BorderLayout.NORTH);
        logs.setEditable(false);
        logs.setFont(new Font("Monospaced", Font.PLAIN, 13));
        panel.add(new JScrollPane(logs), BorderLayout.CENTER);
        panel.add(start, BorderLayout.SOUTH);
        setContentPane(panel);
        start.addActionListener(e -> {
            start.setEnabled(false);
            status.setText("Démarrage sur le port 5000...");
            new Thread(() -> {
                try { new Server(this::log).start(); }
                catch (Exception ex) {
                    log("Erreur : " + ex.getMessage());
                    SwingUtilities.invokeLater(() -> { start.setEnabled(true); status.setText("Serveur arrêté"); });
                }
            }).start();
        });
    }

    private void log(String message) {
        SwingUtilities.invokeLater(() -> {
            logs.append(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + message + "\n");
            logs.setCaretPosition(logs.getDocument().getLength());
            if (message.startsWith("Serveur TCP")) status.setText("Actif • TCP 5000 • Site : http://localhost:" + WebServer.PORT);
        });
    }
}
