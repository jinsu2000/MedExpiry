package com.example.medexpiry.ocr

import android.content.Context
import android.graphics.Bitmap
import com.baidu.paddle.lite.MobileConfig
import com.baidu.paddle.lite.PaddlePredictor
import java.io.File
import kotlin.collections.ArrayDeque
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 真实 PaddleOCR 推理实现（参考官方 PaddleOCR-Android Demo 的算法）。
 * 流程：文本检测(det, DB) -> 按框裁切 -> 文本识别(rec, CTC 解码) -> 拼接。
 *
 * 需要在 app/src/main/assets 放入以下文件（用仓库根的 download_paddle_models 脚本获取）：
 *   ch_PP-OCRv4_det_infer.nb、ch_PP-OCRv4_rec_infer.nb、ppocr_keys_v1.txt
 * （ch_ppocr_mobile_v2.0_cls_infer.nb 方向分类可选，本实现默认省略）
 */
class PaddleOcrPredictor(context: Context) {

    private val detPredictor: PaddlePredictor
    private val recPredictor: PaddlePredictor
    private val recKeys: List<String>

    // 检测预处理（与 PP-OCRv4 训练一致）
    private val detMean = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val detStd = floatArrayOf(0.229f, 0.224f, 0.225f)
    private val detLimit = 960
    private val detThresh = 0.3f

    // 识别预处理
    private val recMean = floatArrayOf(0.5f, 0.5f, 0.5f)
    private val recStd = floatArrayOf(0.5f, 0.5f, 0.5f)
    private val recH = 48

    init {
        val detPath = copyAsset(context, "ch_PP-OCRv4_det_infer.nb")
        val recPath = copyAsset(context, "ch_PP-OCRv4_rec_infer.nb")
        detPredictor = createPredictor(detPath)
        recPredictor = createPredictor(recPath)
        recKeys = loadKeys(context, "ppocr_keys_v1.txt")
    }

    private fun createPredictor(modelPath: String): PaddlePredictor {
        val cfg = MobileConfig()
        cfg.setModelFromFile(modelPath)
        cfg.setThreads(4)
        return PaddlePredictor.createPaddlePredictor(cfg)
    }

    fun recognize(bitmap: Bitmap): OcrResult {
        val (detW, detH) = detInputSize(bitmap.width, bitmap.height)
        val detInput = bitmapToFloatArray(bitmap, detH, detW, detMean, detStd, 1f / 255f)
        val detTensor = detPredictor.getInput(0)
        detTensor.resize(longArrayOf(1, 3, detH.toLong(), detW.toLong()))
        detTensor.setData(detInput)
        detPredictor.run()

        val detOut = detPredictor.getOutput(0)
        val boxes = parseDetBoxes(detOut.shape(), detOut.getFloatData(), bitmap.width, bitmap.height)

        val lines = mutableListOf<String>()
        for (box in boxes) {
            val crop = cropByBox(bitmap, box) ?: continue
            val recW = max(recH, (recH * crop.width.toFloat() / crop.height).roundToInt())
            val recInput = bitmapToFloatArray(crop, recH, recW, recMean, recStd, 1f / 255f)
            val recTensor = recPredictor.getInput(0)
            recTensor.resize(longArrayOf(1, 3, recH.toLong(), recW.toLong()))
            recTensor.setData(recInput)
            recPredictor.run()
            val recOut = recPredictor.getOutput(0)
            val text = decodeRec(recOut.shape(), recOut.getFloatData())
            if (text.isNotBlank()) lines.add(text)
        }
        val raw = lines.joinToString("\n")
        return OcrResult(raw, lines)
    }

    private fun detInputSize(w: Int, h: Int): Pair<Int, Int> {
        val maxSide = max(w, h)
        val scale = if (maxSide > detLimit) detLimit.toFloat() / maxSide else 1f
        var tw = (w * scale / 32f).roundToInt() * 32
        var th = (h * scale / 32f).roundToInt() * 32
        if (tw < 32) tw = 32
        if (th < 32) th = 32
        return tw to th
    }

    /** Bitmap -> [1,3,H,W] 通道优先浮点数组 + 归一化（RGB 顺序） */
    private fun bitmapToFloatArray(
        bmp: Bitmap, h: Int, w: Int, mean: FloatArray, std: FloatArray, scale: Float,
    ): FloatArray {
        val resized = Bitmap.createScaledBitmap(bmp, w, h, true)
        val pixels = IntArray(w * h)
        resized.getPixels(pixels, 0, w, 0, 0, w, h)
        val arr = FloatArray(3 * w * h)
        var idx = 0
        for (c in 0..2) {
            for (i in 0 until w * h) {
                val p = pixels[i]
                val v = when (c) {
                    0 -> (p shr 16) and 0xFF
                    1 -> (p shr 8) and 0xFF
                    else -> p and 0xFF
                }.toFloat()
                arr[idx++] = (v * scale - mean[c]) / std[c]
            }
        }
        return arr
    }

    /**
     * DB 检测后处理：把概率图二值化后用 BFS 取连通域，得到轴对齐文本框。
     * 假设 det 输出 shape = [1,1,outH,outW]（概率 0~1）。
     */
    private fun parseDetBoxes(shape: LongArray, data: FloatArray, ow: Int, oh: Int): List<IntArray> {
        if (shape.size != 4) return emptyList()
        val outH = shape[2].toInt()
        val outW = shape[3].toInt()
        if (outH <= 0 || outW <= 0) return emptyList()

        val mask = BooleanArray(outW * outH)
        for (i in data.indices) if (data[i] > detThresh) mask[i] = true

        val visited = BooleanArray(outW * outH)
        val boxes = mutableListOf<IntArray>()
        val sx = ow.toFloat() / outW
        val sy = oh.toFloat() / outH

        for (start in mask.indices) {
            if (!mask[start] || visited[start]) continue
            // BFS 连通域（8 邻接）
            val queue = ArrayDeque<Int>().apply { add(start) }
            visited[start] = true
            var minX = outW; var minY = outH; var maxX = 0; var maxY = 0
            var count = 0
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val cx = cur % outW; val cy = cur / outW
                if (cx < minX) minX = cx; if (cy < minY) minY = cy
                if (cx > maxX) maxX = cx; if (cy > maxY) maxY = cy
                count++
                for (dx in -1..1) for (dy in -1..1) {
                    val nx = cx + dx; val ny = cy + dy
                    if (nx in 0 until outW && ny in 0 until outH) {
                        val ni = ny * outW + nx
                        if (mask[ni] && !visited[ni]) { visited[ni] = true; queue.add(ni) }
                    }
                }
            }
            if (count < 10) continue // 过滤噪点
            // 适度外扩
            val pad = 2
            val x1 = ((minX - pad) * sx).roundToInt().coerceIn(0, ow)
            val y1 = ((minY - pad) * sy).roundToInt().coerceIn(0, oh)
            val x2 = ((maxX + pad) * sx).roundToInt().coerceIn(0, ow)
            val y2 = ((maxY + pad) * sy).roundToInt().coerceIn(0, oh)
            if (x2 - x1 > 2 && y2 - y1 > 2) boxes.add(intArrayOf(x1, y1, x2, y2))
        }
        return boxes
    }

    private fun cropByBox(src: Bitmap, box: IntArray): Bitmap? {
        val (x1, y1, x2, y2) = box
        if (x2 <= x1 || y2 <= y1) return null
        return try { Bitmap.createBitmap(src, x1, y1, x2 - x1, y2 - y1) } catch (_: Exception) { null }
    }

    /** CTC 贪心解码：blank=0，跳过空白与重复 */
    private fun decodeRec(shape: LongArray, data: FloatArray): String {
        if (shape.size != 4) return ""
        val w = shape[2].toInt()
        val c = shape[3].toInt()
        if (w <= 0 || c <= 0) return ""
        val sb = StringBuilder()
        var prev = -1
        for (t in 0 until w) {
            var arg = 0
            var maxv = -Float.MAX_VALUE
            for (k in 0 until c) {
                val v = data[t * c + k]
                if (v > maxv) { maxv = v; arg = k }
            }
            if (arg == 0) { prev = -1; continue } // blank
            if (arg == prev) continue            // 重复
            prev = arg
            sb.append(recKeys.getOrNull(arg - 1) ?: continue)
        }
        return sb.toString()
    }

    private fun copyAsset(context: Context, name: String): String {
        val out = File(context.filesDir, name)
        if (!out.exists()) {
            context.assets.open(name).use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return out.absolutePath
    }

    private fun loadKeys(context: Context, name: String): List<String> =
        context.assets.open(name).bufferedReader().useLines { it.toList() }
}
