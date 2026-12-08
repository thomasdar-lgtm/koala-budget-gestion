package com.koala.kbg

import android.content.Context
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** lecture du texte d'une capture, sur le téléphone (ML Kit, sans internet) */
object Ocr {
    /** mots lus et largeur de l'image ; les captures longues sont lues par bandes qui se chevauchent */
    @Suppress("DEPRECATION")
    fun lire(ctx: Context, uri: Uri): Pair<List<Releve.Mot>, Int>? = runCatching {
        val dec = ctx.contentResolver.openInputStream(uri)!!.use { BitmapRegionDecoder.newInstance(it, false) }!!
        val W = dec.width; val H = dec.height
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val bande = (W * 1.6).toInt().coerceAtLeast(800); val recouvre = (W * 0.3).toInt()
        val mots = ArrayList<Releve.Mot>()
        var y = 0
        try {
            while (true) {
                val y1 = minOf(H, y + bande)
                val bm = dec.decodeRegion(Rect(0, y, W, y1), null)
                val res = Tasks.await(client.process(InputImage.fromBitmap(bm, 0)))
                for (b in res.textBlocks) for (l in b.lines) for (e in l.elements) {
                    val r = e.boundingBox ?: continue
                    if (y > 0 && r.top < 6) continue                       // coupé en haut : lu dans la bande d'avant
                    if (y1 < H && r.bottom > (y1 - y) - 6) continue        // coupé en bas : lu dans la suivante
                    mots += Releve.Mot(e.text, r.left, r.top + y, r.right, r.bottom + y)
                }
                bm.recycle()
                if (y1 >= H) break
                y = y1 - recouvre
            }
        } finally { client.close(); dec.recycle() }
        // les mots de la zone de recouvrement sont lus deux fois
        val uniques = ArrayList<Releve.Mot>()
        mots.forEach { m -> if (uniques.none { it.t == m.t && kotlin.math.abs(it.l - m.l) < 12 && kotlin.math.abs(it.tp - m.tp) < 12 }) uniques += m }
        uniques to W
    }.getOrNull()

    /** jour de la capture (pour « Hier ») : date de la photo, sinon le nom du fichier, sinon aujourd'hui */
    fun jourCapture(ctx: Context, uri: Uri, defaut: LocalDate): LocalDate {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.DATE_TAKEN), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) { val v = c.getLong(0); if (v > 0) return Instant.ofEpochMilli(v).atZone(ZoneId.systemDefault()).toLocalDate() }
            }
        }
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) Regex("(20\\d{2})(\\d{2})(\\d{2})").find(c.getString(0) ?: "")?.let { m ->
                    return LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                }
            }
        }
        return defaut
    }
}
