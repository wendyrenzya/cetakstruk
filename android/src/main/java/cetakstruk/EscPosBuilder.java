package cetakstruk;

import android.graphics.Bitmap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Builder untuk ESC/POS commands.
 * Compatible dengan kebanyakan printer thermal 58mm dan 80mm.
 */
public class EscPosBuilder {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    // ── Printer constants ─────────────────────────────────────
    private static final byte ESC  = 0x1B;
    private static final byte GS   = 0x1D;
    private static final byte LF   = 0x0A;
    private static final byte NUL  = 0x00;

    // ── Init ──────────────────────────────────────────────────

    public EscPosBuilder init() {
        write(new byte[]{ ESC, '@' });  // Initialize printer
        return this;
    }

    // ── Text alignment ────────────────────────────────────────

    public EscPosBuilder alignLeft()   { write(new byte[]{ ESC, 'a', 0 }); return this; }
    public EscPosBuilder alignCenter() { write(new byte[]{ ESC, 'a', 1 }); return this; }
    public EscPosBuilder alignRight()  { write(new byte[]{ ESC, 'a', 2 }); return this; }

    // ── Font style ────────────────────────────────────────────

    public EscPosBuilder bold(boolean on) {
        write(new byte[]{ ESC, 'E', on ? (byte) 1 : (byte) 0 });
        return this;
    }

    public EscPosBuilder underline(boolean on) {
        write(new byte[]{ ESC, '-', on ? (byte) 1 : (byte) 0 });
        return this;
    }

    /**
     * Font size: 1 = normal, 2 = double height & width
     */
    public EscPosBuilder fontSize(int size) {
        byte s = (byte)(size == 2 ? 0x11 : 0x00);  // double: 0x11, normal: 0x00
        write(new byte[]{ GS, '!', s });
        return this;
    }

    // ── Line spacing ──────────────────────────────────────────

    public EscPosBuilder lineSpacing(int dots) {
        write(new byte[]{ ESC, '3', (byte) dots });
        return this;
    }

    // ── Text ──────────────────────────────────────────────────

    public EscPosBuilder text(String s) {
        try {
            out.write(s.getBytes("UTF-8"));
        } catch (Exception e) {
            try { out.write(s.getBytes()); } catch (Exception ignored) {}
        }
        write(new byte[]{ LF });
        return this;
    }

    /**
     * Cetak dua kolom: teks kiri dan teks kanan, total width karakter.
     */
    public EscPosBuilder textRow(String left, String right, int totalWidth) {
        int spaces = totalWidth - left.length() - right.length();
        if (spaces < 1) spaces = 1;
        StringBuilder sb = new StringBuilder(left);
        for (int i = 0; i < spaces; i++) sb.append(' ');
        sb.append(right);
        return text(sb.toString());
    }

    // ── Separator ─────────────────────────────────────────────

    public EscPosBuilder separator(char ch) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 32; i++) sb.append(ch);
        return text(sb.toString());
    }

    // ── Line feed ─────────────────────────────────────────────

    public EscPosBuilder lineFeed(int n) {
        for (int i = 0; i < n; i++) write(new byte[]{ LF });
        return this;
    }

    // ── Bitmap / Logo ─────────────────────────────────────────

    /**
     * Cetak bitmap lewat raster mode ESC/POS (GS v 0).
     *
     * Printer thermal itu 1 bit per titik: tiap titik cuma bisa terbakar atau
     * tidak — tidak ada abu-abu. Jadi gambar dipadatkan jadi 1 bit per piksel,
     * 8 piksel per byte. Bitmap yang masuk sebaiknya sudah hitam-putih murni
     * (dikonversi di sisi pemanggil) supaya ambang 128 di bawah tidak menebak-nebak.
     */
    public EscPosBuilder bitmap(Bitmap bmp) {
        int w   = bmp.getWidth();
        int h   = bmp.getHeight();
        int bpr = (w + 7) / 8;   // byte per baris (8 titik = 1 byte)

        write(new byte[]{
            GS, 'v', '0', 0,
            (byte) (bpr & 0xFF), (byte) ((bpr >> 8) & 0xFF),
            (byte) (h   & 0xFF), (byte) ((h   >> 8) & 0xFF)
        });

        byte[] raster = new byte[bpr * h];
        int idx = 0;
        for (int y = 0; y < h; y++) {
            for (int bx = 0; bx < bpr; bx++) {
                int b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int px = bx * 8 + bit;
                    if (px < w) {
                        int pixel = bmp.getPixel(px, y);
                        int gray  = (((pixel >> 16) & 0xFF) * 299
                                   + ((pixel >>  8) & 0xFF) * 587
                                   + ( pixel        & 0xFF) * 114) / 1000;
                        if (gray < 128) b |= (1 << (7 - bit));   // gelap = titik terbakar
                    }
                }
                raster[idx++] = (byte) b;
            }
        }
        write(raster);
        return this;
    }

    // ── QR Code ───────────────────────────────────────────────

    /**
     * Print QR code via ESC/POS GS ( k commands.
     * @param data    URL atau teks yang di-encode ke QR
     * @param size    ukuran QR (1–8, default 6)
     */
    public EscPosBuilder qrCode(String data, int size) {
        try {
            byte[] content = data.getBytes(StandardCharsets.UTF_8);
            int len = content.length + 3;

            // Model (Model 2)
            write(new byte[]{ GS, '(', 'k', 4, 0, 49, 65, 50, 0 });
            // Size
            write(new byte[]{ GS, '(', 'k', 3, 0, 49, 67, (byte) size });
            // Error correction level (M = 49)
            write(new byte[]{ GS, '(', 'k', 3, 0, 49, 69, 49 });
            // Store data
            write(new byte[]{ GS, '(', 'k', (byte)(len & 0xFF), (byte)((len >> 8) & 0xFF), 49, 80, 48 });
            write(content);
            // Print
            write(new byte[]{ GS, '(', 'k', 3, 0, 49, 81, 48 });
        } catch (Exception e) {
            // Printer tidak support QR — skip, URL sudah dicetak sebagai teks (kalau ada)
        }
        return this;
    }

    // ── Cut ──────────────────────────────────────────────────

    public EscPosBuilder cut() {
        write(new byte[]{ GS, 'V', 66, 0 }); // Full cut dengan feed
        return this;
    }

    // ── Build ─────────────────────────────────────────────────

    public byte[] build() {
        return out.toByteArray();
    }

    // ── Internal ──────────────────────────────────────────────

    private void write(byte[] bytes) {
        try { out.write(bytes); } catch (IOException ignored) {}
    }
}
