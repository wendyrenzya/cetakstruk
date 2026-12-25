// ============================================================
// PRINT BRIDGE (sisi web)
// Wrapper supaya kode JS sama di browser maupun di APK yang memuat modul
// android PrintBridge lewat addJavascriptInterface(..., "Android").
// Di browser (bukan APK), fungsi cetak fallback lewat onUnavailable().
// ============================================================

const PrintBridge = (() => {

  const isApp = () => typeof Android !== 'undefined'

  // Default: log ke console. App pemanggil sebaiknya override ini dengan
  // notifikasi UI-nya sendiri (Toast, dsb) lewat setUnavailableHandler().
  let onUnavailable = (action) => {
    console.warn(`PrintBridge: ${action} hanya tersedia di aplikasi Android`)
  }

  function setUnavailableHandler(fn) {
    onUnavailable = fn
  }

  // ── Printer ─────────────────────────────────────────────────

  // Cetak struk. TIDAK mengembalikan hasil — Java menjalankan cetak di thread
  // terpisah (supaya WebView tidak membeku saat printer lambat/mati), hasilnya
  // datang belakangan lewat window.__onPrintResult di bawah.
  function printReceipt(data) {
    if (!isApp()) {
      onUnavailable('Cetak struk')
      return false
    }
    Android.printReceipt(JSON.stringify(data))
    return true
  }

  // Dipanggil BALIK dari Java (PrintBridge.postPrintResult) setelah cetak selesai.
  // App pemanggil override ini untuk custom UI (Toast, dsb) — definisikan lagi
  // window.__onPrintResult SETELAH memuat file ini kalau mau override.
  window.__onPrintResult = window.__onPrintResult || function (result) {
    if (typeof result === 'string' && result.indexOf('error:') === 0) {
      console.error('Print error:', result.slice(6))
    } else {
      console.log('Struk berhasil dicetak')
    }
  }

  function savePrinterAddress(address) {
    if (isApp()) Android.savePrinterAddress(address)
  }

  function getSavedPrinterAddress() {
    if (isApp()) return Android.getSavedPrinterAddress()
    return ''
  }

  function getPairedDevices() {
    if (!isApp()) return []
    try {
      return JSON.parse(Android.getPairedDevices())
    } catch {
      return []
    }
  }

  function isBluetoothEnabled() {
    if (!isApp()) return false
    return Android.isBluetoothEnabled()
  }

  return {
    isApp,
    setUnavailableHandler,
    printReceipt,
    savePrinterAddress,
    getSavedPrinterAddress,
    getPairedDevices,
    isBluetoothEnabled,
  }

})()
