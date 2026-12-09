package com.koala.kbg

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Captures d'écran générées en CI (pas d'émulateur) pour vérifier le rendu. */
class ScreensShot {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, theme = "android:Theme.Material.NoActionBar")

    private val day = LocalDate.of(2026, 12, 18)

    private fun sample(): St {
        var s = St(
            tx = listOf(
                Tx(1, "2026-12-02", "Leclerc", 86.4, "Alimentation", DEBIT),
                Tx(2, "2026-12-05", "Lot Évolutions Prismatiques", 120.0, "Pokémon TCG", DEBIT),
                Tx(3, "2026-12-08", "Vente Vinted", 45.0, "Revenus Autres", CREDIT),
                Tx(4, "2026-12-12", "Total Énergies", 62.3, "Transport & Carburant", DEBIT),
                Tx(5, "2026-12-15", "Restaurant", 38.0, "Restaurants & Sorties", DEBIT),
                Tx(6, "2026-11-04", "Leclerc", 140.0, "Alimentation", DEBIT),
                Tx(7, "2026-11-20", "Display Pokémon", 160.0, "Pokémon TCG", DEBIT),
                Tx(8, "2026-10-12", "Courses", 210.0, "Alimentation", DEBIT),
            ),
            rec = listOf(
                Rec("r1", "Salaire", 1850.0, CREDIT, "Revenus Salaire", 1, 1),
                Rec("r2", "Loyer", 620.0, DEBIT, "Logement & Charges", 5, 1),
                Rec("r3", "EDF", 74.0, DEBIT, "Factures & Abonnements", 20, 1),
                Rec("r4", "Netflix", 13.49, DEBIT, "Streaming & Numérique", 19, 1),
            ),
            bud = mapOf("Alimentation" to 400.0, "Pokémon TCG" to 100.0, "Restaurants & Sorties" to 60.0),
            solde = Solde(1240.5, "2026-12-01"),
            lastSeen = "2026-12-18",
        )
        s = Logic.saveCredit(s, Cred("c1", "Crédit Dispo", 10000.0, 6.0, 60, 0.0, "2026-12", 5), 1)
        s = Logic.saveCredit(s, Cred("c2", "Auto", 15000.0, 4.5, 48, 0.0, "2024-03", 10), 2)
        s = Logic.saveCredit(s, Cred("c3", "Crédit Dispo", 2000.0, 6.0, 0, 193.0, "2026-11", 5, type = "renouv", plafond = 10000.0), 3)
        s = Logic.addTirage(s, "c3", "2026-11-20", 1500.0, 220.0, 4)
        s = Logic.addPerso(s, "p1", "Cindy", 1000.0, "2026-11-29", true); s = Logic.addRemb(s, "p1", "2026-12-10", 300.0)
        s = Logic.autoCheckRec(s, day)
        s = Logic.togglePointe(s, 1); s = Logic.togglePointe(s, 3)
        s.tx.find { it.libelle == "Loyer" }?.let { s = Logic.togglePointe(s, it.id) }
        return s
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) = KbgTheme {
        Column(Modifier.fillMaxSize().background(K.Bg)) {
            Box(Modifier.weight(1f)) { content() }
            BottomNav()
        }
    }

    @Composable
    private fun SheetFrame(content: @Composable () -> Unit) = KbgTheme {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registre) {
            Column(Modifier.fillMaxSize().background(K.Sf).verticalScroll(rememberScrollState()).padding(18.dp)) { content() }
        }
    }

    /** pas d'activité dans les captures : appareil photo / sélecteur factices */
    private val registre = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {}
        }
    }

    private fun shot(name: String, tab: String = "home", content: @Composable () -> Unit) {
        Db.preview(sample(), day); Nav.tab = tab; Nav.opYM = "2026-12"; Nav.pokeYM = "2026-12"
        paparazzi.snapshot(name) { content() }
    }

    @Test fun accueil() = shot("1_accueil") { Frame { HomeScreen() } }
    @Test fun operations() = shot("2_operations", "saisie") { Frame { OpsScreen() } }
    @Test fun pokemon() = shot("3_pokemon", "pokemon") { Frame { PokeScreen() } }
    @Test fun credits() = shot("4_credits", "credits") { Frame { CreditsScreen() } }
    @Test fun analyse() = shot("5_analyse", "analyse") { Frame { AnalyseScreen() } }
    @Test fun ajout() = shot("6_ajout") { SheetFrame { TxFormSheet(null) } }
    @Test fun menu() = shot("7_menu") { SheetFrame { MenuSheet() } }
    @Test fun creditDetail() = shot("8_credit") { SheetFrame { CreditDetailSheet("c2") } }
    @Test fun creditEdit() = shot("9_credit_saisie") { SheetFrame { CreditEditSheet("c1") } }
    @Test fun recherche() { Nav.opQ = "leclerc"; shot("11_recherche", "saisie") { Frame { OpsScreen() } }; Nav.opQ = null }
    @Test fun verrou() = shot("12_verrou") { KbgTheme { LockScreen { } } }
    @Test fun verrouEnCours() { Lock.prompting = true; shot("15_verrou_empreinte") { KbgTheme { LockScreen { } } }; Lock.prompting = false }
    @Test fun bilanAccueil() { Db.preview(sample(), LocalDate.of(2027, 1, 3)); Nav.tab = "home"; Nav.bilanVu = null; paparazzi.snapshot("13_bilan_accueil") { Frame { HomeScreen() } } }
    @Test fun bilanAnalyse() { Nav.anTab = "bilan"; Nav.anYM = "2026-12"; shot("14_bilan_analyse", "analyse") { Frame { AnalyseScreen() } }; Nav.anTab = "cat"; Nav.anYM = null }
    @Test fun paies() { Db.preview(sample().let { var s = it; listOf("2026-01" to 2438.45, "2026-02" to 2401.1, "2026-03" to 2455.0, "2026-05" to 2390.6, "2026-06" to 2512.3,
        "2026-07" to 2468.0, "2026-08" to 2399.9, "2026-09" to 2421.75, "2026-10" to 2440.0, "2026-11" to null, "2025-12" to 2380.0).forEach { (y, n) -> s = Logic.setPaie(s, Paie(y, n)) }; s }, day)
        Nav.page = "paie"; paparazzi.snapshot("16_paies") { KbgTheme { Column(Modifier.fillMaxSize().background(K.Bg)) { PaieScreen() } } }; Nav.page = null }
    @Test fun paieEdit() { Db.preview(Logic.setPaie(sample(), Paie("2026-11", 1912.4)), day)
        paparazzi.snapshot("17_paie_edit") { KbgTheme { Column(Modifier.fillMaxSize().background(K.Sf).padding(18.dp)) { PaieEditSheet("2026-11") } } } }
    @Test fun paieLot() { Db.preview(Logic.setPaie(sample(), Paie("2026-10", 1887.15)), day)
        val d = java.nio.file.Files.createTempDirectory("lot").toFile()
        Nav.lot = listOf(Db.Lot(java.io.File(d, "0.pdf"), "Bulletin_novembre_2026.pdf", "2026-11"), Db.Lot(java.io.File(d, "1.pdf"), "BS_2026-10.pdf", "2026-10"),
            Db.Lot(java.io.File(d, "2.pdf"), "scan_0042.pdf", null))
        paparazzi.snapshot("18_paie_lot") { KbgTheme { Column(Modifier.fillMaxSize().background(K.Sf).padding(18.dp)) { PaieLotSheet() } } }; Nav.lot = emptyList() }
    @Test fun pokeVide() { Nav.pokeYM = "2026-08"; Db.preview(sample(), day); Nav.tab = "pokemon"; paparazzi.snapshot("19_poke_vide") { Frame { PokeScreen() } } }
    @Test fun revDetail() = shot("20_rev_detail") { SheetFrame { CreditDetailSheet("c3") } }
    @Test fun revPioche() = shot("21_rev_pioche") { SheetFrame { TirageSheet("c3") } }
    @Test fun revNouveau() = shot("22_credit_nouveau") { SheetFrame { CreditEditSheet(null) } }
    @Test fun editTx() = shot("23_edit_tx") { SheetFrame { TxFormSheet(4) } }
    @Test fun recMois() = shot("24_rec_mois") { SheetFrame { RecMonthSheet("r3", "2026-12") } }
    @Test fun persoDetail() = shot("25_perso") { SheetFrame { CreditDetailSheet("p1") } }
    @Test fun persoNouveau() = shot("26_remb") { SheetFrame { RembSheet("p1") } }
    private fun avecCats() = Logic.saveCat(Logic.saveCat(sample(), CatPerso("Animaux", DEBIT, "🐶", 2)), CatPerso("Vinted", CREDIT, "🛍️", 8))
        .let { it.copy(tx = it.tx + Tx(901, "2026-12-08", "Croquettes", 42.9, "Animaux", DEBIT)) }
    @Test fun categories() { Db.preview(avecCats(), day); paparazzi.snapshot("27_categories") { SheetFrame { CatsSheet() } } }
    @Test fun categorieEdit() { Db.preview(avecCats(), day); paparazzi.snapshot("28_categorie_edit") { SheetFrame { CatEditSheet("Animaux", DEBIT) } } }
    @Test fun ajoutAvecCats() { Db.preview(avecCats(), day); Nav.tab = "saisie"; paparazzi.snapshot("29_ajout_cats") { SheetFrame { TxFormSheet(null) } } }
    private fun avecEp() = Logic.saveEp(Logic.saveEp(sample(), Ep("e1", "Livret A")), Ep("e2", "Vacances", "🏖️")).let { st ->
        var x = Logic.addEpMouv(st, "e1", DEBIT, "2026-11-05", 500.0); x = Logic.addEpMouv(x, "e1", DEBIT, "2026-12-03", 150.0)
        x = Logic.addEpMouv(x, "e2", DEBIT, "2026-12-10", 80.0); Logic.addEpMouv(x, "e1", CREDIT, "2026-12-12", 60.0) }
    @Test fun epCredits() { Db.preview(avecEp(), day); Nav.tab = "credits"; paparazzi.snapshot("30_epargne") { Frame { CreditsScreen() } } }
    @Test fun epSeul() { Db.preview(avecEp().copy(cred = emptyList()), day); Nav.tab = "credits"; paparazzi.snapshot("33_epargne_seule") { Frame { CreditsScreen() } } }
    @Test fun epDetail() { Db.preview(avecEp(), day); paparazzi.snapshot("31_ep_detail") { SheetFrame { EpDetailSheet("e1") } } }
    @Test fun epAjout() { Db.preview(avecEp(), day); Nav.tab = "saisie"; paparazzi.snapshot("32_ep_ajout") { SheetFrame { TxFormSheet(null) } } }
    @Test fun justif() { Db.preview(sample().let { it.copy(tx = it.tx.map { t -> if (t.id == 4L) t.copy(just = "4_1.jpg") else t }) }, day)
        paparazzi.snapshot("34_justificatif") { SheetFrame { TxFormSheet(4) } } }
    @Test fun ajoutEntree() { Db.preview(avecEp(), day); paparazzi.snapshot("35_ajout_entree") { SheetFrame { TxFormSheet(null, CREDIT) } } }
    private fun avecPlus() = sample().let { st -> st.copy(
        rec = st.rec + Rec("ra", "Assurance auto", 412.0, DEBIT, "Transport & Carburant", 10, debut = "2026-10", freq = 6),
        tx = st.tx.map { if (it.id == 4L) it.copy(note = "Garantie 2 ans, ticket dans la boîte") else it }) }
    @Test fun abos() { Db.preview(avecPlus(), day); paparazzi.snapshot("36_abonnements") { SheetFrame { AbosSheet() } } }
    @Test fun export() { Db.preview(avecPlus(), day); paparazzi.snapshot("37_export") { SheetFrame { ExportSheet() } } }
    @Test fun noteDup() { Db.preview(avecPlus(), day); paparazzi.snapshot("38_note_dupliquer") { SheetFrame { TxFormSheet(4) } } }
    @Test fun recFreq() { Db.preview(avecPlus(), day); paparazzi.snapshot("39_rec_freq") { SheetFrame { RecEditSheet("ra") } } }
    @Test fun menu2() { Db.preview(avecPlus(), day); paparazzi.snapshot("40_menu") { SheetFrame { MenuSheet() } } }
    @Test fun aCocher() {
        val st = sample().let { x -> x.rec.first { it.sens == DEBIT && it.credId == null && it.jour < 18 }.let { r -> Logic.toggleRecUser(x, r.id, "2026-12") } }
        Db.preview(st, day); Nav.tab = "home"; paparazzi.snapshot("41_a_cocher") { Frame { HomeScreen() } }
    }
    private fun mots(): List<Releve.Mot> {
        val out = ArrayList<Releve.Mot>()
        fun li(txt: String, l: Int, tp: Int) { var x = l; txt.split(' ').forEach { w -> out += Releve.Mot(w, x, tp, x + w.length * 20, tp + 30); x += w.length * 20 + 12 } }
        li("Hier", 64, 100)
        li("BOULANGERIE DU", 244, 200); li("CENTRE", 244, 246); li("- 6,40 €", 790, 240); li("Alimentation &", 244, 300); li("restaurants - Autres", 244, 346)
        li("STATION TOTAL", 244, 480); li("- 62,10 €", 790, 500); li("Carburant", 244, 530)
        li("Mercredi 16 décembre 2026", 64, 700)
        li("SUPER U VILLE", 244, 800); li("- 84,30 €", 790, 820); li("Supermarché, épicerie", 244, 850)
        li("SNCF CONNECT", 244, 1000); li("- 49,00 €", 790, 1020); li("Transport", 244, 1050)
        return out
    }
    @Test fun importCb() { Db.preview(sample(), day); paparazzi.snapshot("42_import_cb") { SheetFrame { ImportCbSheet(null, mots() to 1080, day) } } }
    @Test fun carte() {
        val st = sample().let { x -> x.copy(tx = x.tx + Tx(990, "2026-12-14", "Mcdo St Paul", 36.95, "Restaurants & Sorties", DEBIT) + Tx(991, "2026-12-15", "MCDO ST PAUL", 36.95, "Restaurants & Sorties", DEBIT)) }
        Db.preview(st, day); paparazzi.snapshot("43_carte") { SheetFrame { CarteSheet() } }
    }
    @Test fun recCarte() { Db.preview(sample(), day); paparazzi.snapshot("44_rec_carte") { SheetFrame { RecEditSheet(sample().rec.first { it.sens == DEBIT && it.credId == null }.id) } } }
    @Test fun rembCarte() {
        val st = sample().let { x -> x.copy(tx = x.tx + Tx(995, "2026-12-01", "Google One", 0.79, "Revenus Autres", CREDIT, carte = true)) }
        Db.preview(st, day); paparazzi.snapshot("45_remb_carte") { SheetFrame { TxFormSheet(995) } }
    }
    @Test fun solde() = shot("10_solde") { SheetFrame { SoldeSheet() } }
}
