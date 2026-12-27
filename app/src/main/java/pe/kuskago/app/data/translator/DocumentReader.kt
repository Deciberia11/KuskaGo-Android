package pe.kuskago.app.data.translator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Xml
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

internal class DocumentProblem(message: String) : Exception(message)

internal object DocumentReader {
    private const val MAX_BYTES = 25 * 1024 * 1024
    private const val MAX_TEXT = 120000

    suspend fun read(context: Context, uri: Uri, progress: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            val file = File.createTempFile("lectura-", ".tmp", context.cacheDir)
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri).orEmpty()
                resolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { out ->
                        val buffer = ByteArray(32768)
                        var total = 0
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) throw DocumentProblem("El archivo supera 25 MB. Divídelo en partes.")
                            out.write(buffer, 0, n)
                        }
                    }
                } ?: throw DocumentProblem("No se pudo abrir el archivo.")
                val head = ByteArray(1024)
                file.inputStream().use { it.read(head) }
                val magic = String(head, Charsets.ISO_8859_1)
                val text = when {
                    magic.contains("%PDF-") -> pdf(file) {
                        ensureActive()
                        withContext(Dispatchers.Main) { progress(it) }
                    }
                    magic.startsWith("PK\u0003\u0004") -> office(file)
                    magic.startsWith("\u00d0\u00cf\u0011\u00e0") || magic.startsWith("{\\rtf") ->
                        throw DocumentProblem("Convierte el documento a PDF o DOCX y vuelve a abrirlo.")
                    else -> {
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.path, options)
                        if (options.outWidth > 0) image(file, options)
                        else if (mime.startsWith("text/") || mime == "application/json" ||
                            mime == "application/xml" || mime.isBlank() || mime == "application/octet-stream") plain(file)
                        else throw DocumentProblem("Formato no compatible. Exporta el documento como PDF o escanéalo.")
                    }
                }.trim()
                if (text.isBlank()) throw DocumentProblem("No se encontró texto. Prueba una foto más clara o con mejor luz.")
                if (text.length > MAX_TEXT) throw DocumentProblem("Documento demasiado largo. Divídelo en archivos más pequeños.")
                text
            } finally {
                file.delete()
            }
        }

    private fun plain(file: File): String {
        if (file.length() > MAX_TEXT * 4) throw DocumentProblem("Divide el texto en archivos más pequeños.")
        val bytes = file.readBytes()
        val utf16 = bytes.size > 1 && (bytes[0].toInt() == -1 && bytes[1].toInt() == -2 ||
            bytes[0].toInt() == -2 && bytes[1].toInt() == -1)
        val s = String(bytes, if (utf16) Charsets.UTF_16 else Charsets.UTF_8).removePrefix("\uFEFF")
        if (s.any { it == '\uFFFD' || (it.isISOControl() && !it.isWhitespace()) })
            throw DocumentProblem("No se reconoce el texto. Guarda el archivo como UTF-8 o PDF.")
        return s
    }

    private fun office(file: File): String = ZipFile(file).use { zip ->
        val docx = zip.getEntry("word/document.xml")
        val entry = docx ?: zip.getEntry("content.xml")
            ?: throw DocumentProblem("Usa Word DOCX, texto ODT o exporta el archivo como PDF.")
        if (entry.size !in 1L..8_388_608L) throw DocumentProblem("El documento es demasiado grande. Divídelo en partes.")
        zip.getInputStream(entry).use { stream ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            parser.setInput(stream, null)
            val out = StringBuilder()
            var paragraph = 0
            var textRun = false
            while (parser.nextToken() != XmlPullParser.END_DOCUMENT) {
                val name = parser.name
                when (parser.eventType) {
                    XmlPullParser.DOCDECL -> throw DocumentProblem("Exporta este documento como PDF.")
                    XmlPullParser.START_TAG -> when (name) {
                        "p", "h" -> paragraph++
                        "t" -> textRun = true
                        "tab", "s" -> out.append(' ')
                        "br", "line-break" -> out.append('\n')
                    }
                    XmlPullParser.END_TAG -> when (name) {
                        "p", "h" -> { paragraph--; out.append('\n') }
                        "t" -> textRun = false
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF ->
                        if (paragraph > 0 && (docx == null || textRun)) parser.text?.let { out.append(it) }
                }
                if (out.length > MAX_TEXT) throw DocumentProblem("Divide el documento en partes.")
            }
            out.toString()
        }
    }

    private fun image(file: File, options: BitmapFactory.Options): String {
        options.inJustDecodeBounds = false
        val side = maxOf(options.outWidth, options.outHeight)
        while (side / options.inSampleSize.coerceAtLeast(1) > 2400)
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        val rotation = when (runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrNull()) {
            6 -> 90
            3 -> 180
            8 -> 270
            else -> 0
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: throw DocumentProblem("No se pudo leer la imagen.")
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            Tasks.await(reader.process(InputImage.fromBitmap(bitmap, rotation))).text
        } finally { reader.close(); bitmap.recycle() }
    }

    private suspend fun pdf(file: File, progress: suspend (String) -> Unit): String {
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdf = try { PdfRenderer(fd) } catch (e: Exception) {
            fd.close()
            throw DocumentProblem("No se pudo abrir el PDF. Comprueba que sea válido y no tenga contraseña.")
        }
        return pdf.use {
            if (pdf.pageCount > 30) throw DocumentProblem("El PDF tiene más de 30 páginas. Divídelo antes de abrirlo.")
            val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val out = StringBuilder()
            val missing = mutableListOf<Int>()
            try {
                for (i in 0 until pdf.pageCount) {
                    progress("Leyendo página ${i+1} de ${pdf.pageCount}…")
                    pdf.openPage(i).use { page ->
                        val native = if (Build.VERSION.SDK_INT >= 35) runCatching {
                            page.textContents.joinToString("\n") { it.text }
                        }.getOrDefault("") else ""
                        val text = native.ifBlank {
                            val scale = 2100f / maxOf(page.width, page.height)
                            val bmp = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                Tasks.await(reader.process(InputImage.fromBitmap(bmp, 0))).text
                            } finally { bmp.recycle() }
                        }
                        if (text.isBlank()) missing.add(i+1) else out.append(text).append("\n\n")
                        if (out.length > MAX_TEXT) throw DocumentProblem("Divide el PDF en partes más pequeñas.")
                    }
                }
                if (missing.isNotEmpty()) progress("Sin texto en páginas " + missing.joinToString())
                else progress("")
                out.toString()
            } finally { reader.close() }
        }
    }
}
