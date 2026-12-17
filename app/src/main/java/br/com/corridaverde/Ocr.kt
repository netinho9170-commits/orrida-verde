package br.com.corridaverde

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/** Lê o texto da IMAGEM da tela (OCR), sem internet. Devolve as linhas, ou null se não deu. */
class Ocr(private val servico: AccessibilityService) {

    companion object { val disponivel: Boolean get() = Build.VERSION.SDK_INT >= 30 }

    private val reconhecedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile var ultimoErro: String = ""

    fun fechar() { try { reconhecedor.close() } catch (_: Exception) {}; executor.shutdown() }

    fun lerTela(ignorar: Rect?, resultado: (List<String>?) -> Unit) {
        if (!disponivel) { ultimoErro = "Android antigo"; resultado(null); return }
        try {
            servico.takeScreenshot(Display.DEFAULT_DISPLAY, executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                        var bmp: Bitmap? = null
                        try {
                            val hw = Bitmap.wrapHardwareBuffer(shot.hardwareBuffer, shot.colorSpace)
                            bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            shot.hardwareBuffer.close()
                        } catch (e: Exception) { ultimoErro = "falha na imagem" }
                        val img = bmp ?: run { resultado(null); return }
                        reconhecedor.process(InputImage.fromBitmap(img, 0))
                            .addOnSuccessListener { texto ->
                                val linhas = ArrayList<String>()
                                for (b in texto.textBlocks) for (l in b.lines) {
                                    val caixa = l.boundingBox
                                    if (ignorar != null && caixa != null && Rect.intersects(ignorar, caixa)) continue
                                    linhas.add(l.text)
                                }
                                img.recycle(); ultimoErro = ""
                                resultado(linhas)
                            }
                            .addOnFailureListener { img.recycle(); ultimoErro = "OCR falhou"; resultado(null) }
                    }
                    override fun onFailure(errorCode: Int) {
                        // errorCode 2 costuma ser tela protegida (não dá para capturar)
                        ultimoErro = if (errorCode == 2) "tela protegida" else "print falhou ($errorCode)"
                        resultado(null)
                    }
                })
        } catch (e: Exception) { ultimoErro = "erro no print"; resultado(null) }
    }
}
