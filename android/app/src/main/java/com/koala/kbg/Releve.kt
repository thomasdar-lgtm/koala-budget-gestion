package com.koala.kbg

import java.time.LocalDate

/**
 * Lecture d'une capture d'écran des dépenses CB de l'appli Crédit Agricole.
 * Entrée : les mots lus sur l'image (texte + position), sans dépendance Android, pour être testable.
 * Mise en page attendue : titres de jour à gauche (« Hier », « Samedi 05 décembre 2026 »),
 * puis des cartes : icône | commerçant (1 à 3 lignes) + catégorie banque | montant à droite.
 */
object Releve {
    data class Mot(val t: String, val l: Int, val tp: Int, val r: Int, val b: Int) { val cy get() = (tp + b) / 2; val h get() = b - tp }
    data class Lu(val date: String, val libelle: String, val catBanque: String, val montant: Double, val sens: String)

    private val MOIS = listOf("janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout", "septembre", "octobre", "novembre", "decembre")
    private val JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

    private fun plain(x: String) = java.text.Normalizer.normalize(x.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private class Ligne(val mots: MutableList<Mot>) {
        val cy get() = mots.sumOf { it.cy } / mots.size
        val l get() = mots.minOf { it.l }
        val txt get() = mots.sortedBy { it.l }.map { it.t }.filter { w -> w.any { it.isLetterOrDigit() || it == '*' || it == '&' || it == '-' || it == '+' || it == '€' } }
            .joinToString(" ").trim()
    }

    /** regroupe des mots en lignes visuelles */
    private fun lignes(mots: List<Mot>): List<Ligne> {
        if (mots.isEmpty()) return emptyList()
        val hm = mots.map { it.h }.sorted()[mots.size / 2].coerceAtLeast(4)
        val out = ArrayList<Ligne>()
        mots.sortedBy { it.cy }.forEach { m ->
            val g = out.lastOrNull()?.takeIf { kotlin.math.abs(it.cy - m.cy) < hm * 0.55 }
            if (g != null) g.mots += m else out += Ligne(mutableListOf(m))
        }
        return out
    }

    /** « Hier », « Aujourd'hui », « Samedi 05 décembre 2026 » → date ; sinon null */
    fun dateTitre(txt: String, jour: LocalDate): String? {
        val p = plain(txt).replace(Regex("[^a-z0-9' ]"), " ").trim().replace(Regex("\\s+"), " ")
        if (p == "hier") return Logic.ds(jour.minusDays(1))
        if (p == "aujourd'hui" || p == "aujourdhui" || p == "aujourd hui") return Logic.ds(jour)
        // tolérant aux erreurs de lecture : « Dimanche 06 decernbre 2026 », « 06 décembre »
        // le nom du jour peut être mal lu : on cherche « jour mois » en tête de ligne
        val w = p.split(' ')
        if (w.size > 4) return null
        val i = (0..minOf(1, w.size - 2)).firstOrNull { k -> w[k].toIntOrNull()?.let { it in 1..31 } == true && proche(w[k + 1], MOIS) != null } ?: return null
        val d = w[i].toInt()
        val mo = MOIS.indexOf(proche(w[i + 1], MOIS)!!) + 1
        val reste = w.drop(i + 2)
        if (reste.size > 1) return null
        val an = reste.firstOrNull()?.toIntOrNull()?.takeIf { it in 2000..2100 } ?: (if (mo > jour.monthValue) jour.year - 1 else jour.year)
        return runCatching { Logic.ds(LocalDate.of(an, mo, d)) }.getOrNull()
    }

    /** mot de la liste le plus proche (2 erreurs de lecture au plus) */
    private fun proche(x: String, liste: List<String>): String? {
        if (x.length < 3) return null
        return liste.map { it to dist(x, it) }.filter { it.second <= (if (it.first.length <= 4) 1 else 2) }.minByOrNull { it.second }?.first
    }
    private fun dist(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = t }
        }
        return d[b.length]
    }

    /** « - 36,95 € », « −1 234,50 € », « + 12,00 € » → (montant, sens) */
    fun montant(txt: String): Pair<Double, String>? {
        val t = txt.replace(' ', ' ').replace("€", " ").trim()
        // l'appli bancaire écrit « – 36,95 € » pour une dépense, « 0,79 € » (sans signe) pour une entrée
        val sens = if (t.contains('+') || t.none { it == '-' || it == '–' || it == '—' || it == '−' || it == '_' }) CREDIT else DEBIT
        val m = Regex("(\\d{1,3}(?:[ .]?\\d{3})*)[,.](\\d{2})(?!\\d)").find(t)
        val v = if (m != null) (m.groupValues[1].replace(" ", "").replace(".", "") + "." + m.groupValues[2]).toDoubleOrNull()
        else Regex("\\d{3,7}").find(t.replace(" ", ""))?.value?.let { (it.dropLast(2) + "." + it.takeLast(2)).toDoubleOrNull() }   // virgule perdue
        return v?.takeIf { it > 0 }?.let { it to sens }
    }

    private fun estCategorie(x: String): Boolean {
        val lettres = x.filter { it.isLetter() }
        if (lettres.isEmpty()) return x.trim().startsWith("-")
        if (x.contains('&') || x.contains(',') || x.trim().startsWith("-") || x.contains(" - ") || x.trimEnd().endsWith("-")) return true
        if (plain(x).let { it == "autres" || it.contains("categoriser") }) return true
        val maj = lettres.count { it.isUpperCase() }.toDouble() / lettres.length
        return maj < 0.5 && x.none { it.isDigit() }
    }

    fun lire(mots: List<Mot>, largeur: Int, jourCapture: LocalDate): List<Lu> {
        val W = largeur.toDouble()
        fun estMontantMot(m: Mot) = m.l > W * 0.6 && m.t.any { it.isDigit() || it == '€' || it == '-' || it == '–' || it == '+' }
        val colMontant = mots.filter { estMontantMot(it) }
        val reste = mots.filter { !estMontantMot(it) }

        // titres de jour (alignés tout à gauche) et lignes de texte des cartes
        data class Titre(val cy: Int, val date: String)
        val titres = ArrayList<Titre>(); val texte = ArrayList<Ligne>()
        lignes(reste).forEach { li ->
            val d = if (li.l < W * 0.12) dateTitre(li.txt, jourCapture) else null
            if (d != null) titres += Titre(li.cy, d)
            else {
                val ms = li.mots.filter { it.l >= W * 0.17 }          // l'icône de catégorie, à gauche, est ignorée
                if (ms.isNotEmpty()) texte += Ligne(ms.toMutableList())
            }
        }
        titres.sortBy { it.cy }
        fun section(cy: Int) = titres.indexOfLast { it.cy < cy }

        data class Mt(val cy: Int, val v: Double, val sens: String, val sec: Int)
        val montants = lignes(colMontant).mapNotNull { li -> montant(li.txt)?.let { (v, s) -> Mt(li.cy, v, s, section(li.cy)) } }.filter { it.sec >= 0 }

        // chaque ligne de texte rejoint le montant le plus proche du même jour
        val parMontant = montants.associateWith { ArrayList<Ligne>() }
        texte.forEach { li ->
            val sec = section(li.cy); if (sec < 0) return@forEach
            montants.filter { it.sec == sec }.minByOrNull { kotlin.math.abs(it.cy - li.cy) }?.let { parMontant[it]!! += li }
        }
        return montants.sortedBy { it.cy }.mapNotNull { m ->
            val ls = parMontant[m]!!.sortedBy { it.cy }.map { it.txt }.filter { it.isNotBlank() }
            if (ls.isEmpty()) return@mapNotNull null
            var i = 1
            while (i < ls.size && !estCategorie(ls[i])) i++
            val lib = ls.take(i).joinToString(" ").replace(Regex("\\s+"), " ").trim()
            val cat = ls.drop(i).joinToString(" ").replace(Regex("\\s+"), " ").replace(Regex("\\s*-\\s*$"), "").trim()
            Lu(titres[m.sec].date, lib, cat, Logic.r2(m.v), m.sens)
        }
    }

    /** catégorie KBG : d'abord tes saisies passées pour ce commerçant, puis la catégorie de la banque */
    fun categorie(s: St, lu: Lu): String {
        val p = plain(lu.libelle).replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex("\\s+"), " ")
        val mot1 = p.split(' ').firstOrNull { it.length >= 3 && it != "paypal" && it != "sumup" && it != "carte" }
        val passees = s.tx.filter { it.type != "rec" && it.sens == lu.sens }.sortedByDescending { it.date }
        passees.firstOrNull { plain(it.libelle).replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex("\\s+"), " ") == p }?.let { return Logic.cat(s, it) }
        if (mot1 != null) passees.firstOrNull { plain(it.libelle).contains(mot1) }?.let { return Logic.cat(s, it) }
        if (lu.sens == CREDIT) return Cats.REV_AUTRES
        val c = plain(lu.catBanque)
        return when {
            c.contains("supermarche") || c.contains("epicerie") || c.contains("hypermarche") -> "Alimentation"
            c.contains("restaurant") || c.contains("bar") || c.contains("fast") -> "Restaurants & Sorties"
            c.contains("peage") || c.contains("carburant") || c.contains("transport") || c.contains("parking") || c.contains("auto") -> "Transport & Carburant"
            c.contains("internet") || c.contains("telephon") || c.contains("abonnement") || c.contains("energie") || c.contains("eau") -> "Factures & Abonnements"
            c.contains("vetement") || c.contains("chaussure") || c.contains("beaute") || c.contains("coiffeur") -> "Vêtements & Beauté"
            c.contains("sante") || c.contains("pharmacie") || c.contains("medecin") -> "Santé"
            c.contains("loisir") || c.contains("jeux") || c.contains("jouet") || c.contains("sport") || c.contains("culture") -> "Loisirs & Culture"
            c.contains("enfant") || c.contains("famille") -> "Famille & Enfants"
            else -> Cats.DIVERS
        }
    }

    internal fun cle(x: String) = plain(x).replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.length >= 3 && it != "paypal" }.take(2)

    /**
     * dépenses déjà saisies (une saisie ne couvre qu'une ligne lue) :
     * même montant le même jour, ou même montant et même commerçant à 3 jours près
     * (une capture précédente a pu placer la dépense sur un autre jour)
     */
    fun doublons(s: St, lus: List<Lu>): Set<Int> {
        val pris = HashSet<Long>(); val out = HashSet<Int>()
        fun ecart(a: String, b: String) = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(a), LocalDate.parse(b)))
        val ordre = lus.indices.sortedBy { i -> if (s.tx.any { it.date == lus[i].date && kotlin.math.abs(it.montant - lus[i].montant) < 0.005 }) 0 else 1 }
        ordre.forEach { i ->
            val lu = lus[i]; val k = cle(lu.libelle)
            val cands = s.tx.filter { it.id !in pris && it.sens == lu.sens && kotlin.math.abs(it.montant - lu.montant) < 0.005 && runCatching { ecart(it.date, lu.date) <= 3 }.getOrDefault(false) }
            val t = cands.firstOrNull { it.date == lu.date } ?: cands.filter { c -> k.isNotEmpty() && cle(c.libelle).any { it in k } }.minByOrNull { ecart(it.date, lu.date) }
            if (t != null) { pris += t.id; out += i }
        }
        return out
    }
}
