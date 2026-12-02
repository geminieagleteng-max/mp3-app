package com.muji.mp3player.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.muji.mp3player.data.WeeklyFootprintSummary
import java.io.File
import java.io.FileOutputStream

object FootprintsShareHelper {

    fun formatDurationZh(ms: Long): String {
        val totalMin = (ms / 60_000L).toInt()
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return when {
            ms <= 0L -> "0 分鐘"
            totalMin < 1 -> "未滿 1 分鐘"
            hrs > 0 && mins > 0 -> "$hrs 小時 $mins 分"
            hrs > 0 -> "$hrs 小時"
            else -> "$mins 分鐘"
        }
    }

    fun shareLrcFile(context: Context, file: File, trackTitle: String) {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$trackTitle.lrc")
            putExtra(Intent.EXTRA_TEXT, "分享《$trackTitle》的對齊歌詞檔（拾音 HIROI）")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享對齊歌詞 (.lrc)")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun shareFootprintsCard(context: Context, summary: WeeklyFootprintSummary) {
        val bmp = renderFootprintsBitmap(summary)
        val shareDir = File(context.cacheDir, "share").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(shareDir, "hiroi_footprints.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()

        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "我的本週拾音足跡 🎧 #拾音HIROI")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享拾音足跡小卡")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun renderFootprintsBitmap(summary: WeeklyFootprintSummary): Bitmap {
        val w = 1080
        val h = 1440
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val paperBg = Color.parseColor("#F8F7F4")
        val cardBg = Color.parseColor("#FFFFFF")
        val mujiRed = Color.parseColor("#7F0019")
        val inkPrimary = Color.parseColor("#2B2B2B")
        val inkSecondary = Color.parseColor("#6B6B6B")
        val inkMuted = Color.parseColor("#9A9A9A")
        val hairline = Color.parseColor("#E3DFD7")

        canvas.drawColor(paperBg)

        val pad = 72f
        val cardRect = RectF(pad, pad, w - pad, h - pad)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardBg
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairline
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cardRect, 16f, 16f, cardPaint)
        canvas.drawRoundRect(cardRect, 16f, 16f, borderPaint)

        val innerLeft = pad + 64f
        val innerRight = w - pad - 64f
        var y = pad + 72f

        // Red stamp logo
        val stampSize = 68f
        val stampRect = RectF(innerLeft, y, innerLeft + stampSize, y + stampSize)
        val stampBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mujiRed
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        canvas.drawRoundRect(stampRect, 14f, 14f, stampBorder)

        val triPath = Path().apply {
            moveTo(innerLeft + stampSize * 0.34f, y + stampSize * 0.28f)
            lineTo(innerLeft + stampSize * 0.34f, y + stampSize * 0.72f)
            lineTo(innerLeft + stampSize * 0.72f, y + stampSize * 0.50f)
            close()
        }
        val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mujiRed
            style = Paint.Style.FILL
        }
        canvas.drawPath(triPath, triPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("拾音足跡", innerLeft + stampSize + 28f, y + 40f, titlePaint)

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 26f
            letterSpacing = 0.08f
        }
        canvas.drawText("HIROI WEEKLY · ${summary.weekLabel}", innerLeft + stampSize + 28f, y + 74f, subPaint)

        y += stampSize + 48f
        val linePaint = Paint().apply {
            color = hairline
            strokeWidth = 2f
        }
        canvas.drawLine(innerLeft, y, innerRight, y, linePaint)
        y += 58f

        // Total listening block
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 28f
        }
        canvas.drawText("本週累計聆聽", innerLeft, y, labelPaint)
        y += 74f

        val bigNumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mujiRed
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(formatDurationZh(summary.totalListeningMs), innerLeft, y, bigNumPaint)
        y += 64f
        canvas.drawLine(innerLeft, y, innerRight, y, linePaint)
        y += 58f

        // Top 3 tracks
        canvas.drawText("本週最常聽的歌", innerLeft, y, labelPaint)
        y += 54f

        val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mujiRed
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val songTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val songMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 26f
        }

        if (summary.topTracks.isEmpty()) {
            canvas.drawText("尚無本週播放紀錄，先去聽一首歌吧。", innerLeft, y + 10f, songMetaPaint)
            y += 90f
        } else {
            val maxTextWidth = (innerRight - innerLeft - 72f)
            summary.topTracks.forEachIndexed { idx, stat ->
                canvas.drawText("0${idx + 1}", innerLeft, y, rankPaint)
                val ellipsizedTitle = TextUtils.ellipsize(
                    stat.title,
                    songTitlePaint,
                    maxTextWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(ellipsizedTitle, innerLeft + 68f, y, songTitlePaint)
                y += 42f
                val artistPart = stat.artist.ifBlank { "拾音音樂庫" }
                val metaLine = "${formatDurationZh(stat.playMs)}  ·  $artistPart"
                val ellipsizedMeta = TextUtils.ellipsize(
                    metaLine,
                    songMetaPaint,
                    maxTextWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(ellipsizedMeta, innerLeft + 68f, y, songMetaPaint)
                y += 64f
            }
        }

        y += 16f
        canvas.drawLine(innerLeft, y, innerRight, y, linePaint)
        y += 58f

        // Ambient sound block
        canvas.drawText("本週最愛環境白噪音", innerLeft, y, labelPaint)
        y += 54f
        val ambValue = if (summary.favoriteAmbient != null && summary.favoriteAmbientMs > 0L) {
            "${summary.favoriteAmbient.label}  ·  ${formatDurationZh(summary.favoriteAmbientMs)}"
        } else {
            "尚未開啟環境音混音"
        }
        canvas.drawText(ambValue, innerLeft, y, songTitlePaint)

        // Footer
        val footerY = h - pad - 56f
        canvas.drawLine(innerLeft, footerY - 42f, innerRight, footerY - 42f, linePaint)
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 24f
            letterSpacing = 0.06f
        }
        canvas.drawText("拾音 HIROI  ·  拾起喜歡的聲音（本地私密統計）", innerLeft, footerY, footerPaint)

        return bmp
    }
}
