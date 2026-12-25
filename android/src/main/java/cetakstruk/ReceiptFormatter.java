package cetakstruk;

import org.json.JSONObject;

/**
 * Diimplementasikan per-app: mengubah data struk (JSON dari JS, format bebas)
 * jadi byte ESC/POS lewat {@link EscPosBuilder}.
 *
 * PrintBridge hanya bertanggung jawab atas koneksi Bluetooth & pengiriman ke
 * printer — layout struk (kop, kolom item, footer, dst) sepenuhnya milik app
 * yang memakai modul ini, karena tiap app punya kebutuhan struk yang berbeda.
 */
public interface ReceiptFormatter {
    byte[] build(JSONObject data) throws Exception;
}
