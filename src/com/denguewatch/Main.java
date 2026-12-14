package com.denguewatch;

import com.denguewatch.ui.MainFrame;
import javax.swing.SwingUtilities;

/**
 * Application entry point for DengueWatch Dhaka.
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
