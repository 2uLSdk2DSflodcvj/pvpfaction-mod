package fr.pvpfaction.updater;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicProgressBarUI;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lightweight zero-dependency dark-themed Java Swing dialog for the PreLaunch Auto-Updater.
 * Isolated in its own class so AWT/Swing is never initialized during normal (up-to-date) game launches.
 */
public final class UpdaterSwingDialog {
	private static final Color BG_OUTER = new Color(0x13, 0x16, 0x1F);
	private static final Color BG_CARD = new Color(0x1B, 0x20, 0x2D);
	private static final Color BORDER_COLOR = new Color(0x2D, 0x35, 0x48);
	private static final Color ACCENT_GOLD = new Color(0xF5, 0xA6, 0x23);
	private static final Color ACCENT_BLUE = new Color(0x3B, 0x82, 0xF6);
	private static final Color ACCENT_GREEN = new Color(0x2E, 0xCC, 0x71);
	private static final Color ACCENT_RED = new Color(0xE7, 0x4C, 0x3C);
	private static final Color TEXT_PRIMARY = new Color(0xF0, 0xF3, 0xF8);
	private static final Color TEXT_MUTED = new Color(0x9C, 0xA6, 0xBA);

	private final JFrame frame;
	private final JLabel statusLabel;
	private final JProgressBar progressBar;
	private final JButton closeButton;
	private final CountDownLatch continueLatch = new CountDownLatch(1);
	private volatile boolean exitOnClose = false;

	private UpdaterSwingDialog(String modTitle, String currentVersion, String newVersion, String changelog) {
		this.frame = new JFrame(modTitle + " — Mise à jour automatique");
		this.frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		this.frame.setResizable(false);
		this.frame.setAlwaysOnTop(true);

		JPanel root = new JPanel(new BorderLayout(0, 12));
		root.setBackground(BG_OUTER);
		root.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(BORDER_COLOR, 1),
			new EmptyBorder(18, 20, 16, 20)
		));

		// === Header (Mod Title + Version Badge) ===
		JPanel headerPanel = new JPanel();
		headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));
		headerPanel.setOpaque(false);

		JLabel titleLabel = new JLabel("⚔ " + modTitle);
		titleLabel.setForeground(ACCENT_GOLD);
		titleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));

		JLabel subtitleLabel = new JLabel("Nouvelle mise à jour détectée :  v" + currentVersion + "   ➔   v" + newVersion);
		subtitleLabel.setForeground(TEXT_PRIMARY);
		subtitleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));

		headerPanel.add(titleLabel);
		headerPanel.add(Box.createVerticalStrut(4));
		headerPanel.add(subtitleLabel);
		root.add(headerPanel, BorderLayout.NORTH);

		// === Center (Changelog Notes) ===
		JPanel centerPanel = new JPanel(new BorderLayout(0, 6));
		centerPanel.setOpaque(false);

		JLabel notesHeader = new JLabel("Notes de mise à jour (Changelog) :");
		notesHeader.setForeground(TEXT_MUTED);
		notesHeader.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		centerPanel.add(notesHeader, BorderLayout.NORTH);

		JTextArea changelogArea = new JTextArea(
			(changelog != null && !changelog.isBlank()) ? changelog : "• Améliorations et correctifs divers."
		);
		changelogArea.setEditable(false);
		changelogArea.setLineWrap(true);
		changelogArea.setWrapStyleWord(true);
		changelogArea.setBackground(BG_CARD);
		changelogArea.setForeground(TEXT_PRIMARY);
		changelogArea.setCaretColor(TEXT_PRIMARY);
		changelogArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		changelogArea.setBorder(new EmptyBorder(10, 12, 10, 12));

		JScrollPane scrollPane = new JScrollPane(changelogArea);
		scrollPane.setPreferredSize(new Dimension(460, 135));
		scrollPane.setBorder(BorderFactory.createLineBorder(BORDER_COLOR, 1));
		scrollPane.getViewport().setBackground(BG_CARD);
		centerPanel.add(scrollPane, BorderLayout.CENTER);
		root.add(centerPanel, BorderLayout.CENTER);

		// === Footer (Status + ProgressBar + Fermer Button) ===
		JPanel footerPanel = new JPanel();
		footerPanel.setLayout(new BoxLayout(footerPanel, BoxLayout.Y_AXIS));
		footerPanel.setOpaque(false);

		this.statusLabel = new JLabel("Téléchargement de la mise à jour v" + newVersion + " en cours...");
		this.statusLabel.setForeground(TEXT_PRIMARY);
		this.statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		this.statusLabel.setAlignmentX(0.0F);

		this.progressBar = new JProgressBar(0, 100);
		this.progressBar.setValue(0);
		this.progressBar.setStringPainted(true);
		this.progressBar.setString("0 %");
		this.progressBar.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
		this.progressBar.setBackground(BG_CARD);
		this.progressBar.setForeground(ACCENT_BLUE);
		this.progressBar.setPreferredSize(new Dimension(460, 24));
		this.progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
		this.progressBar.setBorder(BorderFactory.createLineBorder(BORDER_COLOR, 1));
		this.progressBar.setAlignmentX(0.0F);
		this.progressBar.setUI(new BasicProgressBarUI() {
			@Override
			protected Color getSelectionBackground() {
				return TEXT_PRIMARY;
			}

			@Override
			protected Color getSelectionForeground() {
				return Color.WHITE;
			}
		});

		JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
		buttonRow.setOpaque(false);
		buttonRow.setAlignmentX(0.0F);

		this.closeButton = new JButton("Fermer");
		this.closeButton.setFocusPainted(false);
		this.closeButton.setBackground(BG_CARD);
		this.closeButton.setForeground(TEXT_PRIMARY);
		this.closeButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
		this.closeButton.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ACCENT_GOLD, 1),
			new EmptyBorder(6, 18, 6, 18)
		));
		this.closeButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		this.closeButton.setVisible(false);
		this.closeButton.addActionListener(e -> handleCloseAction());
		buttonRow.add(this.closeButton);

		footerPanel.add(this.statusLabel);
		footerPanel.add(Box.createVerticalStrut(8));
		footerPanel.add(this.progressBar);
		footerPanel.add(Box.createVerticalStrut(10));
		footerPanel.add(buttonRow);

		root.add(footerPanel, BorderLayout.SOUTH);

		this.frame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				if (closeButton.isVisible()) {
					handleCloseAction();
				}
			}
		});

		this.frame.setContentPane(root);
		this.frame.pack();
		this.frame.setLocationRelativeTo(null);
		this.frame.setVisible(true);
	}

	private void handleCloseAction() {
		if (exitOnClose) {
			System.exit(0);
		} else {
			continueLatch.countDown();
			frame.dispose();
		}
	}

	/**
	 * Opens the Swing updater window on the EDT, or returns null if the environment has no GUI display.
	 */
	public static UpdaterSwingDialog tryOpen(String modTitle, String currentVersion, String newVersion, String changelog) {
		try {
			System.setProperty("java.awt.headless", "false");
			if (GraphicsEnvironment.isHeadless()) {
				return null;
			}
			AtomicReference<UpdaterSwingDialog> ref = new AtomicReference<>();
			SwingUtilities.invokeAndWait(() -> ref.set(new UpdaterSwingDialog(modTitle, currentVersion, newVersion, changelog)));
			return ref.get();
		} catch (Throwable ignored) {
			return null;
		}
	}

	public void updateProgress(long bytesRead, long totalBytes, int percent) {
		SwingUtilities.invokeLater(() -> {
			if (percent < 0) {
				progressBar.setIndeterminate(true);
				progressBar.setString("Téléchargement... (" + formatMegabytes(bytesRead) + ")");
			} else {
				progressBar.setIndeterminate(false);
				int clamped = Math.max(0, Math.min(100, percent));
				progressBar.setValue(clamped);
				if (totalBytes > 0) {
					progressBar.setString(clamped + " %  (" + formatMegabytes(bytesRead) + " / " + formatMegabytes(totalBytes) + ")");
				} else {
					progressBar.setString(clamped + " %");
				}
			}
		});
	}

	public void setStatus(String message) {
		SwingUtilities.invokeLater(() -> statusLabel.setText(message));
	}

	/**
	 * Displays an error (e.g. SHA-256 mismatch or network drop), allows clicking "Fermer",
	 * and automatically closes ONLY the Swing window after 4 seconds so Minecraft boots on the old version.
	 */
	public void showErrorAndContinueGame(String errorMessage) {
		this.exitOnClose = false;
		SwingUtilities.invokeLater(() -> {
			progressBar.setIndeterminate(false);
			progressBar.setValue(100);
			progressBar.setForeground(ACCENT_RED);
			progressBar.setString("Erreur de mise à jour — Démarrage sur la version actuelle");
			statusLabel.setForeground(ACCENT_RED);
			statusLabel.setText("<html><body style='width: 440px'>" + escapeHtml(errorMessage) + "</body></html>");
			closeButton.setText("Continuer");
			closeButton.setHorizontalAlignment(SwingConstants.CENTER);
			closeButton.setVisible(true);
			frame.pack();
			frame.setLocationRelativeTo(null);
		});
		try {
			continueLatch.await(4, TimeUnit.SECONDS);
		} catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		} finally {
			SwingUtilities.invokeLater(frame::dispose);
		}
	}

	/**
	 * Displays the exact completion notice with a "Fermer" button and exits via System.exit(0) after 3 seconds.
	 */
	public void showSuccessAndExit(String installedVersion) {
		this.exitOnClose = true;
		String cleanVer = ModUpdaterCore.normalizeVersionString(installedVersion);
		String msg = "Mise à jour v" + cleanVer + " installée ! Cliquez sur Jouer dans votre launcher pour lancer le jeu.";

		SwingUtilities.invokeLater(() -> {
			progressBar.setIndeterminate(false);
			progressBar.setValue(100);
			progressBar.setForeground(ACCENT_GREEN);
			progressBar.setString("100 % — Intégrité SHA-256 vérifiée ✔");
			statusLabel.setForeground(ACCENT_GREEN);
			statusLabel.setText("<html><body style='width: 440px'><b>" + escapeHtml(msg) + "</b></body></html>");
			closeButton.setText("Fermer (3s)");
			closeButton.setVisible(true);
			frame.pack();
			frame.setLocationRelativeTo(null);
		});

		for (int sec = 3; sec >= 1; sec--) {
			final int remaining = sec;
			SwingUtilities.invokeLater(() -> closeButton.setText("Fermer (" + remaining + "s)"));
			try {
				Thread.sleep(1_000L);
			} catch (InterruptedException ignored) {
				break;
			}
		}
		System.exit(0);
	}

	public void disposeQuietly() {
		SwingUtilities.invokeLater(frame::dispose);
	}

	private static String formatMegabytes(long bytes) {
		if (bytes < 1024 * 1024) {
			return String.format(Locale.ROOT, "%.0f Ko", bytes / 1024.0);
		}
		return String.format(Locale.ROOT, "%.2f Mo", bytes / (1024.0 * 1024.0));
	}

	private static String escapeHtml(String s) {
		if (s == null) return "";
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
