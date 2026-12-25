package cetakstruk;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.util.UUID;

/**
 * JavascriptInterface generik untuk cetak struk ke printer thermal Bluetooth.
 *
 * Tiga hal yang paling berpengaruh di printer murah, lihat connectToPrinter():
 *   1. cancelDiscovery() sebelum connect, karena discovery aktif menggagalkan koneksi RFCOMM.
 *   2. Cadangan reflection createRfcommSocket(1) untuk printer yang data SDP-nya tidak benar.
 *   3. Coba sampai 3 kali.
 *
 * Layout struk BUKAN tanggung jawab kelas ini — itu disuntikkan lewat
 * {@link ReceiptFormatter} supaya modul ini tetap generik.
 *
 * Cara panggil dari JS (lihat web/print-bridge.js):
 *   Android.printReceipt(jsonString)
 *   Android.savePrinterAddress(address)
 *   Android.getSavedPrinterAddress()
 *   Android.isBluetoothEnabled()
 *   Android.getPairedDevices()
 */
public class PrintBridge {

    private static final String PREFS_NAME  = "printbridge_prefs";
    private static final String KEY_PRINTER = "printer_address";
    // UUID standar SPP (Serial Port Profile) untuk printer thermal
    private static final UUID   SPP_UUID    = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final Context context;
    private final WebView webView;            // dipakai untuk melapor hasil cetak balik ke JS
    private final ReceiptFormatter formatter;

    public PrintBridge(Context context, WebView webView, ReceiptFormatter formatter) {
        this.context   = context;
        this.webView   = webView;
        this.formatter = formatter;
    }

    // ── Pilihan printer ────────────────────────────────────────

    /**
     * Simpan MAC address printer yang dipilih user ke SharedPreferences.
     */
    @JavascriptInterface
    public void savePrinterAddress(String address) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_PRINTER, address).apply();
    }

    /**
     * Ambil MAC address printer yang tersimpan.
     */
    @JavascriptInterface
    public String getSavedPrinterAddress() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_PRINTER, "");
    }

    /**
     * Cek apakah Bluetooth aktif.
     */
    @JavascriptInterface
    public boolean isBluetoothEnabled() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        return adapter != null && adapter.isEnabled();
    }

    /**
     * Ambil daftar paired Bluetooth devices sebagai JSON array.
     * Format: [{"name": "EPSON TM-T82", "address": "AA:BB:CC:DD:EE:FF"}, ...]
     */
    @JavascriptInterface
    public String getPairedDevices() {
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) return "[]";

            JSONArray arr = new JSONArray();
            for (BluetoothDevice device : adapter.getBondedDevices()) {
                JSONObject obj = new JSONObject();
                obj.put("name",    device.getName() != null ? device.getName() : "Unknown");
                obj.put("address", device.getAddress());
                arr.put(obj);
            }
            return arr.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    // ── Print ───────────────────────────────────────────────────

    /**
     * Cetak struk ke printer thermal Bluetooth.
     *
     * @param jsonData JSON string struk. Formatnya bebas — diteruskan mentah ke
     *                 {@link ReceiptFormatter} milik app pemanggil.
     */
    @JavascriptInterface
    public void printReceipt(final String jsonData) {
        // Sengaja void + thread terpisah.
        //
        // @JavascriptInterface bersifat sinkron: selama Java belum return, thread
        // JS di WebView ikut terblokir. Menyambung ke printer bisa makan waktu
        // lama — apalagi dengan retry — jadi kalau printernya mati, aplikasi akan
        // membeku puluhan detik kalau ini dijalankan di thread pemanggil.
        new Thread(new Runnable() {
            @Override public void run() {
                final String result = doPrint(jsonData);
                postPrintResult(result);
            }
        }).start();
    }

    /** Lapor hasil cetak balik ke JS (window.__onPrintResult). */
    private void postPrintResult(final String result) {
        if (webView == null) return;
        // JSONObject.quote() meng-escape isinya — pesan error printer tidak boleh
        // bocor mentah ke dalam konteks JS.
        final String js = "window.__onPrintResult && window.__onPrintResult("
                        + JSONObject.quote(result) + ")";
        webView.post(new Runnable() {
            @Override public void run() {
                webView.evaluateJavascript(js, null);
            }
        });
    }

    private String doPrint(String jsonData) {
        String printerAddress = getSavedPrinterAddress();
        if (printerAddress.isEmpty()) {
            return "error:Printer belum dipilih.";
        }

        if (!isBluetoothEnabled()) {
            return "error:Bluetooth tidak aktif. Aktifkan Bluetooth dan coba lagi.";
        }

        BluetoothSocket socket = null;
        try {
            JSONObject data    = new JSONObject(jsonData);
            byte[] escposBytes = formatter.build(data);

            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            BluetoothDevice device   = adapter.getRemoteDevice(printerAddress);

            socket = connectToPrinter(device);

            OutputStream out = socket.getOutputStream();
            Thread.sleep(50); // beri jeda socket menstabilkan diri sebelum data pertama

            writeThrottled(out, escposBytes);

            return "ok";

        } catch (Exception e) {
            return "error:" + e.getMessage();
        } finally {
            closeQuiet(socket);
        }
    }

    // ── Koneksi printer ───────────────────────────────────────

    private BluetoothSocket connectToPrinter(BluetoothDevice device) throws Exception {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null && adapter.isDiscovering()) {
            adapter.cancelDiscovery();
        }

        Exception lastEx = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            BluetoothSocket socket = null;
            try {
                // Metode standar (secure, berbasis SDP) — coba duluan, paling stabil
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
                return socket;
            } catch (Exception e1) {
                closeQuiet(socket);
                try {
                    // Fallback: paksa channel 1 lewat reflection (insecure)
                    java.lang.reflect.Method m = device.getClass()
                            .getMethod("createRfcommSocket", new Class[]{ int.class });
                    socket = (BluetoothSocket) m.invoke(device, 1);
                    socket.connect();
                    return socket;
                } catch (Exception e2) {
                    closeQuiet(socket);
                    lastEx = e2;
                }
            }
            if (attempt < 3) Thread.sleep(400);
        }
        throw lastEx != null ? lastEx : new Exception("Gagal terhubung ke printer");
    }

    // Kirim bertahap, jangan sekali tembak.
    //
    // Buffer printer thermal kecil (sering cuma 512 byte). Menulis seluruh struk
    // sekaligus bisa meluberkannya: hasilnya cetakan terpotong atau karakter acak,
    // dan gejalanya tidak konsisten sehingga sulit dilacak. Ini makin penting kalau
    // logo (raster bitmap) ikut dicetak, karena ukurannya jauh lebih besar dari teks.
    private static void writeThrottled(OutputStream out, byte[] data) throws Exception {
        final int CHUNK = 256;
        for (int i = 0; i < data.length; i += CHUNK) {
            out.write(data, i, Math.min(CHUNK, data.length - i));
            out.flush();
            Thread.sleep(20); // beri waktu printer mengosongkan buffer
        }
    }

    private static void closeQuiet(BluetoothSocket s) {
        if (s == null) return;
        try { s.close(); } catch (Exception ignored) {}
    }
}
