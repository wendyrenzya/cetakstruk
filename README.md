# cetakstruk

Cetak struk ke printer thermal Bluetooth (ESC/POS) dari halaman web di dalam WebView Android.

## Contoh hasil

<img src="docs/contoh.png" width="300" alt="Simulasi struk">

Gambar ini simulasi dari byte ESC/POS yang dihasilkan `EscPosBuilder`, bukan foto cetakan. Huruf dan jarak di printer asli bisa berbeda.

Potongan kode penyusunnya:

```java
new EscPosBuilder().init()
    .alignCenter().fontSize(2).bold(true).text("TOKO CONTOH")
    .fontSize(1).bold(false).text("Jalan Contoh No. 1").separator('-')
    .alignLeft().textRow("Kopi susu x2", "36.000", 32)
    .textRow("Roti bakar x1", "18.000", 32).separator('-')
    .bold(true).textRow("TOTAL", "54.000", 32).bold(false)
    .alignCenter().text("Terima kasih")
    .qrCode("https://github.com/wendyrenzya/cetakstruk", 6)
    .lineFeed(3).cut().build();
```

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
