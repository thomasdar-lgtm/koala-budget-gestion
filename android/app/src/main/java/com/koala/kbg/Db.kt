package com.koala.kbg

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

/** L'état de l'appli, enregistré sur le téléphone (fichier + une copie par jour, 30 jours). */
object Db {
    private lateinit var store: Store
    private lateinit var app: Context
    private val io = Executors.newSingleThreadExecutor()

    private var etat by mutableStateOf(St())
    var s: St
        get() = etat
        private set(v) { Cats.perso = v.cats; etat = v }
    var today by mutableStateOf(LocalDate.now())
        private set

    fun init(ctx: Context) {
        if (::store.isInitialized) return
        app = ctx.applicationContext
        store = Store(File(app.filesDir, "v2"))
        s = runCatching { Json.parse(store.load()) }.getOrNull() ?: St()
        tick()
        // 2.41 : une seule fois, on défait le cochage automatique fait par les anciennes versions ce mois-ci
        if (pref("decoche_241") == null) {
            val ym = Logic.ym(today)
            val n = Logic.done(s, ym).size
            if (n > 0) { edit { Logic.decocherMois(it, ym) }; Nav.notify("Récurrentes du mois décochées : coche celles déjà passées sur ton compte") }
            setPref("decoche_241", "1")
        }
        val garde = s.tx.mapNotNull { it.just }.toSet()
        io.execute { runCatching { menageJust(garde) } }
    }

    /** réglages propres au téléphone (pas dans les données) */
    fun pref(k: String): String? = if (::app.isInitialized) app.getSharedPreferences("kbg_prefs", Context.MODE_PRIVATE).getString(k, null) else null
    fun setPref(k: String, v: String) { if (::app.isInitialized) app.getSharedPreferences("kbg_prefs", Context.MODE_PRIVATE).edit().putString(k, v).apply() }

    /** captures d'écran (tests) : état fixé, sans fichier */
    fun preview(st: St, day: LocalDate) { s = st; today = day }

    /** à l'ouverture et au retour dans l'appli : nouveau jour, récurrentes passées cochées, copie du jour */
    fun tick() {
        today = LocalDate.now()
        s = Logic.nouveauJour(s, today)   // les récurrentes se cochent à la main
        persist()
    }

    /** modification faite par l'utilisateur */
    fun edit(f: (St) -> St) {
        s = f(s).copy(updatedAt = System.currentTimeMillis())
        persist()
    }

    private fun persist() {
        val j = Json.write(s)
        io.execute { runCatching { store.save(j) } }
    }

    // ── bulletins de paie (PDF dans le stockage privé de l'appli) ──
    private fun paieDir() = File(app.filesDir, "v2/paie").apply { mkdirs() }
    fun paieFile(ym: String): File = File(paieDir(), "$ym.pdf")
    private fun staged() = File(app.cacheDir, "paie_tmp.pdf")
    fun paieOk(ym: String) = ::app.isInitialized && paieFile(ym).exists()

    /** copie le PDF choisi dans un fichier temporaire ; false si ce n'est pas un PDF */
    fun stagePdf(uri: Uri): Boolean = runCatching {
        val b = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        if (b.size < 5 || String(b, 0, 5, Charsets.ISO_8859_1) != "%PDF-") return false
        staged().writeBytes(b)
        Logic.lireBulletin(nomDe(uri), b).let { stagedYm = it.first; stagedNet = it.second }
        true
    }.getOrDefault(false)
    /** mois reconnu pour le PDF en attente (null si non reconnu) */
    var stagedYm: String? = null
        private set
    var stagedNet: Double? = null
        private set

    private fun nomDe(uri: Uri): String = runCatching {
        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: (uri.lastPathSegment ?: "")

    /** plusieurs bulletins d'un coup : chaque PDF est mis de côté avec le mois reconnu */
    data class Lot(val file: File, val nom: String, val ym: String?, val net: Double? = null)
    fun stageMany(uris: List<Uri>): Pair<List<Lot>, Int> {
        val dir = File(app.cacheDir, "paie_lot").apply { deleteRecursively(); mkdirs() }
        var refus = 0
        val lots = uris.mapIndexedNotNull { i, u ->
            runCatching {
                val b = app.contentResolver.openInputStream(u)!!.use { it.readBytes() }
                if (b.size < 5 || String(b, 0, 5, Charsets.ISO_8859_1) != "%PDF-") null
                else { val f = File(dir, "$i.pdf").apply { writeBytes(b) }; val n = nomDe(u); val (ym, net) = Logic.lireBulletin(n, b); Lot(f, n, ym, net) }
            }.getOrNull().also { if (it == null) refus++ }
        }
        return lots to refus
    }

    /** range les bulletins du lot (mois choisis) ; renvoie le nombre rangé */
    fun saveLot(items: List<Triple<File, String, Double?>>): Int {
        var n = 0; var st = s
        items.forEach { (f, ym, net) ->
            val dst = paieFile(ym)
            if (f.exists() && (f.renameTo(dst) || runCatching { f.copyTo(dst, true); f.delete() }.isSuccess)) { st = Logic.setPaie(st, Paie(ym, net)); n++ }
        }
        edit { st }
        return n
    }
    fun hasStaged() = ::app.isInitialized && staged().exists()
    fun dropStaged() { if (::app.isInitialized) staged().delete() }

    /** enregistre un bulletin : nouveau fichier (si choisi) et/ou changement de mois */
    fun savePaie(ym: String, net: Double?, old: String?): Boolean {
        val st = staged()
        if (st.exists()) { if (!st.renameTo(paieFile(ym))) { st.copyTo(paieFile(ym), true); st.delete() } }
        else if (old != null && old != ym && paieFile(old).exists()) paieFile(old).renameTo(paieFile(ym))
        if (old != null && old != ym) paieFile(old).delete()
        if (!paieFile(ym).exists()) return false
        edit { Logic.setPaie(it, Paie(ym, net), old) }
        return true
    }

    /** bulletins rangés sans net : net lu dans leur PDF (à lancer hors du fil principal) */
    fun netsManquants(): List<Paie> = s.paie.filter { it.net == null && paieOk(it.ym) }.mapNotNull { p ->
        runCatching { Logic.netDepuisTexte(Logic.pdfText(paieFile(p.ym).readBytes())) }.getOrNull()?.let { p.copy(net = it) }
    }
    fun appliquerNets(l: List<Paie>) { if (l.isNotEmpty()) edit { st -> l.fold(st) { a, p -> if (a.paie.any { it.ym == p.ym && it.net == null }) Logic.setPaie(a, p) else a } } }

    fun delPaie(ym: String) { paieFile(ym).delete(); edit { Logic.delPaie(it, ym) } }

    fun openPaie(ctx: Context, ym: String): Boolean = runCatching {
        val f = paieFile(ym); if (!f.exists()) return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    }.getOrDefault(false)

    fun sharePaie(ctx: Context, ym: String): Boolean = runCatching {
        val f = paieFile(ym); if (!f.exists()) return false
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = "bulletin-paie-$ym.pdf"
        val g = f.copyTo(File(dir, name), true)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", g)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Bulletin de paie " + Logic.fmtM(ym)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        ctx.startActivity(Intent.createChooser(send, "Partager le bulletin"))
        true
    }.getOrDefault(false)

    // ── justificatifs (photo / PDF d'une dépense, sur le téléphone seulement) ──
    private fun justDir() = File(app.filesDir, "v2/just").apply { mkdirs() }
    private fun tmpDir() = File(app.cacheDir, "just_tmp").apply { mkdirs() }
    private fun camFile() = File(tmpDir(), "camera.jpg")
    /** fichier d'un justificatif : rangé (v2/just) ou en attente (cache) */
    fun justFile(n: String): File = File(justDir(), n).takeIf { it.exists() } ?: File(tmpDir(), n)
    fun isPdf(n: String) = n.endsWith(".pdf")

    /** adresse où l'appareil photo enregistre la photo */
    fun camUri(ctx: Context): Uri { camFile().delete(); return FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", camFile()) }
    fun stageCam(): String? = runCatching { val f = camFile(); if (!f.exists() || f.length() == 0L) null else image(f.readBytes(), f).also { f.delete() } }.getOrNull()

    /** photo de la galerie ou PDF : mis de côté jusqu'à l'enregistrement de l'opération */
    fun stageJust(uri: Uri): String? = runCatching {
        val b = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        if (b.size >= 5 && String(b, 0, 5, Charsets.ISO_8859_1) == "%PDF-") {
            val n = "t${System.currentTimeMillis()}.pdf"; File(tmpDir(), n).writeBytes(b); n
        } else image(b, null)
    }.getOrNull()

    /** image réduite (2400 px max), remise à l'endroit, en JPEG */
    private fun image(b: ByteArray, src: File?): String? {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0) return null
        var k = 1; while (maxOf(o.outWidth, o.outHeight) / (k * 2) >= 2400) k *= 2
        var bm = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = k }) ?: return null
        val rot = runCatching {
            val ex = if (src != null) android.media.ExifInterface(src.path) else android.media.ExifInterface(java.io.ByteArrayInputStream(b))
            when (ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f; android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        }.getOrDefault(0f)
        if (rot != 0f) bm = android.graphics.Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, android.graphics.Matrix().apply { postRotate(rot) }, true)
        val n = "t${System.currentTimeMillis()}.jpg"
        File(tmpDir(), n).outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
        return n
    }

    /** range le justificatif en attente pour l'opération ; renvoie son nom */
    fun keepJust(tmp: String, txId: Long): String? {
        val f = File(tmpDir(), tmp); if (!f.exists()) return null
        val n = "${txId}_${System.currentTimeMillis()}." + tmp.substringAfterLast('.')
        val d = File(justDir(), n)
        return if (f.renameTo(d) || runCatching { f.copyTo(d, true); f.delete() }.isSuccess) n else null
    }

    fun openJust(ctx: Context, n: String): Boolean = runCatching {
        val f = justFile(n); if (!f.exists()) return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (isPdf(n)) "application/pdf" else "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    }.getOrDefault(false)

    /** justificatifs plus utilisés : supprimés après 30 jours s'ils ne sont dans aucune sauvegarde */
    private fun menageJust(garde: Set<String>) {
        File(app.cacheDir, "just_tmp").listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val orphelins = justDir().listFiles()?.filter { it.name !in garde && System.currentTimeMillis() - it.lastModified() > 30 * 86_400_000L } ?: return
        if (orphelins.isEmpty()) return
        val textes = store.infos().mapNotNull { runCatching { store.read(it.name) }.getOrNull() }
        orphelins.forEach { f -> if (textes.none { it.contains(f.name) }) f.delete() }
    }

    // ── import / sauvegardes / partage ──────────────────────
    fun importFrom(uri: Uri): Boolean {
        val txt = runCatching { app.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: return false
        val n = runCatching { Json.parse(txt) }.getOrNull() ?: return false
        val cur = Json.write(s)
        io.execute { runCatching { store.safetyCopy(cur, "avant-import") } }
        edit { n }
        tick()
        return true
    }

    fun backups(): List<Store.Info> = runCatching { store.infos() }.getOrDefault(emptyList())

    fun restore(name: String): Boolean {
        val n = runCatching { Json.parse(store.read(name)) }.getOrNull() ?: return false
        val cur = Json.write(s)
        io.execute { runCatching { store.safetyCopy(cur, "avant-restauration") } }
        edit { n }
        tick()
        return true
    }

    /** export CSV (Excel) d'un mois ou d'une année */
    fun shareCsv(ctx: Context, mois: List<String>, nom: String): Boolean = runCatching {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, nom).apply { writeText(Logic.csv(s, mois)) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, nom).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(nom, uri)
        ctx.startActivity(Intent.createChooser(send, "Exporter"))
        true
    }.getOrDefault(false)

    fun shareCopy(ctx: Context) = share(ctx, "kbg-copie-${today}.json", Json.write(s), "Partager une copie de KBG")

    fun shareBackup(ctx: Context, name: String) {
        val f = store.file(name) ?: return
        share(ctx, name, f.readText(), "Partager cette sauvegarde")
    }

    private fun share(ctx: Context, name: String, text: String, titre: String) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        ctx.startActivity(Intent.createChooser(send, titre))
    }
}
