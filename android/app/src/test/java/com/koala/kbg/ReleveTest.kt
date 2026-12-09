package com.koala.kbg

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReleveTest {
    private fun m(t: String, l: Int, tp: Int, r: Int = l + t.length * 20) = Releve.Mot(t, l, tp, r, tp + 30)
    private fun ligne(txt: String, l: Int, tp: Int): List<Releve.Mot> {
        var x = l; return txt.split(' ').map { w -> m(w, x, tp).also { x += w.length * 20 + 12 } }
    }

    /** capture fictive au format de l'appli bancaire (largeur 1080) */
    private fun capture() = buildList {
        addAll(ligne("- 999,99 €", 380, 200))                         // total en haut : ignoré
        addAll(ligne("Hier", 64, 380))
        addAll(ligne("BOULANGERIE DU", 244, 520)); addAll(ligne("CENTRE", 244, 566)); addAll(ligne("- 6,40 €", 790, 560))
        addAll(ligne("Alimentation &", 244, 640)); addAll(ligne("restaurants - Autres", 244, 690))
        addAll(ligne("Mardi 01 décembre 2026", 64, 900))
        addAll(ligne("SUPER U VILLE", 244, 1040)); addAll(ligne("- 1 254,30 €", 760, 1060))
        addAll(ligne("Supermarché, épicerie", 244, 1090))
        addAll(ligne("REMBOURSEMENT XYZ", 244, 1300)); addAll(ligne("+ 15,00 €", 790, 1320))
        addAll(ligne("À catégoriser", 244, 1350))
    }

    @Test fun lireCapture() {
        val L = Releve.lire(capture(), 1080, LocalDate.of(2026, 12, 8))
        assertEquals(3, L.size)
        assertEquals(Releve.Lu("2026-12-07", "BOULANGERIE DU CENTRE", "Alimentation & restaurants - Autres", 6.4, DEBIT), L[0])
        assertEquals("2026-12-01", L[1].date); assertEquals("SUPER U VILLE", L[1].libelle); assertEquals(1254.3, L[1].montant, 0.001)
        assertEquals(CREDIT, L[2].sens); assertEquals(15.0, L[2].montant, 0.001)
        assertEquals("Restaurants & Sorties", Releve.categorie(St(), L[0])); assertEquals("Alimentation", Releve.categorie(St(), L[1]))
        val s = St(tx = listOf(Tx(1, "2026-12-01", "Super U", 1254.3, "Divers", DEBIT)))
        assertEquals("Divers", Releve.categorie(s, L[1].copy(libelle = "SUPER U")))   // tes saisies passées passent avant la banque
        assertEquals(setOf(1), Releve.doublons(s, L))
    }

    @Test fun datesEtMontants() {
        val j = LocalDate.of(2026, 1, 3)
        assertEquals("2026-01-02", Releve.dateTitre("Hier", j)); assertEquals("2026-01-03", Releve.dateTitre("Aujourd'hui", j))
        assertEquals("2025-12-28", Releve.dateTitre("Dimanche 28 décembre", j)); assertNull(Releve.dateTitre("MCDO DAX", j))
        assertEquals(27.32 to DEBIT, Releve.montant("_2732€")); assertEquals(0.8 to DEBIT, Releve.montant("- 0,80 €"))
        assertEquals(0.79 to CREDIT, Releve.montant("0,79 €")); assertEquals(12.0 to DEBIT, Releve.montant("– 12,00 €"))
        assertEquals("2026-11-28", Releve.dateTitre("Sarnecli 28 novembre 2026", LocalDate.of(2026, 12, 9)))
    }

    @Test fun titresMalLusEtDoublonsDecales() {
        val j = LocalDate.of(2026, 12, 8)
        assertEquals("2026-12-06", Releve.dateTitre("Dimanche 06 decernbre 2026", j))
        assertEquals("2026-12-05", Releve.dateTitre("Sarnedi 05 décembre", j))
        assertNull(Releve.dateTitre("MCDO ST PAUL LES DAX", j)); assertNull(Releve.dateTitre("ASF BAYONNE 12 VEDENE", j))
        val deja = St(tx = listOf(Tx(1, "2026-12-07", "Mcdo St Paul Les Dax", 36.95, "Restaurants & Sorties", DEBIT),
            Tx(2, "2026-12-06", "Boulangerie", 4.2, "Alimentation", DEBIT)))
        val lus = listOf(Releve.Lu("2026-12-06", "MCDO ST PAUL LES DAX", "", 36.95, DEBIT),   // même commerçant, jour d'écart : doublon
            Releve.Lu("2026-12-04", "AUTRE COMMERCE", "", 4.2, DEBIT),                      // même montant, autre commerçant, autre jour : pas un doublon
            Releve.Lu("2026-12-06", "STATION", "", 4.2, DEBIT))                             // même montant, même jour : doublon
        assertEquals(setOf(0, 2), Releve.doublons(deja, lus))
    }
}
