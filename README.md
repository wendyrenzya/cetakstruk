# cetakstruk

Cetak struk ke printer thermal Bluetooth (ESC/POS) dari halaman web di dalam WebView Android.

## Pakai

1. Masukkan folder `android/` sebagai modul library di proyek Android.
2. Buat kelas yang mengimplementasikan `ReceiptFormatter` untuk menyusun isi struk.
3. Pasang jembatannya:

```java
webView.addJavascriptInterface(new PrintBridge(this, webView, new MyReceiptFormatter()), "Android");
```

4. Sertakan `web/print-bridge.js` di halaman, lalu pakai `PrintBridge.printReceipt`, `getPairedDevices`, `savePrinterAddress`, `getSavedPrinterAddress`, `isBluetoothEnabled`. Hasil cetak dikirim ke `window.__onPrintResult` ("ok" atau "error:...").

## Catatan

- Muat hanya halaman yang Anda percaya, karena `addJavascriptInterface` terbuka untuk halaman apa pun yang dimuat WebView.
- Android 12 ke atas perlu izin runtime `BLUETOOTH_CONNECT`.
- Lebar garis pemisah tetap 32 karakter (kertas 58 mm).

Lisensi: MIT
