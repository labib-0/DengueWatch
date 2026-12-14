package com.denguewatch.ui;

import java.awt.Component;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;

/**
 * Configures JTable column widths and hover tooltips so long text stays accessible
 * without relying on truncated "..." labels.
 */
final class TableHelper {

    private TableHelper() {
    }

    static void configureColumns(JTable table, int[] preferredWidths, int[] minWidths) {
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.setRowHeight(26);
        table.getTableHeader().setReorderingAllowed(false);

        TooltipCellRenderer renderer = new TooltipCellRenderer();
        TableColumnModel model = table.getColumnModel();
        for (int i = 0; i < model.getColumnCount() && i < preferredWidths.length; i++) {
            TableColumn col = model.getColumn(i);
            col.setPreferredWidth(preferredWidths[i]);
            if (minWidths != null && i < minWidths.length) {
                col.setMinWidth(minWidths[i]);
            }
            col.setCellRenderer(renderer);
        }
    }

    private static final class TooltipCellRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable table,
                                                       Object value,
                                                       boolean isSelected,
                                                       boolean hasFocus,
                                                       int row,
                                                       int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            String text = value == null ? "" : value.toString();
            if (!text.isBlank()) {
                setToolTipText("<html><body style='width:260px'>"
                        + escapeHtml(text) + "</body></html>");
            } else {
                setToolTipText(null);
            }
            return this;
        }

        private String escapeHtml(String input) {
            return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;");
        }
    }
}
