package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.model.AlbumPhoto
import com.example.model.BirdRarity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ShareableCardRenderer {

    private const val CARD_W = 1080
    private const val CARD_H = 1350

    suspend fun shareBitmapCard(
        context: Context,
        bitmap: Bitmap,
        commonName: String,
        scientificName: String,
        zone: String,
        rarity: BirdRarity,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ) {
        val file = withContext(Dispatchers.Default) {
            val cardBitmap = renderFieldCard(
                photo = bitmap,
                commonName = commonName,
                scientificName = scientificName,
                zone = zone,
                rarity = rarity,
                capturedDate = capturedDate,
                locationLabel = locationLabel,
                cameraDevice = cameraDevice,
                gearNotes = gearNotes
            )
            saveCardToCache(context, cardBitmap)
        }
        launchShareSheet(context, file, commonName, locationLabel)
    }

    suspend fun shareAlbumPhotoCard(context: Context, photo: AlbumPhoto) {
        val decoded = withContext(Dispatchers.Default) {
            decodeBase64(photo.thumbnailBase64) ?: createPlaceholderBitmap()
        }
        shareBitmapCard(
            context = context,
            bitmap = decoded,
            commonName = photo.commonName,
            scientificName = photo.scientificName,
            zone = photo.zone,
            rarity = BirdRarity.fromId(photo.rarity),
            capturedDate = photo.capturedDate.ifBlank { "Registro de campo" },
            locationLabel = photo.locationLabel.ifBlank { "${photo.zone} · ${photo.subzone}" },
            cameraDevice = photo.cameraDevice.ifBlank { "Cámara móvil" },
            gearNotes = photo.gearNotes.ifBlank { "Lente estándar / Mano alzada" }
        )
    }

    private fun renderFieldCard(
        photo: Bitmap,
        commonName: String,
        scientificName: String,
        zone: String,
        rarity: BirdRarity,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ): Bitmap {
        val out = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Warm editorial parchment background
        canvas.drawColor(Color.parseColor("#FBF8F1"))

        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6CFC0")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(
            RectF(20f, 20f, CARD_W - 20f, CARD_H - 20f),
            34f,
            34f,
            outerBorderPaint
        )

        // Photo frame area
        val photoLeft = 48f
        val photoTop = 48f
        val photoRight = CARD_W - 48f
        val photoBottom = 900f
        val photoRect = RectF(photoLeft, photoTop, photoRight, photoBottom)

        val clipPath = android.graphics.Path().apply {
            addRoundRect(photoRect, 26f, 26f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        drawCenterCropBitmap(canvas, photo, photoRect)
        canvas.restore()

        // Rarity + Zone pill overlay at top-left of photo
        val badgeText = "${rarity.labelEs} ${"★".repeat(rarity.stars)}  ·  $zone"
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeBounds = Rect()
        badgeTextPaint.getTextBounds(badgeText, 0, badgeText.length, badgeBounds)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 22, 42, 30)
        }
        val pillW = badgeBounds.width() + 44f
        val pillH = 54f
        val pillRect = RectF(photoLeft + 24f, photoTop + 24f, photoLeft + 24f + pillW, photoTop + 24f + pillH)
        canvas.drawRoundRect(pillRect, 27f, 27f, pillPaint)
        canvas.drawText(
            badgeText,
            pillRect.left + 22f,
            pillRect.top + 37f,
            badgeTextPaint
        )

        // Species Title & Scientific Name
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18281D")
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val clippedTitle = TextUtils.ellipsize(commonName, titlePaint, (CARD_W - 112).toFloat(), TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedTitle, 56f, 976f, titlePaint)

        val sciPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#546458")
            textSize = 31f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        val clippedSci = TextUtils.ellipsize(scientificName, sciPaint, (CARD_W - 112).toFloat(), TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedSci, 56f, 1020f, sciPaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DDD6C7")
            strokeWidth = 3f
        }
        canvas.drawLine(56f, 1046f, CARD_W - 56f, 1046f, dividerPaint)

        // Technical Frame Metadata lines
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B593F")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2D332E")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val rows = listOf(
            "Fecha:" to capturedDate.ifBlank { "Registro de campo" },
            "Lugar:" to locationLabel.ifBlank { zone },
            "Cámara:" to cameraDevice.ifBlank { "Cámara Android" },
            "Equipo:" to gearNotes.ifBlank { "Lente estándar / Mano alzada" }
        )

        var y = 1098f
        rows.forEach { (label, value) ->
            canvas.drawText(label, 56f, y, labelPaint)
            val maxW = (CARD_W - 220).toFloat()
            val clippedVal = TextUtils.ellipsize(value, valPaint, maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(clippedVal, 192f, y, valPaint)
            y += 46f
        }

        // Bottom Brand Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7A8478")
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Aves de Chile · Cuaderno Ornitológico", CARD_W - 56f, CARD_H - 42f, footerPaint)

        return out
    }

    private fun drawCenterCropBitmap(canvas: Canvas, src: Bitmap, dest: RectF) {
        val scale = maxOf(dest.width() / src.width, dest.height() / src.height)
        val scaledW = src.width * scale
        val scaledH = src.height * scale
        val left = dest.left + (dest.width() - scaledW) / 2f
        val top = dest.top + (dest.height() - scaledH) / 2f
        val drawRect = RectF(left, top, left + scaledW, top + scaledH)
        canvas.drawBitmap(src, null, drawRect, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun saveCardToCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        // Keep cache clean
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(15)?.forEach {
            runCatching { it.delete() }
        }
        val outFile = File(dir, "ave_chile_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        return outFile
    }

    private fun launchShareSheet(
        context: Context,
        file: File,
        commonName: String,
        locationLabel: String
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Avistamiento de $commonName en $locationLabel · Registrado con Aves de Chile"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Compartir tarjeta de avistamiento")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun decodeBase64(b64: String): Bitmap? {
        if (b64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun createPlaceholderBitmap(): Bitmap {
        return Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.parseColor("#2A4D3B"))
        }
    }
}
