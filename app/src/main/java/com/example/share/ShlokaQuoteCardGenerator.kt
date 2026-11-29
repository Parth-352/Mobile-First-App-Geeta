package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.ShlokaContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a high-resolution, serene temple-manuscript PNG quote card for any Bhagavad Gita
 * shloka and shares it directly to WhatsApp or Android's ShareSheet via FileProvider
 * (zero storage permissions required).
 */
object ShlokaQuoteCardGenerator {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val CACHE_SUBDIR = "shared_quote_cards"

    suspend fun renderPreviewBitmap(context: Context, shloka: ShlokaContent): Bitmap =
        withContext(Dispatchers.Default) {
            drawShlokaCardBitmap(context, shloka)
        }

    suspend fun saveBitmapToCacheUri(context: Context, bitmap: Bitmap, shlokaId: String): Uri =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
            val safeId = shlokaId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "gita_bodh_${safeId}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }

    fun launchShareIntent(
        context: Context,
        imageUri: Uri,
        shloka: ShlokaContent,
        preferWhatsApp: Boolean
    ) {
        val caption = buildString {
            appendLine("॥ श्रीमद्भगवद्गीता • अध्याय ${shloka.chapter}, श्लोक ${shloka.verse} ॥")
            appendLine(shloka.sanskritDevanagari)
            appendLine()
            appendLine("मराठी अर्थ: ${shloka.marathiMeaning}")
            appendLine()
            append("— गीता बोध (Gita Bodh)")
        }

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (preferWhatsApp) {
            val pm = context.packageManager
            val waPackage = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
                try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (waPackage != null) {
                baseIntent.setPackage(waPackage)
                try {
                    context.startActivity(baseIntent)
                    return
                } catch (_: Exception) {
                    baseIntent.setPackage(null)
                }
            }
        }

        val chooser = Intent.createChooser(baseIntent, "गीता श्लोक शेअर करा")
        context.startActivity(chooser)
    }

    private fun drawShlokaCardBitmap(context: Context, shloka: ShlokaContent): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val serifTypeface = ResourcesCompat.getFont(context, R.font.noto_serif_devanagari)
            ?: Typeface.SERIF
        val displayTypeface = ResourcesCompat.getFont(context, R.font.rozha_one)
            ?: serifTypeface
        val sansTypeface = ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
            ?: Typeface.SANS_SERIF

        // 1. Warm Sacred Parchment vertical gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, CARD_HEIGHT.toFloat(),
                intArrayOf(
                    Color.parseColor("#FFFDF7"),
                    Color.parseColor("#FDF1DC"),
                    Color.parseColor("#F8DFBC")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // 2. Soft radiant Diya amber glow at upper center
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                CARD_WIDTH * 0.5f,
                CARD_HEIGHT * 0.24f,
                CARD_WIDTH * 0.52f,
                intArrayOf(
                    Color.parseColor("#44F09336"),
                    Color.parseColor("#18E06D2A"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), glowPaint)

        // 3. Double ornamental Temple Gold & Saffron border
        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.parseColor("#C68B2C")
        }
        canvas.drawRoundRect(RectF(42f, 42f, CARD_WIDTH - 42f, CARD_HEIGHT - 42f), 44f, 44f, outerBorder)

        val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#66B5461A")
        }
        canvas.drawRoundRect(RectF(60f, 60f, CARD_WIDTH - 60f, CARD_HEIGHT - 60f), 34f, 34f, innerBorder)

        // 4. Sacred header ("॥ श्रीमद्भगवद्गीता ॥" + Chapter.Verse pill)
        val omPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = displayTypeface
            textSize = 42f
            color = Color.parseColor("#8A4E0C")
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("॥ श्रीमद्भगवद्गीता ॥", CARD_WIDTH / 2f, 162f, omPaint)

        val pillRect = RectF(CARD_WIDTH / 2f - 210f, 194f, CARD_WIDTH / 2f + 210f, 258f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#24B5461A")
        }
        canvas.drawRoundRect(pillRect, 32f, 32f, pillBg)

        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansTypeface
            textSize = 30f
            isFakeBoldText = true
            color = Color.parseColor("#9C3610")
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "अध्याय ${shloka.chapter} • श्लोक ${shloka.verse}",
            CARD_WIDTH / 2f,
            237f,
            pillTextPaint
        )

        // 5. Sanskrit Shloka (centered, prominent)
        val contentWidth = CARD_WIDTH - 190
        val sanskritPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = serifTypeface
            textSize = 50f
            isFakeBoldText = true
            color = Color.parseColor("#7A2608")
        }
        val sanskritLayout = StaticLayout.Builder
            .obtain(shloka.sanskritDevanagari, 0, shloka.sanskritDevanagari.length, sanskritPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(14f, 1.15f)
            .build()

        var cursorY = 330f
        canvas.save()
        canvas.translate(95f, cursorY)
        sanskritLayout.draw(canvas)
        canvas.restore()
        cursorY += sanskritLayout.height + 52f

        // Decorative divider line with central saffron dot
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#99C68B2C")
            strokeWidth = 2.5f
        }
        canvas.drawLine(250f, cursorY, CARD_WIDTH / 2f - 28f, cursorY, linePaint)
        canvas.drawLine(CARD_WIDTH / 2f + 28f, cursorY, CARD_WIDTH - 250f, cursorY, linePaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B5461A") }
        canvas.drawCircle(CARD_WIDTH / 2f, cursorY, 8f, dotPaint)
        cursorY += 54f

        // 6. Crisp Marathi Meaning (trimmed gracefully so card always stays clean & breathable)
        val conciseMeaning = shloka.marathiMeaning.trim().let {
            if (it.length > 260) it.take(257).trimEnd() + "…" else it
        }
        val marathiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansTypeface
            textSize = 36f
            color = Color.parseColor("#3B2418")
        }
        val marathiLayout = StaticLayout.Builder
            .obtain(conciseMeaning, 0, conciseMeaning.length, marathiPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(12f, 1.12f)
            .build()

        canvas.save()
        canvas.translate(95f, cursorY)
        marathiLayout.draw(canvas)
        canvas.restore()
        cursorY += marathiLayout.height + 44f

        // 7. Highlighted Seekh takeaway pill (if space allows)
        val takeaway = shloka.keyTeachings.firstOrNull().orEmpty().ifBlank { shloka.seekhStory.moralLesson }
        if (takeaway.isNotBlank() && cursorY < CARD_HEIGHT - 270f) {
            val shortTakeaway = if (takeaway.length > 130) takeaway.take(127).trimEnd() + "…" else takeaway
            val seekhText = "बोध: $shortTakeaway"
            val seekhPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = sansTypeface
                textSize = 28f
                color = Color.parseColor("#1D564B")
            }
            val seekhLayout = StaticLayout.Builder
                .obtain(seekhText, 0, seekhText.length, seekhPaint, contentWidth - 64)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(8f, 1.1f)
                .build()

            val boxRect = RectF(
                95f,
                cursorY,
                CARD_WIDTH - 95f,
                cursorY + seekhLayout.height + 46f
            )
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F1F6B5C")
            }
            canvas.drawRoundRect(boxRect, 26f, 26f, boxPaint)

            canvas.save()
            canvas.translate(127f, cursorY + 23f)
            seekhLayout.draw(canvas)
            canvas.restore()
        }

        // 8. Footer Seal ("गीता बोध • Gita Bodh")
        val footerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = displayTypeface
            textSize = 36f
            color = Color.parseColor("#B5461A")
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("गीता बोध", CARD_WIDTH / 2f, CARD_HEIGHT - 122f, footerTitle)

        val footerSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansTypeface
            textSize = 24f
            color = Color.parseColor("#6E5445")
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Gita Bodh • दररोज एक श्लोक, मराठी अर्थ व बोधकथा", CARD_WIDTH / 2f, CARD_HEIGHT - 84f, footerSub)

        return bitmap
    }
}
