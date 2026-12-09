package com.koala.kbg

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** libellé lisible : « MCDO ST PAUL » → « Mcdo St Paul » */
internal fun joliLibelle(x: String): String = x.split(' ').joinToString(" ") { w ->
    if (w.count { it.isLetter() } > 1 && w.filter { it.isLetter() }.all { it.isUpperCase() }) w.lowercase().replaceFirstChar { it.uppercase() } else w
}

private class Ligne(val lu: Releve.Lu, coche: Boolean, cat: String, val doublon: Boolean) {
    var coche by mutableStateOf(coche); var cat by mutableStateOf(cat)
}

/** import des dépenses CB depuis une capture de l'appli bancaire : lecture, vérification, ajout */
@Composable
internal fun ImportCbSheet(uri0: android.net.Uri?, essai: Pair<List<Releve.Mot>, Int>? = null, jourEssai: LocalDate? = null) {
    val ctx = LocalContext.current
    var uri by remember { mutableStateOf(uri0) }
    var lu by remember { mutableStateOf(essai) }               // mots + largeur
    var etat by remember { mutableStateOf(if (essai != null) "ok" else if (uri0 != null) "lecture" else "choix") }
    var jour by remember { mutableStateOf(jourEssai ?: Db.today) }
    var ouvert by remember { mutableStateOf(-1) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) { uri = u; etat = "lecture" } }

    LaunchedEffect(uri) {
        val u = uri ?: return@LaunchedEffect
        if (essai != null) return@LaunchedEffect
        etat = "lecture"
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Ocr.jourCapture(ctx, u, Db.today) to Ocr.lire(ctx, u) }
        jour = r.first; lu = r.second; etat = if (r.second == null) "erreur" else "ok"
    }
    val lignes = remember(lu, jour) {
        val (mots, w) = lu ?: return@remember emptyList()
        val L = Releve.lire(mots, w, jour)
        val dbl = Releve.doublons(Db.s, L)
        L.mapIndexed { i, x -> Ligne(x, i !in dbl, Releve.categorie(Db.s, x), i in dbl) }
    }

    SheetTitle("Importer une capture CB", "Capture des dépenses carte de ton appli bancaire. Tout est lu sur le téléphone.")
    when (etat) {
        "choix", "erreur" -> {
            if (etat == "erreur") T("Impossible de lire cette image.", 13.sp, K.Re, FontWeight.SemiBold, Modifier.padding(bottom = 10.dp))
            Btn("🖼️ Choisir une capture") { runCatching { pick.launch("image/*") } }
            T("Astuce : depuis ta galerie, partage la capture vers KBG.", 12.sp, K.Tx3, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), align = TextAlign.Center)
            return
        }
        "lecture" -> { T("Lecture de la capture…", 14.sp, K.Tx2, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), align = TextAlign.Center); return }
    }
    if (lignes.isEmpty()) {
        T("Aucune dépense reconnue sur cette image.", 13.5.sp, K.Tx2, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), align = TextAlign.Center)
        Btn("🖼️ Choisir une autre capture") { runCatching { pick.launch("image/*") } }
        return
    }
    // jour de la capture : sert à placer « Hier » / « Aujourd'hui »
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(K.Sf2).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        T("‹", 20.sp, K.Tx2, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { jour = jour.minusDays(1) }.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            T("Capture du " + Logic.fmtD(Logic.ds(jour)), 13.5.sp, K.Tx, FontWeight.SemiBold)
            T("« Hier » = " + Logic.fmtD(Logic.ds(jour.minusDays(1))).take(5), 11.sp, K.Tx3)
        }
        T("›", 20.sp, K.Tx2, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { jour = jour.plusDays(1) }.padding(horizontal = 12.dp))
    }
    val nb = lignes.count { it.coche }; val tot = lignes.filter { it.coche }.sumOf { if (it.lu.sens == DEBIT) it.lu.montant else -it.lu.montant }
    val dbl = lignes.count { it.doublon }
    if (dbl > 0) T("⚠️ $dbl déjà saisie${if (dbl > 1) "s" else ""} (même date, même montant) : décochée${if (dbl > 1) "s" else ""}", 12.sp, K.Ye, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp))
    T("Touche une icône pour changer la catégorie.", 11.5.sp, K.Tx3, modifier = Modifier.padding(bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(horizontal = 10.dp)) {
        var der = ""
        lignes.forEachIndexed { i, l ->
            if (l.lu.date != der) { der = l.lu.date; T(jourCourt(l.lu.date) + "/" + Logic.fmtD(l.lu.date).substring(3, 5), 11.sp, K.Tx3, FontWeight.Bold, Modifier.padding(top = 10.dp, bottom = 2.dp)) }
            Row(Modifier.fillMaxWidth().clickable { l.coche = !l.coche }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(if (l.coche) K.Ac else Color.Transparent).border(1.5.dp, if (l.coche) K.Ac else K.Tx3, CircleShape),
                    contentAlignment = Alignment.Center) { if (l.coche) Text("✓", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable { ouvert = if (ouvert == i) -1 else i }) { IconBox(l.cat, l.lu.sens, 34.dp) }
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    T(joliLibelle(l.lu.libelle), 13.5.sp, if (l.coche) K.Tx else K.Tx3, FontWeight.SemiBold, lines = 2)
                    T(if (l.doublon) "déjà saisie ?" else Cats.court(l.cat), 11.sp, if (l.doublon) K.Ye else K.Tx3, lines = 1)
                }
                T((if (l.lu.sens == CREDIT) "+" else "-") + Logic.fmt(l.lu.montant), 14.sp, if (l.coche) K.Tx else K.Tx3, FontWeight.ExtraBold)
            }
            if (ouvert == i) Box(Modifier.padding(bottom = 8.dp)) { CatGrid(Cats.of(l.lu.sens), l.cat) { l.cat = it; ouvert = -1 } }
            if (i < lignes.size - 1 && lignes[i + 1].lu.date == l.lu.date) Divider()
        }
    }
    Spacer(Modifier.height(14.dp))
    Btn(if (nb == 0) "Rien à ajouter" else "Ajouter $nb opération${if (nb > 1) "s" else ""} · ${Logic.fmt(tot)}", bg = if (nb > 0) K.Ac else K.Sf3) {
        if (nb == 0) return@Btn
        Db.edit { st0 ->
            var st = st0
            lignes.filter { it.coche }.forEach { l ->
                st = st.copy(tx = st.tx + Tx(Logic.nextId(st), l.lu.date, joliLibelle(l.lu.libelle), l.lu.montant, l.cat, l.lu.sens, "manuel",
                    carte = true))   // tout ce qui figure sur la capture CB passe par la carte, remboursements compris
            }
            st
        }
        Nav.close(); Nav.notify("✅ $nb opération${if (nb > 1) "s" else ""} ajoutée${if (nb > 1) "s" else ""}")
    }
}
