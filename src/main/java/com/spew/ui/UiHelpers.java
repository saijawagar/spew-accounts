package com.spew.ui;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.List;

public final class UiHelpers {

    public static final Font FONT_BASE = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FONT_BOLD = new Font("SansSerif", Font.BOLD, 15);
    public static final Font FONT_TITLE = new Font("SansSerif", Font.BOLD, 20);
    public static final Font FONT_KPI = new Font("SansSerif", Font.BOLD, 24);

    public static final Color ACCENT_BLUE = new Color(25, 65, 130);
    public static final Color ACCENT_GREEN = new Color(22, 120, 60);
    public static final Color ACCENT_RED = new Color(180, 40, 40);
    public static final Color ACCENT_AMBER = new Color(180, 100, 10);
    public static final Color CARD_BG = new Color(248, 250, 253);
    public static final Color BORDER_GRAY = new Color(210, 218, 228);

    private UiHelpers() {
    }

    public static JPanel createKpiCard(String title, JLabel valueLabel, Color accent) {
        JPanel card = new JPanel(new BorderLayout(4, 6));
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_GRAY, 1, true),
                new EmptyBorder(12, 16, 12, 16)
        ));
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(FONT_BOLD);
        titleLbl.setForeground(new Color(80, 90, 105));

        valueLabel.setFont(FONT_KPI);
        valueLabel.setForeground(accent);

        card.add(titleLbl, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    public static void styleTable(JTable table) {
        table.setFont(FONT_BASE);
        table.setRowHeight(30);
        table.getTableHeader().setFont(FONT_BOLD);
        table.setShowGrid(true);
        table.setGridColor(new Color(230, 234, 240));
    }

    public static JComboBox<String> createAutocompleteCombo(List<String> items) {
        JComboBox<String> combo = new JComboBox<>(items.toArray(new String[0]));
        combo.setEditable(true);
        combo.setFont(FONT_BASE);
        combo.setSelectedItem("");
        Component editorComp = combo.getEditor().getEditorComponent();
        if (editorComp instanceof JTextField tf) {
            tf.addKeyListener(new KeyAdapter() {
                @Override
                public void keyReleased(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_ESCAPE
                            || e.getKeyCode() == KeyEvent.VK_UP || e.getKeyCode() == KeyEvent.VK_DOWN) {
                        return;
                    }
                    String typed = tf.getText();
                    if (typed.isEmpty()) return;
                    String lower = typed.toLowerCase();
                    for (int i = 0; i < combo.getItemCount(); i++) {
                        String item = combo.getItemAt(i);
                        if (item != null && item.toLowerCase().startsWith(lower)) {
                            tf.setText(item);
                            tf.setSelectionStart(typed.length());
                            tf.setSelectionEnd(item.length());
                            break;
                        }
                    }
                }
            });
        }
        return combo;
    }

    public static void refreshComboItems(JComboBox<String> combo, List<String> items) {
        String current = getComboText(combo);
        combo.removeAllItems();
        for (String item : items) {
            combo.addItem(item);
        }
        combo.setSelectedItem(current);
    }

    public static String getComboText(JComboBox<String> combo) {
        Object ed = combo.getEditor().getItem();
        if (ed != null) return ed.toString().trim();
        Object sel = combo.getSelectedItem();
        return sel == null ? "" : sel.toString().trim();
    }

    public static boolean confirmDelete(Component parent, String itemDescription) {
        int res = JOptionPane.showConfirmDialog(
                parent,
                "Delete " + itemDescription + "?\nThis cannot be undone.",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );
        return res == JOptionPane.YES_OPTION;
    }

    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    public static void showInfo(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Info", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void setLargeFont(JComponent... comps) {
        for (JComponent c : comps) {
            c.setFont(FONT_BASE);
        }
    }
}
