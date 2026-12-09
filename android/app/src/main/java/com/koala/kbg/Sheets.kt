package com.koala.kbg

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetHost() {
    val sh = Nav.sheet ?: return
    // fenêtre fixe plein écran (rien ne bouge au défilement) ; ✕ ou retour pour fermer
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { Nav.close() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        // bas : barre de navigation Android, ou clavier s'il est ouvert (le plus grand des deux)
        Column(Modifier.fillMaxSize().background(K.Sf).statusBarsPadding()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.ime.union(androidx.compose.foundation.layout.WindowInsets(bottom = Nav.navBas)))) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 4.dp), horizontalArrangement = Arrangement.End) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(K.Sf2).clickable { Nav.close() }, contentAlignment = Alignment.Center) {
                    T("✕", 16.sp, K.Tx2)
                }
            }
            key(sh) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
                    SheetBody(sh)
                }
            }
        }
    }
}

@Composable
private fun SheetBody(sh: Sheet) {
    when (sh) {
        Sheet.Menu -> MenuSheet()
        Sheet.Solde -> SoldeSheet()
        Sheet.Depart -> DepartSheet()
        Sheet.Budgets -> BudgetsSheet()
        Sheet.Backups -> BackupsSheet()
        is Sheet.AddTx -> TxFormSheet(null, sh.sens)
        is Sheet.EditTx -> TxFormSheet(sh.id)
        is Sheet.RecEdit -> RecEditSheet(sh.id)
        is Sheet.RecMonth -> RecMonthSheet(sh.rid, sh.ym)
        is Sheet.CreditDetail -> CreditDetailSheet(sh.id)
        is Sheet.CreditEdit -> CreditEditSheet(sh.id)
        is Sheet.Pioche -> TirageSheet(sh.credId)
        is Sheet.Remb -> RembSheet(sh.credId)
        is Sheet.PaieEdit -> PaieEditSheet(sh.ym)
        Sheet.PaieLot -> PaieLotSheet()
        Sheet.CatList -> CatsSheet()
        Sheet.Abos -> AbosSheet()
        Sheet.Carte -> CarteSheet()
        is Sheet.ImportCB -> ImportCbSheet(sh.uri)
        Sheet.Export -> ExportSheet()
        is Sheet.CatEdit -> CatEditSheet(sh.nom, sh.sens)
        is Sheet.EpDetail -> EpDetailSheet(sh.id)
        is Sheet.EpEdit -> EpEditSheet(sh.id)
        is Sheet.EpMouv -> EpMouvSheet(sh.id, sh.sens)
    }
}

// ═══ MENU ══════════════════════════════════════════════════
@Composable
internal fun MenuSheet() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var majS by remember { mutableStateOf("v" + BuildConfig.VERSION_NAME) }
    var lockOn by remember { mutableStateOf(Lock.enabled(ctx)) }
    val dispo = remember { Lock.available(ctx) }
    T("KBG", 20.sp, K.Tx, FontWeight.ExtraBold, Modifier.padding(bottom = 2.dp))
    MenuSec("Banque")
    MenuGroup {
        MenuRow("Pointer avec la banque") { Nav.open(Sheet.Solde) }
        MenuRow("Début du suivi", Db.s.depart?.let { Logic.fmtM(it) } ?: "non défini") { Nav.open(Sheet.Depart) }
        MenuRow("Importer une capture CB") { Nav.open(Sheet.ImportCB(null)) }
        MenuRow("Abonnements & prélèvements") { Nav.open(Sheet.Abos) }
        MenuRow("Catégories", Db.s.cats.size.let { if (it == 0) "" else "+$it" }) { Nav.open(Sheet.CatList) }
        MenuRow("Bulletins de paie", Db.s.paie.size.let { if (it == 0) "" else "$it" }) { Nav.close(); Nav.page = "paie" }
    }
    MenuSec("Données")
    MenuGroup {
        MenuRow("Sauvegardes", "30 jours") { Nav.open(Sheet.Backups) }
        MenuRow("Exporter pour Excel", ".csv") { Nav.open(Sheet.Export) }
        MenuRow("Partager une copie") { runCatching { Db.shareCopy(ctx) }.onFailure { Nav.notify("Partage impossible", true) } }
        MenuRow("Importer", ".json") { Nav.close(); Nav.importReq++ }
    }
    MenuSec("Application")
    MenuGroup {
        MenuRow("Verrouillage par empreinte", if (!dispo) "indisponible" else if (lockOn) "activé ✓" else "désactivé") {
            if (!dispo) { Nav.notify("Aucune empreinte ni code configuré sur ce téléphone", true); return@MenuRow }
            lockOn = !lockOn; Lock.setEnabled(ctx, lockOn)
            if (android.os.Build.VERSION.SDK_INT >= 33) (ctx as? android.app.Activity)?.setRecentsScreenshotEnabled(!lockOn)
            Nav.notify(if (lockOn) "🔒 Verrouillage activé" else "Verrouillage désactivé")
        }
        MenuRow("Rechercher une mise à jour", majS) {
            majS = "recherche…"
            scope.launch {
                val r = runCatching { Updater.check() }
                r.onSuccess { info ->
                    if (info != null) { Upd.info = info; Upd.hidden = false; majS = "v${info.version} disponible"; Nav.close() }
                    else majS = "à jour (v${BuildConfig.VERSION_NAME}) ✓"
                }.onFailure { majS = "hors ligne, réessaie" }
            }
        }
    }
}

/** groupe de lignes de menu dans un seul bloc, séparées par un filet */
@Composable
private fun MenuGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(K.Sf2), content = content)
}

@Composable
private fun MenuRow(title: String, sub: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        T(title, 14.sp, K.Tx, FontWeight.SemiBold, Modifier.weight(1f))
        if (sub.isNotEmpty()) T(sub, 12.sp, K.Tx3)
        T("  ›", 15.sp, K.Tx3)
    }
}

// ═══ SOLDE BANCAIRE ════════════════════════════════════════
@Composable
internal fun SoldeSheet() {
    val s = Db.s; val a = s.solde
    var amt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Logic.ds(Db.today)) }
    SheetTitle(if (a != null) "Pointer avec la banque" else "Solde bancaire",
        "Le solde affiché par ta banque. KBG part de ce montant et ajoute ensuite les opérations datées après ce jour.")
    Field(amt, { amt = it }, "Solde affiché par la banque (€)", number = true, placeholder = "ex : 1250,40 (− si à découvert)")
    DateField("Solde au soir du", date) { date = it }
    val k = Logic.soldeAt(s, date)
    if (k != null) {
        val en = Logic.encours(s, date)
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("La banque devrait afficher ${Logic.fmtS(k)} au ${Logic.fmtD(date).take(5)}" +
                (if (en > 0.004) " (dont ${Logic.fmt(en)} de carte pas encore prélevés)" else "") + ".", 12.5.sp, K.Tx2, align = TextAlign.Center)
            num(amt)?.let { v ->
                val e = Logic.r2(v - k)
                if (kotlin.math.abs(e) < 0.01) T("✅ Pile : aucun écart", 13.sp, K.Gr, FontWeight.Bold)
                else {
                    T("Écart : " + (if (e > 0) "+" else "-") + Logic.fmt(e), 13.sp, K.Ye, FontWeight.Bold)
                    T((if (e < 0) "Une dépense manque dans KBG, ou une entrée est en trop." else "Une entrée manque dans KBG, ou une dépense est en trop.") +
                        " Enregistrer recale KBG sur la banque.", 12.sp, K.Tx3, align = TextAlign.Center)
                }
            }
        }
    }
    Btn("💾 Enregistrer") {
        val v = num(amt)
        if (v == null || date.length != 10) { Nav.notify("Montant et date requis", true); return@Btn }
        Db.edit { it.copy(solde = Solde(Logic.r2(v), date)) }
        Nav.close(); Nav.notify("✅ Solde bancaire enregistré")
    }
    if (a != null) T("Référence actuelle : ${Logic.fmtS(a.montant)} au ${Logic.fmtD(a.date)}", 11.sp, K.Tx3,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp), align = TextAlign.Center)
}

// ═══ BUDGETS ═══════════════════════════════════════════════
@Composable
internal fun BudgetsSheet() {
    val vals = remember { Cats.DEP.associateWith { mutableStateOf(numStr(Db.s.bud[it])) } }
    SheetTitle("Budgets mensuels", "Plafond par mois. Laisse vide pour ne pas suivre une catégorie.")
    Cats.DEP.forEach { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            CatIcon(c, 14.sp); Spacer(Modifier.width(8.dp))
            T(c, 13.sp, K.Tx, modifier = Modifier.weight(1f), lines = 1)
            val st = vals.getValue(c)
            Field(st.value, { st.value = it }, "€", Modifier.width(110.dp), number = true)
        }
    }
    Btn("💾 Enregistrer") {
        val b = LinkedHashMap<String, Double>()
        Cats.DEP.forEach { c -> num(vals.getValue(c).value)?.let { if (it > 0) b[c] = Logic.r2(it) } }
        Db.edit { it.copy(bud = b) }
        Nav.close(); Nav.notify("✅ Budgets enregistrés")
    }
}

// ═══ SAUVEGARDES ═══════════════════════════════════════════
@Composable
internal fun BackupsSheet() {
    val ctx = LocalContext.current
    val list = remember { Db.backups() }
    SheetTitle("Sauvegardes", "Une copie par jour sur ce téléphone, gardée 30 jours. « Partager » l'envoie ailleurs (Drive, Gmail…).")
    if (list.isEmpty()) T("Aucune sauvegarde pour l'instant", 12.5.sp, K.Tx3, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), align = TextAlign.Center)
    list.forEachIndexed { i, b ->
        if (i > 0) Divider()
        val (t, sub) = bkLabel(b)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(t, 13.5.sp, K.Tx, FontWeight.Bold); T(sub, 11.sp, K.Tx3) }
            SmallBtn("Partager") { runCatching { Db.shareBackup(ctx, b.name) } }
            Spacer(Modifier.width(8.dp))
            SmallBtn("Restaurer", K.Ac, androidx.compose.ui.graphics.Color.White) {
                Nav.confirm("Restaurer ?", "« $t » remplacera les données actuelles. Une copie de sécurité de l'état actuel est faite avant.", "Restaurer") {
                    if (Db.restore(b.name)) { Nav.close(); Nav.go("home"); Nav.notify("Données restaurées ✓") } else Nav.notify("Sauvegarde illisible", true)
                }
            }
        }
    }
}

private fun bkLabel(b: Store.Info): Pair<String, String> {
    val m = Regex("^kbg-(\\d{4})-(\\d{2})-(\\d{2})").find(b.name)
    val jour = m?.let { "${it.groupValues[3]}/${it.groupValues[2]}/${it.groupValues[1]}" } ?: ""
    val h = SimpleDateFormat("HH'h'mm", Locale.FRANCE).format(Date(b.time))
    return if (b.daily) "Copie du $jour" to "dernière modif. à $h"
    else "Copie de sécurité" to "$jour à $h" + when {
        "avant-import" in b.name -> " · avant import"
        "avant-restauration" in b.name -> " · avant restauration"
        else -> ""
    }
}

// ═══ CRÉDITS ═══════════════════════════════════════════════
@Composable
internal fun CreditDetailSheet(id: String) {
    val c = Db.s.cred.find { it.id == id } ?: run { Nav.close(); return }
    val e = Logic.crEtat(c, Db.today)
    if (c.renouv) { RevDetail(c, e); return }
    if (c.perso) { PersoDetail(c, e); return }
    SheetTitle(c.nom)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            KV("Emprunté", Logic.fmt(c.montant)); KV("Mensualité", Logic.fmt(e.m)); KV("Capital restant", Logic.fmt(e.cap))
            KV("Intérêts payés", Logic.fmt(e.itPaid)); KV("Coût total", Logic.fmt(e.itTot))
        }
        Column(Modifier.weight(1f)) {
            KV("Taux", c.taux.toString().removeSuffix(".0").replace('.', ',') + " %"); KV("Échéances", "${e.nPaid} / ${e.rows.size}")
            KV("Fin", Logic.fmtM(e.fin)); KV("Intérêts restants", Logic.fmt(e.itRest)); KV("Remboursé", Logic.fmt(e.totPay))
        }
    }
    e.prochaine?.let { p ->
        T("Prochaine échéance : ${Logic.fmt(p.pay)} le ${Logic.fmtD(p.date)} (dont ${Logic.fmt(p.it)} d'intérêts)", 12.sp, K.Tx2, modifier = Modifier.padding(vertical = 10.dp))
    }
    // échéancier résumé par année
    val yNow = Db.today.year.toString()
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        listOf("Année", "Éch.", "Capital", "Intérêts", "Reste fin").forEachIndexed { i, h ->
            T(h, 11.sp, K.Tx3, FontWeight.Bold, Modifier.weight(if (i < 2) 0.7f else 1.2f), if (i == 0) TextAlign.Start else TextAlign.End)
        }
    }
    Divider()
    e.rows.groupBy { it.ym.take(4) }.forEach { (y, rs) ->
        val col = if (y == yNow) K.Ac else K.Tx
        val w = if (y == yNow) FontWeight.Bold else FontWeight.Normal
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            T(y, 11.5.sp, col, w, Modifier.weight(0.7f))
            T(rs.size.toString(), 11.5.sp, col, w, Modifier.weight(0.7f), TextAlign.End)
            T(Logic.fmt(rs.sumOf { it.cap }), 11.5.sp, col, w, Modifier.weight(1.2f), TextAlign.End)
            T(Logic.fmt(rs.sumOf { it.it }), 11.5.sp, col, w, Modifier.weight(1.2f), TextAlign.End)
            T(Logic.fmt(rs.last().bal), 11.5.sp, col, w, Modifier.weight(1.2f), TextAlign.End)
        }
        Divider()
    }
    Spacer(Modifier.height(14.dp))
    Btn("✏️ Modifier") { Nav.open(Sheet.CreditEdit(c.id)) }
    BtnDanger("🗑️ Supprimer") {
        Nav.confirm("Supprimer « ${c.nom} » ?", "Sa mensualité est retirée des récurrentes ; les opérations déjà passées restent.", "Supprimer") {
            Db.edit { Logic.delCredit(it, c.id) }
            Nav.close(); Nav.notify("Crédit supprimé")
        }
    }
}

@Composable
internal fun CreditEditSheet(id: String?) {
    val c = id?.let { i -> Db.s.cred.find { it.id == i } }
    var type by remember { mutableStateOf(c?.type ?: "amort") }
    if (c == null) { SheetTitle("Nouveau crédit"); Seg(listOf("amort" to "Prêt", "renouv" to "Renouvelable", "perso" to "Personne"), type) { type = it }; Spacer(Modifier.height(6.dp)) }
    if (type == "renouv") { RevEdit(c); return }
    if (type == "perso") { PersoEdit(c); return }
    var nom by remember { mutableStateOf(c?.nom ?: "") }
    var mt by remember { mutableStateOf(numStr(c?.montant)) }
    var taux by remember { mutableStateOf(numStr(c?.taux)) }
    var dur by remember { mutableStateOf(if (c != null && c.mensu <= 0) c.duree.toString() else "") }
    var d1 by remember { mutableStateOf(c?.let { Logic.dayOf(it.debut, it.jour) } ?: "") }
    var mens by remember { mutableStateOf(if (c != null && c.mensu > 0) numStr(c.mensu) else "") }
    fun form(): Pair<Cred?, String?> {
        val m = num(mt); val d = dur.toIntOrNull() ?: 0; val ms = num(mens) ?: 0.0
        if (m == null || m <= 0) return null to "Montant emprunté requis"
        if (d1.length != 10) return null to "Date de 1re échéance requise"
        if (d <= 0 && ms <= 0) return null to "Durée ou mensualité requise"
        return Cred(c?.id ?: "c${System.currentTimeMillis()}", nom.trim().ifEmpty { "Crédit" }, Logic.r2(m), num(taux) ?: 0.0,
            d, if (d > 0) 0.0 else Logic.r2(ms), d1.take(7), d1.substring(8, 10).toInt(), c?.recId) to null
    }
    if (c != null) SheetTitle("Modifier le crédit")
    Field(nom, { nom = it }, "Nom", placeholder = "ex : Crédit Dispo CA")
    Field(mt, { mt = it }, "Montant emprunté (€)", number = true, placeholder = "ex : 10000")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(taux, { taux = it }, "Taux annuel (%)", Modifier.weight(1f), number = true, placeholder = "ex : 6")
        Field(dur, { dur = it }, "Durée (mois)", Modifier.weight(1f), number = true, placeholder = "ex : 60")
    }
    DateField("Date de la 1re échéance", d1) { d1 = it }
    Field(mens, { mens = it }, "Mensualité de la banque (facultatif)", number = true, placeholder = "ex : 193")
    T("Sans durée, KBG calcule la fin à partir de cette mensualité. Elle est ajoutée seule à tes récurrentes, jusqu'à la dernière échéance.",
        11.sp, K.Tx3, modifier = Modifier.padding(bottom = 12.dp))
    val (f, _) = form()
    if (f != null) {
        val p = Logic.crPlan(f)
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            if (p.err != null) T(p.err, 12.5.sp, K.Re, align = TextAlign.Center)
            else T("${Logic.fmt(p.m)} / mois · ${p.rows.size} mois · fin ${Logic.fmtM(p.rows.last().ym)}\nIntérêts au total : ${Logic.fmt(p.rows.sumOf { it.it })}",
                12.5.sp, K.Tx, align = TextAlign.Center)
        }
    }
    Btn(if (c != null) "💾 Enregistrer" else "💾 Ajouter") {
        val (cr, err) = form()
        if (cr == null) { Nav.notify(err ?: "Erreur", true); return@Btn }
        val p = Logic.crPlan(cr); if (p.err != null) { Nav.notify(p.err, true); return@Btn }
        Db.edit { Logic.saveCredit(it, cr, System.currentTimeMillis()) }
        Db.tick()
        Nav.open(Sheet.CreditDetail(cr.id)); Nav.notify(if (c != null) "Crédit modifié" else "✅ Crédit ajouté")
    }
}


// ═══ CRÉDIT RENOUVELABLE ═══════════════════════════════════
@Composable
private fun RevDetail(c: Cred, e: Logic.Etat) {
    val dispo = maxOf(0.0, c.plafond - e.cap)
    SheetTitle(c.nom)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            KV("Plafond", Logic.fmt(c.plafond)); KV("Utilisé", Logic.fmt(e.cap)); KV("Disponible", Logic.fmt(dispo))
        }
        Column(Modifier.weight(1f)) {
            KV("Mensualité", Logic.fmt(e.m)); KV("Taux", c.taux.toString().removeSuffix(".0").replace('.', ',') + " %")
            KV("Intérêts payés", Logic.fmt(e.itPaid))
        }
    }
    if (e.nRest > 0) T("Sans nouveau tirage : remboursé en ${Logic.fmtM(e.fin)}, encore ${Logic.fmt(e.itRest)} d'intérêts.", 12.sp, K.Tx2, modifier = Modifier.padding(vertical = 10.dp))
    else Spacer(Modifier.height(10.dp))
    Btn("💶 Piocher", bg = if (dispo > 0.004) K.Ac else K.Sf3) { if (dispo > 0.004) Nav.open(Sheet.Pioche(c.id)) else Nav.notify("Plafond atteint", true) }
    if (c.tirages.isNotEmpty()) {
        Sec("Tirages", Modifier.padding(top = 14.dp))
        c.tirages.sortedByDescending { it.date }.forEach { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T(Logic.fmtD(t.date), 13.sp, K.Tx2, modifier = Modifier.weight(1f))
                T("+" + Logic.fmt(t.montant), 13.sp, K.Tx, FontWeight.Bold)
                T("  ✕", 14.sp, K.Tx3, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                    Nav.confirm("Annuler ce tirage ?", "${Logic.fmt(t.montant)} du ${Logic.fmtD(t.date)} : l'entrée correspondante est aussi retirée des opérations.", "Annuler le tirage") {
                        Db.edit { Logic.delTirage(it, c.id, t, System.currentTimeMillis()) }; Db.tick()
                    }
                }.padding(4.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        T("Modifier", 13.sp, K.Tx2, FontWeight.SemiBold, Modifier.clip(RoundedCornerShape(8.dp)).clickable { Nav.open(Sheet.CreditEdit(c.id)) }.padding(8.dp))
        T("Supprimer", 13.sp, K.Re, FontWeight.SemiBold, Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            Nav.confirm("Supprimer « ${c.nom} » ?", "Sa mensualité est retirée des récurrentes ; les opérations déjà passées restent.", "Supprimer") {
                Db.edit { Logic.delCredit(it, c.id) }; Nav.close()
            }
        }.padding(8.dp))
    }
}

@Composable
private fun RevEdit(c: Cred?) {
    var nom by remember { mutableStateOf(c?.nom ?: "") }
    var plaf by remember { mutableStateOf(numStr(c?.plafond)) }
    var du by remember { mutableStateOf(numStr(c?.montant)) }
    var taux by remember { mutableStateOf(numStr(c?.taux)) }
    var mens by remember { mutableStateOf(numStr(c?.let { Logic.mensuActuelle(it) })) }
    var d1 by remember { mutableStateOf(c?.let { Logic.dayOf(it.debut, it.jour) } ?: "") }
    fun form(): Cred? {
        val p = num(plaf) ?: return null; val m = num(mens) ?: return null
        if (p <= 0 || m <= 0 || d1.length != 10) return null
        val base = Cred(c?.id ?: "c${System.currentTimeMillis()}", nom.trim().ifEmpty { "Crédit renouvelable" }, Logic.r2(num(du) ?: 0.0), num(taux) ?: 0.0,
            0, Logic.r2(m), d1.take(7), d1.substring(8, 10).toInt(), c?.recId, "renouv", Logic.r2(p), c?.tirages ?: emptyList(), c?.mensuHist ?: emptyList())
        // modification : la nouvelle mensualité s'applique à partir de la prochaine échéance
        return if (c != null) Logic.setMensu(base.copy(mensu = c.mensu), m, Logic.ds(Db.today)) else base
    }
    if (c != null) SheetTitle("Modifier le crédit")
    Field(nom, { nom = it }, "Nom", placeholder = "ex : Crédit Dispo CA")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(plaf, { plaf = it }, "Plafond (€)", Modifier.weight(1f), number = true)
        Field(du, { du = it }, if (c == null) "Déjà utilisé (€)" else "Utilisé au départ", Modifier.weight(1f), number = true, placeholder = "0")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(taux, { taux = it }, "Taux annuel (%)", Modifier.weight(1f), number = true)
        Field(mens, { mens = it }, "Mensualité (€)", Modifier.weight(1f), number = true)
    }
    DateField(if (c == null) "Prochaine échéance" else "1re échéance suivie", d1) { d1 = it }
    form()?.let { f ->
        val p = Logic.crPlan(f)
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            when {
                p.err != null -> T(p.err, 12.5.sp, K.Re, align = TextAlign.Center)
                p.rows.isNotEmpty() -> T("Remboursé en ${Logic.fmtM(p.rows.last().ym)} sans nouveau tirage · intérêts ${Logic.fmt(p.rows.sumOf { it.it })}", 12.5.sp, K.Tx2, align = TextAlign.Center)
            }
        }
    }
    Btn(if (c != null) "Enregistrer" else "Ajouter") {
        val f = form() ?: run { Nav.notify("Plafond, mensualité et échéance requis", true); return@Btn }
        Logic.crPlan(f).err?.let { Nav.notify(it, true); return@Btn }
        Db.edit { Logic.saveCredit(it, f, System.currentTimeMillis()) }; Db.tick()
        Nav.open(Sheet.CreditDetail(f.id))
    }
}

/** piocher dans un renouvelable */
@Composable
internal fun TirageSheet(credId: String) {
    val c = Db.s.cred.find { it.id == credId } ?: run { Nav.close(); return }
    val e = Logic.crEtat(c, Db.today)
    val dispo = maxOf(0.0, c.plafond - e.cap)
    var mt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Logic.ds(Db.today)) }
    var mens by remember { mutableStateOf(numStr(Logic.mensuActuelle(c))) }
    SheetTitle("Piocher dans ${c.nom}", "Disponible : ${Logic.fmt(dispo)}")
    Field(mt, { mt = it }, "Montant (€)", number = true, big = true, placeholder = "0,00")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        DateField("Date", date, Modifier.weight(1f)) { date = it }
        Field(mens, { mens = it }, "Mensualité (€)", Modifier.weight(1f).padding(top = 9.dp), number = true)
    }
    val v = num(mt)
    if (v != null && v > 0) {
        val m = num(mens) ?: Logic.mensuActuelle(c)
        val sim = Logic.addTirage(Db.s, c.id, date, v, m, 0).cred.find { it.id == c.id }?.let { Logic.crPlan(it) }
        if (v > dispo + 0.004) T("⛔ Plus que le disponible", 12.5.sp, K.Re, modifier = Modifier.padding(bottom = 10.dp))
        else if (sim?.err != null) T("⛔ ${sim.err}", 12.5.sp, K.Re, modifier = Modifier.padding(bottom = 10.dp))
        else if (sim != null && sim.rows.isNotEmpty()) T("Remboursé en ${Logic.fmtM(sim.rows.last().ym)} · intérêts ${Logic.fmt(sim.rows.sumOf { it.it })}", 12.5.sp, K.Tx2,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), align = TextAlign.Center)
    }
    Btn("Piocher") {
        val x = num(mt)
        if (x == null || x <= 0) { Nav.notify("Montant requis", true); return@Btn }
        if (x > dispo + 0.004) { Nav.notify("Plus que le disponible", true); return@Btn }
        val m = num(mens) ?: Logic.mensuActuelle(c)
        val st = Logic.addTirage(Db.s, c.id, date, x, m, System.currentTimeMillis())
        st.cred.find { it.id == c.id }?.let { Logic.crPlan(it).err }?.let { Nav.notify(it, true); return@Btn }
        Db.edit { st }; Db.tick()
        Nav.open(Sheet.CreditDetail(c.id)); Nav.notify("💶 ${Logic.fmt(x)} ajoutés à ton compte")
    }
}

/** début du suivi : rien de récurrent n'est compté avant ce mois */
@Composable
internal fun DepartSheet() {
    var ym by remember { mutableStateOf(Db.s.depart ?: Logic.nextM(Logic.ym(Db.today))) }
    SheetTitle("Début du suivi", "Les récurrentes ne comptent qu'à partir de ce mois.")
    MoisPas("Premier mois", ym) { ym = it }
    Spacer(Modifier.height(10.dp))
    Btn("Enregistrer") { Db.edit { Logic.setDepart(it, ym) }; Db.tick(); Nav.close(); Nav.notify("Suivi à partir de ${Logic.fmtM(ym)}") }
    if (Db.s.depart != null) T("Retirer", 13.5.sp, K.Tx2, FontWeight.SemiBold, Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
        .clickable { Db.edit { Logic.setDepart(it, null) }; Db.tick(); Nav.close() }.padding(12.dp), TextAlign.Center)
}

// ═══ PRÊT D'UNE PERSONNE ═══════════════════════════════════
@Composable
private fun PersoDetail(c: Cred, e: Logic.Etat) {
    SheetTitle("🤝 " + c.nom)
    KV("Prêté le " + Logic.fmtD(c.tirages.firstOrNull()?.date ?: Logic.dayOf(c.debut, c.jour)), Logic.fmt(c.montant))
    KV("Remboursé", Logic.fmt(e.totPay)); KV("Reste à rendre", Logic.fmt(e.cap))
    Spacer(Modifier.height(14.dp))
    if (e.cap > 0.004) Btn("💸 Rembourser") { Nav.open(Sheet.Remb(c.id)) }
    if (c.rembs.isNotEmpty()) {
        Sec("Remboursements", Modifier.padding(top = 14.dp))
        c.rembs.sortedByDescending { it.date }.forEach { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T(Logic.fmtD(t.date), 13.sp, K.Tx2, modifier = Modifier.weight(1f))
                T("-" + Logic.fmt(t.montant), 13.sp, K.Tx, FontWeight.Bold)
                T("  ✕", 14.sp, K.Tx3, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                    Nav.confirm("Annuler ce remboursement ?", "${Logic.fmt(t.montant)} du ${Logic.fmtD(t.date)} : la dépense correspondante est aussi retirée.", "Annuler") {
                        Db.edit { Logic.delRemb(it, c.id, t) }
                    }
                }.padding(4.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        T("Modifier", 13.sp, K.Tx2, FontWeight.SemiBold, Modifier.clip(RoundedCornerShape(8.dp)).clickable { Nav.open(Sheet.CreditEdit(c.id)) }.padding(8.dp))
        T("Supprimer", 13.sp, K.Re, FontWeight.SemiBold, Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            Nav.confirm("Supprimer le prêt de ${c.nom} ?", "Les opérations déjà passées restent.", "Supprimer") { Db.edit { Logic.delCredit(it, c.id) }; Nav.close() }
        }.padding(8.dp))
    }
}

@Composable
private fun PersoEdit(c: Cred?) {
    var nom by remember { mutableStateOf(c?.nom ?: "") }
    var mt by remember { mutableStateOf(numStr(c?.montant)) }
    var date by remember { mutableStateOf(c?.let { it.tirages.firstOrNull()?.date ?: Logic.dayOf(it.debut, it.jour) } ?: Logic.ds(Db.today)) }
    var recu by remember { mutableStateOf(true) }
    if (c != null) SheetTitle("Modifier le prêt")
    Field(nom, { nom = it }, "Qui t'a prêté ?", placeholder = "ex : Cindy")
    Field(mt, { mt = it }, "Montant prêté (€)", number = true)
    DateField("Date", date) { date = it }
    if (c == null) CheckRow(recu, "Ajouter l'argent reçu à mon compte") { recu = !recu }
    Spacer(Modifier.height(6.dp))
    Btn(if (c != null) "Enregistrer" else "Ajouter") {
        val v = num(mt)
        if (nom.isBlank() || v == null || v <= 0) { Nav.notify("Nom et montant requis", true); return@Btn }
        if (c == null) { val id = "c${System.currentTimeMillis()}"; Db.edit { Logic.addPerso(it, id, nom.trim(), v, date, recu) }; Nav.open(Sheet.CreditDetail(id)) }
        else {
            Db.edit { st -> Logic.saveCredit(st.copy(tx = st.tx.map { t -> if (c.tirages.any { it.txId == t.id }) t.copy(montant = Logic.r2(v), date = date, libelle = "Prêt de ${nom.trim()}") else t }),
                c.copy(nom = nom.trim(), montant = Logic.r2(v), debut = date.take(7), jour = date.takeLast(2).toIntOrNull() ?: 1,
                    tirages = c.tirages.map { it.copy(date = date, montant = Logic.r2(v)) }), 0) }
            Nav.open(Sheet.CreditDetail(c.id))
        }
    }
}

/** rembourser librement une personne */
@Composable
internal fun RembSheet(credId: String) {
    val c = Db.s.cred.find { it.id == credId } ?: run { Nav.close(); return }
    val reste = Logic.crEtat(c, Db.today).cap
    var mt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Logic.ds(Db.today)) }
    SheetTitle("Rembourser ${c.nom}", "Reste à rendre : ${Logic.fmt(reste)}")
    Field(mt, { mt = it }, "Montant (€)", number = true, big = true, placeholder = "0,00")
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallBtn("Tout (${Logic.fmt(reste)})") { mt = numStr(reste) }
    }
    DateField("Date", date) { date = it }
    Btn("Rembourser") {
        val v = num(mt)
        if (v == null || v <= 0) { Nav.notify("Montant requis", true); return@Btn }
        if (v > reste + 0.004) { Nav.notify("Plus que ce qui reste à rendre", true); return@Btn }
        Db.edit { Logic.addRemb(it, c.id, date, v) }
        Nav.open(Sheet.CreditDetail(c.id)); Nav.notify(if (v >= reste - 0.004) "🎉 ${c.nom} est remboursé(e)" else "💸 ${Logic.fmt(v)} rendus à ${c.nom}")
    }
}

// ═══ CATÉGORIES ════════════════════════════════════════════
@Composable
internal fun CatsSheet() {
    val s = Db.s
    SheetTitle("Catégories", "Ajoute tes propres catégories. Celles de base ne se modifient pas.")
    listOf(DEBIT to "Dépenses", CREDIT to "Entrées").forEach { (sens, titre) ->
        MenuSec(titre)
        Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2)) {
            val mes = s.cats.filter { it.sens == sens }
            mes.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { Nav.open(Sheet.CatEdit(c.nom)) }.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconBox(c.nom, sens, 34.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        T(c.nom, 14.sp, K.Tx, FontWeight.SemiBold, lines = 1)
                        val n = Logic.catUsage(s, c.nom)
                        T(if (n == 0) "aucune opération" else "$n opération${if (n > 1) "s" else ""}", 11.5.sp, K.Tx3)
                    }
                    T("  ›", 15.sp, K.Tx3)
                }
            }
            Row(Modifier.fillMaxWidth().clickable { Nav.open(Sheet.CatEdit(null, sens)) }.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically) {
                T("＋  Ajouter une catégorie", 14.sp, K.Ac, FontWeight.SemiBold)
            }
        }
        T("De base : " + (if (sens == CREDIT) Cats.BASE_REV else Cats.BASE_DEP).joinToString(", ") { Cats.court(it) }, 11.sp, K.Tx3,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
    }
}

private val EMOJIS = listOf("🐶", "🐱", "🐠", "🎁", "✈️", "🏖️", "🚗", "🔧", "🏋️", "⚽", "🏉", "🎓", "📚", "💻", "🎨", "🍷",
    "☕", "🚬", "💇", "👶", "🌱", "🏡", "💡", "🎉", "💰", "📈", "🪙", "🧾", "🛍️", "🎟️", "🍔", "⭐")

@Composable
internal fun CatEditSheet(nomInit: String?, sensInit: String) {
    val c = nomInit?.let { n -> Db.s.cats.find { it.nom == n } }
    if (nomInit != null && c == null) { Nav.open(Sheet.CatList); return }
    var nom by remember { mutableStateOf(c?.nom ?: "") }
    var ico by remember { mutableStateOf(c?.ico ?: "🎁") }
    var col by remember { mutableStateOf(c?.col ?: 1) }
    var autre by remember { mutableStateOf(c?.ico?.takeIf { it !in EMOJIS } ?: "") }
    val sens = c?.sens ?: sensInit
    SheetTitle(if (c != null) "Modifier la catégorie" else if (sens == CREDIT) "Nouvelle catégorie d'entrée" else "Nouvelle catégorie de dépense")
    val coul = Color(Cats.COULEURS[col])
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(coul.copy(alpha = 0.18f))
                .border(1.5.dp, coul.copy(alpha = 0.5f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) { T(ico, 30.sp) }
            Spacer(Modifier.height(6.dp)); T(nom.trim().ifEmpty { "Nom" }, 13.sp, if (nom.isBlank()) K.Tx3 else K.Tx, FontWeight.SemiBold, lines = 1)
        }
    }
    Field(nom, { nom = it.take(24) }, "Nom", placeholder = "ex : Animaux")
    MenuSec("Icône")
    EMOJIS.chunked(8).forEach { ligne ->
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ligne.forEach { e ->
                val on = e == ico
                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(if (on) coul.copy(alpha = 0.25f) else K.Sf2)
                    .border(1.5.dp, if (on) coul else Color.Transparent, RoundedCornerShape(10.dp)).clickable { ico = e; autre = "" },
                    contentAlignment = Alignment.Center) { T(e, 18.sp) }
            }
        }
    }
    Field(autre, { v -> autre = v.take(8); v.trim().takeIf { it.isNotEmpty() }?.let { ico = it.take(8) } }, "Ou un autre émoji", placeholder = "tape un émoji du clavier")
    MenuSec("Couleur")
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Cats.COULEURS.forEachIndexed { i, v ->
            val on = i == col
            Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(v))
                .border(2.5.dp, if (on) Color.White else Color.Transparent, CircleShape).clickable { col = i })
        }
    }
    Btn(if (c != null) "Enregistrer" else "Ajouter") {
        Logic.catNomInvalide(Db.s, nom, c?.nom)?.let { Nav.notify(it, true); return@Btn }
        Db.edit { Logic.saveCat(it, CatPerso(nom, sens, ico, col), c?.nom) }
        Nav.open(Sheet.CatList); Nav.notify(if (c != null) "✅ Catégorie modifiée" else "✅ ${nom.trim()} ajoutée")
    }
    if (c != null) BtnDanger("Supprimer") {
        val n = Logic.catUsage(Db.s, c.nom)
        val vers = Cats.court(if (c.sens == CREDIT) Cats.REV_AUTRES else Cats.DIVERS)
        Nav.confirm("Supprimer ${c.nom} ?", if (n == 0) "Elle n'est utilisée nulle part." else "Ses $n opération(s) et récurrente(s) passeront dans « $vers ».", "Supprimer") {
            Db.edit { Logic.delCat(it, c.nom) }; Nav.open(Sheet.CatList); Nav.notify("🗑️ ${c.nom} supprimée")
        }
    }
}

// ═══ ÉPARGNE ═══════════════════════════════════════════════
@Composable
internal fun EpDetailSheet(id: String) {
    val s = Db.s
    val e = s.ep.find { it.id == id } ?: run { Nav.close(); return }
    val mv = Logic.epMouvs(s, id)
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(K.Gr.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { T(e.ico, 28.sp) }
        Spacer(Modifier.height(8.dp)); T(e.nom, 16.sp, K.Tx2, FontWeight.SemiBold)
        T(Logic.fmt(Logic.epSolde(s, id)), 34.sp, K.Tx, FontWeight.ExtraBold)
        T("ce mois-ci : " + Logic.fmt(Logic.epMois(s, id, Logic.ym(Db.today))), 12.5.sp, K.Tx3)
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("＋ Verser", Modifier.weight(1f)) { Nav.open(Sheet.EpMouv(id, DEBIT)) }
        Btn("− Retirer", Modifier.weight(1f), K.Sf2, K.Tx) { Nav.open(Sheet.EpMouv(id, CREDIT)) }
    }
    MenuSec("Mouvements")
    if (mv.isEmpty()) T("Aucun mouvement. Verse ici, ou coche « Vers l'épargne » en ajoutant une sortie.", 12.5.sp, K.Tx3,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), align = TextAlign.Center)
    mv.forEachIndexed { i, t -> if (i > 0) Divider(); TxRow(s, t, pointage = false) { Nav.open(Sheet.EditTx(t.id)) } }
    Spacer(Modifier.height(14.dp))
    BtnGhost("Modifier le compte") { Nav.open(Sheet.EpEdit(id)) }
}

private val EP_ICO = listOf("🐷", "🏦", "💰", "🪙", "🏖️", "✈️", "🚗", "🏡", "🎁", "🎄", "👶", "🛟")

@Composable
internal fun EpEditSheet(id: String?) {
    val e = id?.let { i -> Db.s.ep.find { it.id == i } }
    var nom by remember { mutableStateOf(e?.nom ?: "") }
    var ico by remember { mutableStateOf(e?.ico ?: "🐷") }
    SheetTitle(if (e != null) "Modifier le compte" else "Nouveau compte d'épargne")
    Field(nom, { nom = it.take(24) }, "Nom", placeholder = "ex : Livret A")
    MenuSec("Icône")
    EP_ICO.chunked(6).forEach { ligne ->
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ligne.forEach { x ->
                val on = x == ico
                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(if (on) K.Gr.copy(alpha = 0.2f) else K.Sf2)
                    .border(1.5.dp, if (on) K.Gr else Color.Transparent, RoundedCornerShape(12.dp)).clickable { ico = x },
                    contentAlignment = Alignment.Center) { T(x, 22.sp) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Btn(if (e != null) "Enregistrer" else "Créer") {
        if (nom.isBlank()) { Nav.notify("Nom requis", true); return@Btn }
        val nid = e?.id ?: "e${System.currentTimeMillis()}"
        Db.edit { Logic.saveEp(it, Ep(nid, nom.trim(), ico)) }
        Nav.open(Sheet.EpDetail(nid))
    }
    if (e != null) BtnDanger("Supprimer le compte") {
        Nav.confirm("Supprimer ${e.nom} ?", "Les opérations restent dans tes comptes, sans lien avec l'épargne.", "Supprimer") {
            Db.edit { Logic.delEp(it, e.id) }; Nav.close(); Nav.notify("🗑️ ${e.nom} supprimé")
        }
    }
}

/** verser (sortie du compte courant) ou retirer (entrée) */
@Composable
internal fun EpMouvSheet(id: String, sens: String) {
    val e = Db.s.ep.find { it.id == id } ?: run { Nav.close(); return }
    val dispo = Logic.epSolde(Db.s, id)
    var mt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Logic.ds(Db.today)) }
    SheetTitle(if (sens == DEBIT) "Verser sur ${e.nom}" else "Retirer de ${e.nom}",
        if (sens == DEBIT) "Compté comme une sortie de ton compte courant." else "Disponible : ${Logic.fmt(dispo)} · revient sur ton compte courant.")
    Field(mt, { mt = it }, "Montant (€)", number = true, big = true, placeholder = "0,00")
    if (sens == CREDIT && dispo > 0) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) { SmallBtn("Tout (${Logic.fmt(dispo)})") { mt = numStr(dispo) } }
    DateField("Date", date) { date = it }
    Btn(if (sens == DEBIT) "Verser" else "Retirer") {
        val v = num(mt)
        if (v == null || v <= 0) { Nav.notify("Montant requis", true); return@Btn }
        if (sens == CREDIT && v > dispo + 0.004) { Nav.notify("Plus que ce qu'il y a sur ${e.nom}", true); return@Btn }
        Db.edit { Logic.addEpMouv(it, id, sens, date, v) }
        Nav.open(Sheet.EpDetail(id)); Nav.notify(if (sens == DEBIT) "🐷 ${Logic.fmt(v)} versés" else "💸 ${Logic.fmt(v)} retirés")
    }
}

// ═══ ABONNEMENTS ═══════════════════════════════════════════
@Composable
internal fun AbosSheet() {
    val s = Db.s; val ym = Logic.ym(Db.today)
    val L = Logic.abos(s, ym)
    val parMois = L.sumOf { it.parMois }
    SheetTitle("Abonnements & prélèvements", "Toutes tes sorties récurrentes encore actives.")
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Par mois" to parMois, "Par an" to parMois * 12).forEach { (l, v) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(14.dp)) {
                T(l, 11.5.sp, K.Tx2); T(Logic.fmt(v), 19.sp, K.Tx, FontWeight.ExtraBold)
            }
        }
    }
    val hausses = L.filter { it.hausse != null }
    if (hausses.isNotEmpty()) T("⚠️ ${hausses.size} en hausse sur les 12 derniers mois", 12.5.sp, K.Ye, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp))
    if (L.isEmpty()) Empty("🔁", "Aucune sortie récurrente")
    listOf("Abonnements & charges" to L.filter { it.r.credId == null }, "Crédits" to L.filter { it.r.credId != null }).forEach { (titre, G) ->
        if (G.isEmpty()) return@forEach
        MenuSec(titre)
        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(horizontal = 12.dp)) {
            G.forEachIndexed { i, a ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().clickable { Nav.open(if (a.r.credId != null) Sheet.CreditDetail(a.r.credId) else Sheet.RecEdit(a.r.id)) }
                    .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBox(a.r.categorie, DEBIT, 36.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        T(a.r.libelle, 14.sp, K.Tx, FontWeight.SemiBold, lines = 1)
                        T("Le ${a.r.jour} · " + Logic.freqTxt(a.r.freq), 11.5.sp, K.Tx2, lines = 1)
                        a.hausse?.let { h -> T("+" + Logic.fmt(h) + (a.depuis?.let { " depuis " + Logic.fmtM(it).lowercase() } ?: " à la prochaine échéance"), 11.sp, K.Re, FontWeight.SemiBold, lines = 1) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        T(Logic.fmt(a.montant), 14.5.sp, K.Tx, FontWeight.ExtraBold)
                        if (a.r.freq > 1) T("soit ${Logic.fmt(a.parMois)}/mois", 10.5.sp, K.Tx3)
                    }
                }
            }
        }
    }
}

// ═══ EXPORT ════════════════════════════════════════════════
@Composable
internal fun ExportSheet() {
    val ctx = LocalContext.current
    var annee by remember { mutableStateOf(false) }
    var ym by remember { mutableStateOf(Logic.ym(Db.today)) }
    val mois = if (annee) (1..12).map { ym.take(4) + "-" + it.toString().padStart(2, '0') } else listOf(ym)
    val nb = Db.s.tx.count { it.mois in mois }
    SheetTitle("Exporter pour Excel", "Un fichier .csv qui s'ouvre dans Excel ou Google Sheets : date, libellé, catégorie, montant, pointage, note.")
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(K.Sf2).padding(4.dp)) {
        listOf(false to "Un mois", true to "Une année").forEach { (v, l) ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (annee == v) K.Ac.copy(alpha = 0.25f) else Color.Transparent)
                .clickable { annee = v }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { T(l, 13.5.sp, if (annee == v) K.Tx else K.Tx2, FontWeight.SemiBold) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        T("‹", 22.sp, K.Tx2, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ym = if (annee) java.time.YearMonth.parse(ym).minusYears(1).toString() else Logic.prevM(ym) }.padding(horizontal = 14.dp))
        T(if (annee) ym.take(4) else Logic.fmtM(ym), 16.sp, K.Tx, FontWeight.Bold, Modifier.weight(1f), TextAlign.Center)
        T("›", 22.sp, K.Tx2, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ym = if (annee) java.time.YearMonth.parse(ym).plusYears(1).toString() else Logic.nextM(ym) }.padding(horizontal = 14.dp))
    }
    T("$nb opération${if (nb > 1) "s" else ""}", 12.5.sp, K.Tx3, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), align = TextAlign.Center)
    Btn("Exporter", bg = if (nb > 0) K.Ac else K.Sf3) {
        if (nb == 0) { Nav.notify("Aucune opération sur cette période", true); return@Btn }
        val nom = "KBG-" + (if (annee) ym.take(4) else ym) + ".csv"
        if (!Db.shareCsv(ctx, mois, nom)) Nav.notify("Export impossible", true)
    }
}

// ═══ PAIEMENTS CARTE ═══════════════════════════════════════
@Composable
internal fun CarteSheet() {
    val s = Db.s; val d = Logic.ds(Db.today)
    val L = Logic.carteEnCours(s, d)
    val ignores = (Db.pref("pas_doublon") ?: "").split(',').filter { it.isNotEmpty() }.toSet()
    val dbl = Logic.doublonsPossibles(s, L, ignores)
    SheetTitle("Paiements carte", "Prélevés par la banque le " + Logic.fmtD(Logic.debitDate(d)) + ".")
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(14.dp)) {
        T("Total en attente", 11.5.sp, K.Tx2); T(Logic.fmt(L.sumOf { it.montant }), 22.sp, K.Tx, FontWeight.ExtraBold)
        T("${L.size} paiement${if (L.size > 1) "s" else ""}", 11.5.sp, K.Tx3)
    }
    // achats de fin de mois : la banque les reçoit quelques jours plus tard et les prélève le mois suivant
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T("Fin de mois reportée", 13.5.sp, K.Tx, FontWeight.SemiBold)
            T(if (s.carteDecal == 0) "les achats sont prélevés le mois même" else "les achats des ${s.carteDecal} derniers jours passent au mois suivant", 11.5.sp, K.Tx3)
        }
        T("−", 20.sp, K.Tx2, FontWeight.Bold, Modifier.clip(RoundedCornerShape(8.dp)).clickable { if (s.carteDecal > 0) Db.edit { it.copy(carteDecal = it.carteDecal - 1) } }.padding(horizontal = 12.dp, vertical = 2.dp))
        T("${s.carteDecal} j", 14.sp, K.Tx, FontWeight.Bold)
        T("+", 20.sp, K.Tx2, FontWeight.Bold, Modifier.clip(RoundedCornerShape(8.dp)).clickable { if (s.carteDecal < 10) Db.edit { it.copy(carteDecal = it.carteDecal + 1) } }.padding(horizontal = 12.dp, vertical = 2.dp))
    }
    if (dbl.isEmpty()) T("✅ Aucun doublon repéré", 13.sp, K.Gr, FontWeight.SemiBold, Modifier.padding(bottom = 10.dp))
    else {
        MenuSec("⚠️ Doublons possibles (${dbl.size})")
        T("Même montant, même jour ou même commerçant à 3 jours près. Supprime celui qui est en trop.", 11.5.sp, K.Tx3, modifier = Modifier.padding(bottom = 8.dp))
        dbl.forEach { (a, b) ->
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(K.Sf2).border(1.dp, K.Ye.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                listOf(a, b).forEachIndexed { i, t ->
                    if (i > 0) Divider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TxRow(s, t, pointage = false) { Nav.open(Sheet.EditTx(t.id)) } }
                        T("🗑️", 16.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            Nav.confirm("Supprimer ce paiement ?", t.libelle + " · " + Logic.fmtD(t.date) + " · " + Logic.fmt(t.montant), "Supprimer") {
                                Db.edit { st -> st.copy(tx = st.tx.filter { it.id != t.id }) }; Nav.notify("🗑️ Doublon supprimé")
                            }
                        }.padding(8.dp))
                    }
                }
                T("Ce n'est pas un doublon", 12.sp, K.Tx2, FontWeight.SemiBold, Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp)).clickable {
                    Db.setPref("pas_doublon", (ignores + "${a.id}-${b.id}").joinToString(","))
                    Nav.open(Sheet.Carte)
                }.padding(horizontal = 6.dp, vertical = 8.dp))
            }
        }
    }
    MenuSec("Tous les paiements carte")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(K.Sf2).padding(horizontal = 12.dp)) {
        L.forEachIndexed { i, t -> if (i > 0) Divider(); TxRow(s, t, pointage = false) { Nav.open(Sheet.EditTx(t.id)) } }
    }
}
