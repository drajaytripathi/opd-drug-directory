package io.github.drajaytripathi.opddrugs

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/**
 * Thin shell around assets/index.html. The page owns all the logic;
 * this class only stores files, takes photos and reads/writes backups.
 */
class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private val dataFile get() = File(filesDir, "data.json")
    private val photoDir get() = File(filesDir, "photos").apply { mkdirs() }
    private var backupIsFull = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        web = WebView(this)
        root.addView(web)
        setContentView(root)
        applyBars(true)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true // theme and recent searches
            allowFileAccess = true // photo thumbnails are file:// URLs
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        web.addJavascriptInterface(Bridge(), "Android")

        // targetSdk 35+ draws edge to edge; keep the page clear of the bars and the keyboard
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { goBack() }
        }

        if (savedInstanceState == null) web.loadUrl("file:///android_asset/index.html")
        else web.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Only reached below API 33; newer versions use the OnBackInvokedCallback")
    override fun onBackPressed() = goBack()

    // the page closes its sheets / steps back through searches first
    private fun goBack() = web.evaluateJavascript("handleBack()") { if (it != "true") finish() }

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }

    private fun applyBars(dark: Boolean) {
        val bg = if (dark) Color.parseColor("#0d1117") else Color.WHITE
        root.setBackgroundColor(bg)
        web.setBackgroundColor(bg)
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (dark) 0 else light, light)
        } else {
            @Suppress("DEPRECATION")
            window.statusBarColor = bg
            @Suppress("DEPRECATION")
            window.navigationBarColor = bg
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (dark) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    /** Everything the page can ask for, as window.Android.* */
    inner class Bridge {
        @JavascriptInterface
        fun load(): String = if (dataFile.exists()) dataFile.readText() else ""

        @JavascriptInterface
        fun save(json: String) = writeAtomic(dataFile, json.toByteArray())

        @JavascriptInterface
        fun photoBase(): String = Uri.fromFile(photoDir).toString() + "/"

        @JavascriptInterface
        fun deletePhoto(name: String) {
            File(photoDir, File(name).name).delete()
        }

        @JavascriptInterface
        fun pickPhoto(fromCamera: Boolean) = runOnUiThread { if (fromCamera) openCamera() else openGallery() }

        @JavascriptInterface
        fun backup(full: Boolean) = runOnUiThread { startBackup(full) }

        @JavascriptInterface
        fun restore() = runOnUiThread {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            startActivityForResult(i, REQ_RESTORE)
        }

        @JavascriptInterface
        fun setDark(dark: Boolean) = runOnUiThread { applyBars(dark) }

        @JavascriptInterface
        fun version(): String = BuildConfig.VERSION_NAME

        @JavascriptInterface
        fun openUrl(url: String) = runOnUiThread {
            if (!url.startsWith("https://")) return@runOnUiThread
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) {
                js("toast(${JSONObject.quote("No browser found")})")
            }
        }
    }

    // ---- photos ----

    private fun openCamera() {
        CameraProvider.cameraFile(cacheDir).delete()
        val uri = Uri.parse("content://$packageName.photos/camera.jpg")
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("", uri)
        try {
            startActivityForResult(i, REQ_CAMERA)
        } catch (e: ActivityNotFoundException) {
            js("onPhotoError(${JSONObject.quote("No camera app found")})")
        }
    }

    private fun openGallery() {
        val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        startActivityForResult(i, REQ_GALLERY)
    }

    /** Shrinks the photo to MAX_SIDE px, fixes its rotation and stores it as a small JPEG. */
    private fun storePhoto(open: () -> InputStream) = thread {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: error("not an image")
            val degrees = open().use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
            val scale = min(1f, MAX_SIDE.toFloat() / max(raw.width, raw.height))
            val m = Matrix().apply { postScale(scale, scale); postRotate(degrees) }
            val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            val name = "p${System.currentTimeMillis()}.jpg"
            FileOutputStream(File(photoDir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 75, it) }
            js("onPhoto(${JSONObject.quote(name)})")
        } catch (e: Exception) {
            js("onPhotoError(${JSONObject.quote("Couldn't read that photo")})")
        } finally {
            CameraProvider.cameraFile(cacheDir).delete()
        }
    }

    // ---- backup / restore ----

    private fun startBackup(full: Boolean) {
        backupIsFull = full
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(if (full) "application/zip" else "application/json")
            .putExtra(Intent.EXTRA_TITLE, if (full) "opd-drugs-full_$stamp.zip" else "opd-drugs-quick_$stamp.json")
        startActivityForResult(i, REQ_BACKUP)
    }

    private fun dataBytes() = if (dataFile.exists()) dataFile.readBytes() else "{}".toByteArray()

    private fun writeBackup(uri: Uri) = thread {
        try {
            val out = contentResolver.openOutputStream(uri) ?: error("no stream")
            if (!backupIsFull) out.use { it.write(dataBytes()) }
            else ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("data.json")); z.write(dataBytes()); z.closeEntry()
                photoDir.listFiles()?.forEach { f ->
                    z.putNextEntry(ZipEntry("photos/${f.name}"))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            js("onBackupDone(true, ${JSONObject.quote(if (backupIsFull) "Full backup saved" else "Quick backup saved")})")
        } catch (e: Exception) {
            js("onBackupDone(false, ${JSONObject.quote("Backup failed. Try again.")})")
        }
    }

    private fun isValidData(b: ByteArray) = try {
        JSONObject(String(b)).has("terms")
    } catch (e: Exception) {
        false
    }

    /** A .json restores keywords only (photos stay); a .zip replaces keywords and photos. */
    private fun restoreFrom(uri: Uri) = thread {
        val tmp = File(filesDir, "restore_tmp")
        try {
            BufferedInputStream(contentResolver.openInputStream(uri) ?: error("no stream")).use { ins ->
                ins.mark(4)
                val zip = ins.read() == 'P'.code && ins.read() == 'K'.code
                ins.reset()
                if (!zip) {
                    val b = ins.readBytes()
                    check(isValidData(b))
                    writeAtomic(dataFile, b)
                } else {
                    tmp.deleteRecursively(); tmp.mkdirs()
                    var data: ByteArray? = null
                    ZipInputStream(ins).use { z ->
                        while (true) {
                            val e = z.nextEntry ?: break
                            val name = File(e.name).name // never trust paths inside the zip
                            when {
                                e.isDirectory || name.isEmpty() -> {}
                                e.name == "data.json" -> data = z.readBytes()
                                e.name.startsWith("photos/") -> FileOutputStream(File(tmp, name)).use { z.copyTo(it) }
                            }
                        }
                    }
                    val d = data
                    check(d != null && isValidData(d))
                    photoDir.listFiles()?.forEach { it.delete() }
                    tmp.listFiles()?.forEach { it.renameTo(File(photoDir, it.name)) }
                    writeAtomic(dataFile, d)
                }
            }
            js("onRestoreDone(true, ${JSONObject.quote("Backup restored")})")
        } catch (e: Exception) {
            js("onRestoreDone(false, ${JSONObject.quote("That file isn't an OPD Drugs backup")})")
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun writeAtomic(f: File, bytes: ByteArray) {
        val t = File(f.parentFile, f.name + ".tmp")
        FileOutputStream(t).use { it.write(bytes); it.fd.sync() }
        t.renameTo(f)
    }

    @Deprecated("Plain Activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK) return
        val uri = data?.data
        when (requestCode) {
            REQ_CAMERA -> storePhoto { FileInputStream(CameraProvider.cameraFile(cacheDir)) }
            REQ_GALLERY -> if (uri != null) storePhoto { contentResolver.openInputStream(uri) ?: error("no stream") }
            REQ_BACKUP -> if (uri != null) writeBackup(uri)
            REQ_RESTORE -> if (uri != null) restoreFrom(uri)
        }
    }

    companion object {
        private const val REQ_CAMERA = 1
        private const val REQ_GALLERY = 2
        private const val REQ_BACKUP = 3
        private const val REQ_RESTORE = 4
        private const val MAX_SIDE = 1000
    }
}
