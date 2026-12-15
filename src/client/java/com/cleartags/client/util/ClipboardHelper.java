package com.cleartags.client.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

public final class ClipboardHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");

    private ClipboardHelper() {}

    /**
     * Copies a saved PNG screenshot file to the system clipboard as a bitmap image.
     * Safe to invoke from a background IO thread.
     */
    public static boolean copyImageFileToClipboard(File file) {
        if (file == null || !file.isFile()) return false;

        if (!GraphicsEnvironment.isHeadless()) {
            try {
                BufferedImage raw = ImageIO.read(file);
                if (raw == null) return false;

                // Convert to opaque RGB so Windows apps (Discord, LINE, Chrome, Paint) never glitch alpha
                BufferedImage rgb = new BufferedImage(raw.getWidth(), raw.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = rgb.createGraphics();
                try {
                    g.drawImage(raw, 0, 0, null);
                } finally {
                    g.dispose();
                }

                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageTransferable(rgb), null);
                return true;
            } catch (HeadlessException ignored) {
                // Fall through to OS fallback
            } catch (Exception e) {
                LOGGER.warn("AWT clipboard copy failed, trying OS fallback", e);
            }
        }

        // Windows fallback when JVM is running headless
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return copyImageWindowsPowerShell(file);
        }
        return false;
    }

    private static boolean copyImageWindowsPowerShell(File file) {
        try {
            String escapedPath = file.getAbsolutePath().replace("'", "''");
            String script = "Add-Type -AssemblyName System.Windows.Forms; "
                + "$img = [System.Drawing.Image]::FromFile('" + escapedPath + "'); "
                + "try { [System.Windows.Forms.Clipboard]::SetImage($img) } finally { $img.Dispose() }";

            Process process = new ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", script
            ).redirectErrorStream(true).start();
            return process.waitFor() == 0;
        } catch (Exception e) {
            LOGGER.error("Failed to copy screenshot via PowerShell fallback", e);
            return false;
        }
    }

    private static final class ImageTransferable implements Transferable {
        private final Image image;

        ImageTransferable(Image image) {
            this.image = image;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[] { DataFlavor.imageFlavor };
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException, IOException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return image;
        }
    }
}
