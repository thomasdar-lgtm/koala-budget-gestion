package com.koala.kbg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Valeurs de référence : celles de la version web (v1.85), vérifiées au centime. */
class LogicTest {
    private val today = LocalDate.of(2026, 11, 18)
    private fun eq(a: Double, b: Double) = assertEquals(a, b, 0.001)

    @Test fun creditCalcule() {
        val c = Cred("c1", "Dispo", 10000.0, 6.0, 60, 0.0, "2026-12", 5)
        val p = Logic.crPlan(c)
        eq(193.33, p.m); assertEquals(60, p.rows.size); eq(0.0, p.rows.last().bal)
        val e = Logic.crEtat(c, today)
        eq(1599.68, e.itTot); assertEquals("2031-11", e.fin); assertEquals(0, e.nPaid); eq(10000.0, e.cap)
    }

    @Test fun creditEnCours() {
        val c = Cred("c2", "Auto", 15000.0, 4.5, 48, 0.0, "2024-03", 10)
        val e = Logic.crEtat(c, today)
        eq(342.05, e.m); assertEquals(33, e.nPaid); eq(4980.15, e.cap); eq(1418.52, e.itTot); assertEquals("2028-02", e.fin)
        eq(342.17, e.rows.last().pay)
    }

    @Test fun creditParMensualite() {
        val c = Cred("c3", "Floa", 2000.0, 12.0, 0, 100.0, "2026-06", 15)
        val e = Logic.crEtat(c, today)
        assertEquals(23, e.rows.size); eq(242.69, e.itTot); assertEquals(6, e.nPaid); eq(1507.84, e.cap); assertEquals("2028-04", e.fin)
        assertTrue(Logic.crPlan(c.copy(mensu = 15.0)).err != null)
    }

    @Test fun creditRecurrente() {
        var s = St()
        s = Logic.saveCredit(s, Cred("c2", "Auto", 15000.0, 4.5, 48, 0.0, "2024-03", 10), 1_000_000_000_000)
        val r = s.rec.single()
        assertEquals("2024-03", r.debut); assertEquals("2028-02", r.fin); assertEquals(Cats.CREDITS, r.categorie); eq(342.05, r.montant)
        assertEquals(r.id, s.cred.single().recId)
        eq(342.17, Logic.recAmt(s, r, "2028-02"))
        assertTrue(Logic.recsOf(s, "2028-03").isEmpty())
        s = Logic.autoCheckRec(s, today)
        val t = s.tx.single(); assertEquals("2026-11-10", t.date); eq(342.05, t.montant)
        s = Logic.delCredit(s, "c2")
        assertTrue(s.rec.isEmpty()); assertEquals(1, s.tx.size)
    }

    @Test fun carteDiffere() {
        assertEquals("2026-11-30", Logic.debitDate("2026-11-10"))
        assertEquals("2026-12-31", Logic.debitDate("2026-11-30"))
        assertEquals("2027-01-29", Logic.lastBizDay(2027, 1))
    }

    @Test fun soldes() {
        val s = St(
            tx = listOf(
                Tx(1, "2026-11-10", "Courses", 50.0, "Alimentation", DEBIT),
                Tx(2, "2026-11-20", "Vente", 200.0, "Revenus Autres", CREDIT),
                Tx(3, "2026-11-28", "Plein", 30.0, "Transport & Carburant", DEBIT),
            ),
            rec = listOf(Rec("r1", "Loyer", 100.0, DEBIT, "Logement & Charges", 25)),
            solde = Solde(1000.0, "2026-11-15"),
        )
        val r = Logic.calcSoldes(s, "2026-11", LocalDate.of(2026, 11, 23))
        eq(1150.0, r.reel); eq(1020.0, r.prev)
        eq(1000.0, Logic.soldeAt(s, "2026-11-15")!!)
        eq(80.0, Logic.encours(s, "2026-11-28"))
        assertNull(Logic.soldeAt(s.copy(solde = null), "2026-11-15"))
    }

    @Test fun autoCochage() {
        var s = St(
            rec = listOf(
                Rec("r1", "Box", 30.0, DEBIT, "Factures & Abonnements", 5, createdAt = 1),
                Rec("r2", "Loyer", 600.0, DEBIT, "Logement & Charges", 25, createdAt = 1),
                Rec("r3", "Assurance", 40.0, DEBIT, "Divers", 3, createdAt = 1),
                Rec("r4", "Salaire", 1800.0, CREDIT, "Revenus Salaire", 30, createdAt = 1),
            ),
            recSkip = mapOf("2026-11" to listOf("r3")),
            lastSeen = "2026-10-28",
        )
        s = Logic.autoCheckRec(s, LocalDate.of(2026, 11, 23))
        assertEquals(listOf("r1"), s.recDone["2026-11"])
        assertEquals(listOf("r4"), s.recDone["2026-10"])
        assertEquals("2026-11-23", s.lastSeen)
        assertEquals(setOf("Box", "Salaire"), s.tx.map { it.libelle }.toSet())
        // décocher à la main : reste décochée
        s = Logic.toggleRecUser(s, "r1", "2026-11")
        s = Logic.autoCheckRec(s, LocalDate.of(2026, 11, 24))
        assertFalse("r1" in s.recDone["2026-11"]!!)
        // montant réel du mois
        s = Logic.setRecMonth(s, "r1", "2026-11", 34.5)
        eq(34.5, s.tx.first { it.recId == "r1" }.montant); assertTrue("r1" in s.recDone["2026-11"]!!)
    }

    @Test fun jsonCompatibleWeb() {
        val web = """{"manTx":[{"id":1,"date":"2026-11-01","libelle":"Lot cartes","montant":280,"sens":"debit","categorie":"Pokémon TCG","type":"manuel","manual":true,"carte":false},
            {"id":2,"date":"2026-11-05","libelle":"Salaire","montant":"2100,5","sens":"credit","categorie":"Revenus Salaire","type":"rec","display_month":"2026-11","recId":"r1"}],
            "ovr":{},"bud":{"Alimentation":400},"xbal":{},"rec":[{"id":"r1","libelle":"Salaire","montant":2100.5,"sens":"credit","categorie":"Revenus Salaire","jour":5}],
            "recDone":{"2026-11":["r1"]},"solde":{"montant":-12.5,"date":"2026-11-02"},"_updatedAt":1763000000000}"""
        val s = Json.parse(web)
        assertEquals(2, s.tx.size); eq(2100.5, s.tx[1].montant); assertEquals(false, s.tx[0].carte); assertEquals("2026-11", s.tx[1].displayMonth)
        eq(400.0, s.bud["Alimentation"]!!); eq(-12.5, s.solde!!.montant); assertEquals(listOf("r1"), s.recDone["2026-11"])
        assertEquals(s, Json.parse(Json.write(s)))
    }

    @Test fun format() {
        assertEquals("1 234,50 €", Logic.fmt(-1234.5))
        assertEquals("-12,00 €", Logic.fmtS(-12.0))
        assertEquals("Novembre 2026", Logic.fmtM("2026-11"))
    }

    @Test fun habitudes() {
        val s = St(tx = listOf(
            Tx(1, "2026-11-01", "Leclerc", 50.0, "Alimentation", DEBIT),
            Tx(2, "2026-11-10", "leclerc ", 62.0, "Alimentation", DEBIT),
            Tx(3, "2026-11-12", "Total", 40.0, "Transport & Carburant", DEBIT),
            Tx(4, "2026-06-01", "Vieux", 1.0, "Divers", DEBIT),
        ))
        val h = Logic.habits(s, DEBIT, today)
        assertEquals(listOf(2L, 3L), h.map { it.id })
    }

    @Test fun recherche() {
        val s = St(tx = listOf(
            Tx(1, "2026-11-01", "Leclerc", 86.4, "Alimentation", DEBIT),
            Tx(2, "2026-12-10", "LECLERC drive", 52.0, "Alimentation", DEBIT),
            Tx(3, "2026-12-12", "Électricité", 86.0, "Factures & Abonnements", DEBIT),
            Tx(4, "2026-10-12", "Vente", 12.5, "Revenus Autres", CREDIT),
        ))
        assertEquals(listOf(2L, 1L), Logic.search(s, " leclerc").map { it.id })
        assertEquals(listOf(3L), Logic.search(s, "electricite").map { it.id })
        assertEquals(listOf(3L, 1L), Logic.search(s, "86").map { it.id })
        assertEquals(listOf(1L), Logic.search(s, "86,40").map { it.id })
        assertEquals(listOf(1L, 2L), Logic.search(s, "aliment").map { it.id }.sortedBy { it })
        assertTrue(Logic.search(s, "  ").isEmpty())
    }

    @Test fun bilanDuMois() {
        val s = St(tx = listOf(
            Tx(1, "2026-11-04", "Leclerc", 140.0, "Alimentation", DEBIT),
            Tx(2, "2026-11-20", "Display", 160.0, "Pokémon TCG", DEBIT),
            Tx(3, "2026-12-02", "Leclerc", 230.0, "Alimentation", DEBIT),
            Tx(4, "2026-12-05", "Lot", 20.0, "Pokémon TCG", DEBIT),
            Tx(5, "2026-12-06", "Ciné", 3.0, "Loisirs & Culture", DEBIT),
            Tx(6, "2026-12-01", "Salaire", 1800.0, "Revenus Salaire", CREDIT),
        ), bud = mapOf("Alimentation" to 200.0, "Pokémon TCG" to 100.0))
        val b = Logic.bilan(s, "2026-12", LocalDate.of(2027, 1, 3))
        eq(1800.0, b.rev); eq(253.0, b.dep); eq(1547.0, b.net); assertEquals(6 - 2, b.nb)
        assertEquals(listOf("Alimentation"), b.hausses.map { it.cat }); eq(90.0, b.hausses[0].diff)
        assertEquals(listOf("Pokémon TCG"), b.baisses.map { it.cat }); eq(-140.0, b.baisses[0].diff)
        assertEquals(1, b.buds.count { it.sp > it.bud }); assertNull(b.soldeFin)
        assertTrue(Logic.bilan(s, "2026-10", LocalDate.of(2027, 1, 3)).vide)
    }

    @Test fun pointage() {
        var s = St(tx = listOf(
            Tx(1, "2026-12-02", "Leclerc", 86.4, "Alimentation", DEBIT),
            Tx(2, "2026-12-08", "Vente", 45.0, "Revenus Autres", CREDIT),
            Tx(3, "2026-12-28", "Futur", 10.0, "Divers", DEBIT),
        ))
        val d = LocalDate.of(2026, 12, 18)
        assertEquals(listOf(1L, 2L), Logic.aPointer(s, "2026-12", d).map { it.id })
        s = Logic.togglePointe(s, 1)
        assertEquals(listOf(2L), Logic.aPointer(s, "2026-12", d).map { it.id })
        assertEquals(true, Json.parse(Json.write(s)).tx[0].pointe); assertNull(Json.parse(Json.write(s)).tx[1].pointe)
        s = Logic.togglePointe(s, 1); assertNull(s.tx[0].pointe)
    }

    @Test fun alerteBudget() {
        val s = St(tx = listOf(Tx(1, "2026-12-02", "Leclerc", 368.0, "Alimentation", DEBIT)), bud = mapOf("Alimentation" to 400.0))
        assertEquals("⚠️ Alimentation : 92 % du budget (32,00 € restants)" to false, Logic.budAlert(s, "Alimentation", "2026-12"))
        val s2 = s.copy(tx = s.tx + Tx(2, "2026-12-03", "Lidl", 50.0, "Alimentation", DEBIT))
        assertEquals("⛔ Alimentation : budget dépassé de 18,00 €" to true, Logic.budAlert(s2, "Alimentation", "2026-12"))
        assertNull(Logic.budAlert(s, "Alimentation", "2026-11"))
        assertNull(Logic.budAlert(s, "Santé", "2026-12"))
        assertEquals("02/12/26", Logic.fmtD("2026-12-02").let { it.take(6) + it.takeLast(2) })
    }

    @Test fun bulletins() {
        var s = St()
        s = Logic.setPaie(s, Paie("2026-10", 1850.25)); s = Logic.setPaie(s, Paie("2026-11", 1900.0)); s = Logic.setPaie(s, Paie("2025-12", 1700.0))
        assertEquals(listOf("2026-11", "2026-10", "2025-12"), s.paie.map { it.ym })
        val an = Logic.paieParAn(s); assertEquals(listOf("2026", "2025"), an.map { it.first }); eq(3750.25, an[0].third)
        s = Logic.setPaie(s, Paie("2026-09", 1850.25), old = "2026-10")
        assertEquals(listOf("2026-11", "2026-09", "2025-12"), s.paie.map { it.ym })
        s = Logic.setPaie(s, Paie("2026-11", null)); assertNull(s.paie.first().net); assertEquals(3, s.paie.size)
        assertEquals(s.paie, Json.parse(Json.write(s)).paie)
        s = Logic.delPaie(s, "2025-12"); assertEquals(2, s.paie.size)
        assertEquals("2026-10", Logic.paieMoisDefaut(LocalDate.of(2026, 11, 5)))
        assertEquals("2026-11", Logic.paieMoisDefaut(LocalDate.of(2026, 11, 26)))
    }

    @Test fun moisDesBulletins() {
        assertEquals("2026-11", Logic.moisDepuisNom("Bulletin_novembre_2026.pdf"))
        assertEquals("2026-02", Logic.moisDepuisNom("BS Février 2026.pdf"))
        assertEquals("2026-09", Logic.moisDepuisNom("paie-sept-2026.pdf"))
        assertEquals("2026-11", Logic.moisDepuisNom("BS_2026-11.pdf"))
        assertEquals("2026-11", Logic.moisDepuisNom("20261125_bulletin.pdf"))
        assertEquals("2026-03", Logic.moisDepuisNom("bulletin_03_2026.pdf"))
        assertEquals("2025-12", Logic.moisDepuisNom("BP122025.pdf"))
        assertNull(Logic.moisDepuisNom("document.pdf"))
        assertNull(Logic.moisDepuisNom("decompte.pdf"))
        // PDF avec texte compressé
        val content = "BT /F1 9 Tf (BULLETIN DE PAIE) Tj 0 -12 Td (Entr\\351e le 01/09/2015) Tj (P\\351riode du 01/10/2026 au 31/10/2026) Tj (Octobre 2026) Tj [(Oct) -20 (obre 2026)] TJ ET"
        val z = java.util.zip.Deflater(); z.setInput(content.toByteArray(Charsets.ISO_8859_1)); z.finish()
        val buf = ByteArray(4096); val n = z.deflate(buf)
        val pdf = java.io.ByteArrayOutputStream().apply {
            write("%PDF-1.4\n1 0 obj << /Length $n /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
            write(buf, 0, n); write("\nendstream\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1))
        }.toByteArray()
        assertTrue(Logic.pdfText(pdf).contains("BULLETIN DE PAIE"))
        assertEquals("2026-10", Logic.moisBulletin("scan.pdf", pdf))
        assertEquals("2026-10", Logic.moisDepuisTexte("Periode du 01/10/2026 au 31/10/2026"))
        assertEquals("2026-01", Logic.moisBulletin("BS janvier 2026.pdf", pdf))
    }

    @Test fun netDesBulletins() {
        val t = "MONTANT NET SOCIAL 2.378,94 NET A PAYER AVANT IMPOT SUR LE REVENU 2.516,44 dont 43,47 Imp\u00f4t sur le revenu 2.293,85 3,40 -77,99 NET A PAYER AU SALARIE (en Euros) 2.438,45 Total vers\u00e9 4.423,04"
        eq(2438.45, Logic.netDepuisTexte(t)!!)
        eq(1912.4, Logic.netDepuisTexte("Net pay\u00e9 en euros : 1 912,40")!!)
        eq(1700.0, Logic.netDepuisTexte("NET A PAYER 1700.00 EUR")!!)
        assertNull(Logic.netDepuisTexte("NET A PAYER AVANT IMPOT SUR LE REVENU 2.516,44"))
        assertNull(Logic.netDepuisTexte("rien ici"))
    }

    @Test fun renouvelable() {
        val c = Cred("c9", "Dispo", 3000.0, 6.0, 0, 193.0, "2026-12", 5, type = "renouv", plafond = 10000.0)
        var s = Logic.saveCredit(St(), c, 1)
        val p = Logic.crPlan(s.cred[0])
        eq(15.0, p.rows[0].it); eq(178.0, p.rows[0].cap); eq(2822.0, p.rows[0].bal); eq(0.0, p.rows.last().bal)
        eq(3000.0, Logic.crEtat(s.cred[0], LocalDate.of(2026, 11, 27)).cap)
        assertEquals(p.rows.last().ym, s.rec[0].fin)
        // tirage de 2 000 € le 10 janvier, mensualité passée à 250 €
        s = Logic.addTirage(s, "c9", "2027-01-10", 2000.0, 250.0, 2)
        val t = s.tx.single(); assertEquals(CREDIT, t.sens); eq(2000.0, t.montant); assertFalse(Logic.isRevenu(s, t))
        assertEquals(listOf("2027-02" to 250.0), s.cred[0].mensuHist)
        val r = Logic.crPlan(s.cred[0]).rows
        eq(193.0, r[1].pay); eq(2643.11, r[1].bal); eq(23.22, r[2].it); eq(250.0, r[2].pay)
        eq(4643.11, Logic.crEtat(s.cred[0], LocalDate.of(2027, 1, 15)).cap)
        eq(250.0, s.rec[0].montant); assertEquals(Logic.crPlan(s.cred[0]).rows.last().ym, s.rec[0].fin)
        assertEquals(s.cred, Json.parse(Json.write(s)).cred)
        // annuler le tirage
        s = Logic.delTirage(s, "c9", s.cred[0].tirages[0], 3)
        assertTrue(s.tx.isEmpty()); assertTrue(s.cred[0].tirages.isEmpty())
        // renouvelable neuf, rien d'utilisé : pas de mensualité
        val v = Logic.saveCredit(St(), Cred("c8", "Neuf", 0.0, 6.0, 0, 100.0, "2026-12", 5, type = "renouv", plafond = 5000.0), 1)
        assertEquals(1, v.cred.size); assertTrue(Logic.recsOf(v, "2026-12").isEmpty()); eq(0.0, Logic.crTotaux(v, LocalDate.of(2026, 11, 27)).cap)
    }

    @Test fun debutDuSuivi() {
        var s = St(rec = listOf(Rec("r1", "Loyer", 600.0, DEBIT, "Logement & Charges", 5, createdAt = 1), Rec("r2", "Box", 30.0, DEBIT, "Factures & Abonnements", 10, createdAt = 1)))
        s = Logic.autoCheckRec(s, LocalDate.of(2026, 11, 29))
        assertEquals(2, s.tx.size)
        s = Logic.setDepart(s, "2026-12")
        assertTrue(s.tx.isEmpty()); assertTrue(Logic.recsOf(s, "2026-11").isEmpty()); assertEquals(2, Logic.recsOf(s, "2026-12").size)
        assertNull(s.recDone["2026-11"])
        s = Logic.autoCheckRec(s, LocalDate.of(2026, 11, 30)); assertTrue(s.tx.isEmpty())
        assertEquals("2026-12", Json.parse(Json.write(s)).depart)
        // début propre à une récurrente
        var t = Logic.autoCheckRec(St(rec = listOf(Rec("r1", "Loyer", 600.0, DEBIT, "Logement & Charges", 5, createdAt = 1))), LocalDate.of(2026, 11, 29))
        t = Logic.setRecDebut(t, "r1", "2027-01")
        assertTrue(t.tx.isEmpty()); assertTrue(Logic.recsOf(t, "2026-12").isEmpty()); assertEquals(1, Logic.recsOf(t, "2027-01").size)
        assertFalse("r1" in (t.recDone["2026-11"] ?: emptyList()))
    }

    @Test fun pretPerso() {
        var s = Logic.addPerso(St(), "p1", "Cindy", 1000.0, "2026-11-29", recu = true)
        val c = s.cred.single(); assertTrue(c.perso); eq(1000.0, Logic.crEtat(c, LocalDate.of(2026, 11, 29)).cap)
        assertEquals(CREDIT, s.tx.single().sens); assertFalse(Logic.isRevenu(s, s.tx.single())); assertTrue(s.rec.isEmpty())
        s = Logic.addRemb(s, "p1", "2026-12-10", 300.0); s = Logic.addRemb(s, "p1", "2027-01-05", 150.0)
        val e = Logic.crEtat(s.cred[0], LocalDate.of(2027, 1, 10)); eq(550.0, e.cap); eq(450.0, e.totPay)
        eq(700.0, Logic.crEtat(s.cred[0], LocalDate.of(2026, 12, 20)).cap)
        assertEquals(3, s.tx.size); assertEquals(DEBIT, s.tx.last().sens)
        val t = Logic.crTotaux(s, LocalDate.of(2027, 1, 10)); eq(550.0, t.cap); eq(0.0, t.mens)
        assertEquals(s.cred, Json.parse(Json.write(s)).cred)
        s = Logic.delRemb(s, "p1", s.cred[0].rembs[0]); eq(850.0, Logic.crEtat(s.cred[0], LocalDate.of(2027, 1, 10)).cap); assertEquals(2, s.tx.size)
        val sans = Logic.addPerso(St(), "p2", "Papa", 200.0, "2026-11-29", recu = false); assertTrue(sans.tx.isEmpty())
    }

    @Test fun finDeMoisSansLeMoisSuivant() {
        val s = St(tx = listOf(
            Tx(1, "2026-11-30", "Plein", 50.0, "Transport & Carburant", DEBIT, carte = false),
            Tx(2, "2026-12-02", "Assurance", 80.0, "Divers", DEBIT, carte = false),
        ), solde = Solde(2249.14, "2026-11-29"))
        val r = Logic.calcSoldes(s, "2026-11", LocalDate.of(2026, 11, 29))
        eq(2249.14, r.reel); eq(2199.14, r.prev)
        eq(2119.14, Logic.calcSoldes(s, "2026-12", LocalDate.of(2026, 12, 1)).prev)
    }

    @Test fun prochainsPrelevements() {
        val s = St(rec = listOf(
            Rec("r1", "Loyer", 600.0, DEBIT, "Logement & Charges", 1, createdAt = 1),
            Rec("r2", "Box", 30.0, DEBIT, "Factures & Abonnements", 30, createdAt = 1),
            Rec("r3", "Salaire", 1800.0, CREDIT, "Revenus Salaire", 2, createdAt = 1),
            Rec("r4", "EDF", 74.0, DEBIT, "Factures & Abonnements", 15, createdAt = 1),
        ), recDone = mapOf("2026-11" to listOf("r2")), depart = "2026-11")
        val tout = Logic.prochains(s, LocalDate.of(2026, 11, 28))
        assertEquals(listOf("Loyer", "EDF"), tout.filter { it.retard }.map { it.r.libelle })   // passés mais pas cochés
        val p = tout.filter { !it.retard }
        assertEquals(listOf("Loyer"), p.map { it.r.libelle }); assertEquals("2026-12-01", p[0].date)
        assertEquals(listOf("Box", "Loyer"), Logic.prochains(s.copy(recDone = emptyMap()), LocalDate.of(2026, 11, 28)).filter { !it.retard }.map { it.r.libelle })
    }

    @Test fun categoriesPerso() {
        var s = St(tx = listOf(Tx(1, "2026-11-10", "Croquettes", 30.0, "Divers", DEBIT)))
        assertEquals("Cette catégorie existe déjà", Logic.catNomInvalide(s, "Divers"))
        s = Logic.saveCat(s, CatPerso(" Animaux ", DEBIT, "🐶", 2))
        assertEquals("Cette catégorie existe déjà", Logic.catNomInvalide(s, "animaux"))
        assertNull(Logic.catNomInvalide(s, "Animaux", ancien = "Animaux"))
        val j = Json.parse(Json.write(s)); Cats.perso = j.cats
        assertEquals(listOf(CatPerso("Animaux", DEBIT, "🐶", 2)), j.cats)
        assertTrue("Animaux" in Cats.DEP); assertFalse("Animaux" in Cats.REV); assertEquals("🐶", Cats.ico("Animaux"))
        s = s.copy(tx = s.tx + Tx(2, "2026-11-12", "Véto", 60.0, "Animaux", DEBIT), bud = mapOf("Animaux" to 80.0),
            rec = listOf(Rec("r1", "Assurance chien", 12.0, DEBIT, "Animaux", 5)))
        s = Logic.saveCat(s, CatPerso("Chiens", DEBIT, "🐕", 2), ancien = "Animaux")
        assertEquals("Chiens", s.tx[1].categorie); assertEquals("Chiens", s.rec[0].categorie); eq(80.0, s.bud["Chiens"]!!)
        assertEquals(2, Logic.catUsage(s, "Chiens"))
        s = Logic.delCat(s, "Chiens")
        assertTrue(s.cats.isEmpty()); assertEquals("Divers", s.tx[1].categorie); assertEquals("Divers", s.rec[0].categorie); assertNull(s.bud["Chiens"])
        Cats.perso = emptyList()
    }

    @Test fun epargne() {
        var s = Logic.saveEp(St(), Ep("e1", "Livret A"))
        s = Logic.addEpMouv(s, "e1", DEBIT, "2026-11-05", 100.0)
        s = Logic.addEpMouv(s, "e1", CREDIT, "2026-11-20", 30.0)
        s = s.copy(rec = listOf(Rec("r1", "Virement Livret", 50.0, DEBIT, Cats.EPARGNE, 10, debut = "2026-12", epId = "e1")))
        s = Logic.toggleRec(s, "r1", "2026-12")
        assertEquals("e1", s.tx.last().epId)
        eq(120.0, Logic.epSolde(s, "e1")); eq(70.0, Logic.epMois(s, "e1", "2026-11")); eq(50.0, Logic.epMois(s, "e1", "2026-12"))
        assertFalse(Logic.isRevenu(s, s.tx[1]))   // un retrait n'est pas un revenu
        assertEquals(Cats.EPARGNE, s.tx[0].categorie)
        val j = Json.parse(Json.write(s))
        assertEquals(s.ep, j.ep); assertEquals(s.tx, j.tx); assertEquals("e1", j.rec[0].epId)
        s = Logic.delEp(s, "e1")
        assertTrue(s.ep.isEmpty()); assertTrue(s.tx.all { it.epId == null }); assertNull(s.rec[0].epId); eq(0.0, Logic.epTotal(s))
    }

    @Test fun recurrentesEspacees() {
        val r = Rec("r1", "Assurance auto", 360.0, DEBIT, "Transport & Carburant", 10, debut = "2026-11", freq = 6)
        assertTrue(Logic.recOn(r, "2026-11")); assertFalse(Logic.recOn(r, "2026-12")); assertTrue(Logic.recOn(r, "2027-05"))
        assertFalse(Logic.recOn(r, "2026-05")); assertTrue(Logic.recOn(r.copy(freq = 12), "2027-11")); assertFalse(Logic.recOn(r.copy(freq = 12), "2027-05"))
        val j = Json.parse(Json.write(St(rec = listOf(r)))); assertEquals(6, j.rec[0].freq)
        assertEquals(1, Json.parse(Json.write(St(rec = listOf(r.copy(freq = 1))))).rec[0].freq)
    }

    @Test fun notesEtDuplication() {
        val s = St(tx = listOf(Tx(1, "2026-11-03", "Aspirateur", 199.0, "Divers", DEBIT, pointe = true, just = "1_1.jpg", note = "Garantie 2 ans")))
        assertEquals(1, Logic.search(s, "garantie").size)
        assertEquals("Garantie 2 ans", Json.parse(Json.write(s)).tx[0].note)
        val (s2, nid) = Logic.dupTx(s, 1, "2026-11-30")!!
        val c = s2.tx.find { it.id == nid }!!
        assertEquals("2026-11-30", c.date); assertNull(c.pointe); assertNull(c.just); assertEquals("Garantie 2 ans", c.note); eq(199.0, c.montant)
    }

    @Test fun abonnements() {
        var s = St(rec = listOf(Rec("r1", "Netflix", 13.49, DEBIT, "Streaming & Numérique", 19, debut = "2026-09"),
            Rec("r2", "Assurance", 360.0, DEBIT, "Transport & Carburant", 10, debut = "2026-11", freq = 12),
            Rec("r3", "Salaire", 2400.0, CREDIT, "Revenus Salaire", 28)))
        listOf("2026-09", "2026-10", "2026-11").forEach { s = Logic.toggleRec(s, "r1", it) }
        s = Logic.setRecMonth(s, "r1", "2026-09", 10.99)
        val a = Logic.abos(s, "2026-11")
        assertEquals(2, a.size); assertEquals("r2", a[0].r.id); eq(30.0, a[0].parMois)
        val n = a.first { it.r.id == "r1" }; eq(2.5, n.hausse!!); assertEquals("2026-10", n.depuis)
        s = s.copy(rec = s.rec.map { if (it.id == "r1") it.copy(montant = 15.99) else it })
        val n2 = Logic.abos(s, "2026-11").first { it.r.id == "r1" }; eq(2.5, n2.hausse!!); assertNull(n2.depuis)
    }

    @Test fun comparaisonMoisPrecedent() {
        val s = St(tx = listOf(Tx(1, "2026-10-05", "Leclerc", 80.0, "Alimentation", DEBIT), Tx(2, "2026-10-25", "Leclerc", 100.0, "Alimentation", DEBIT),
            Tx(3, "2026-11-04", "Leclerc", 120.0, "Alimentation", DEBIT)))
        val c = Logic.comparMois(s, java.time.LocalDate.parse("2026-11-10"))["Alimentation"]!!
        eq(120.0, c.cur); eq(80.0, c.prev); eq(40.0, c.diff)
    }

    @Test fun exportCsv() {
        val s = St(tx = listOf(Tx(1, "2026-11-03", "Café; croissant", 4.5, "Restaurants & Sorties", DEBIT, carte = false),
            Tx(2, "2026-11-28", "Salaire", 2400.0, "Revenus Salaire", CREDIT), Tx(3, "2026-10-28", "Salaire", 2400.0, "Revenus Salaire", CREDIT)))
        val c = Logic.csv(s, listOf("2026-11"))
        assertTrue(c.startsWith("﻿Date;")); assertTrue(c.contains("03/11/2026;\"Café; croissant\";Restaurants & Sorties;Dépense;-4,50"))
        assertTrue(c.contains(";Résultat;;;2395,50")); assertFalse(c.contains("28/10/2026"))
    }

    @Test fun recurrentesManuelles() {
        var s = St(solde = Solde(1000.0, "2026-11-30"), rec = listOf(Rec("r1", "Loyer", 600.0, DEBIT, "Logement & Charges", 1, createdAt = 1),
            Rec("r2", "Netflix", 13.49, DEBIT, "Streaming & Numérique", 19, createdAt = 1), Rec("r3", "Salaire", 2400.0, CREDIT, "Revenus Salaire", 28, createdAt = 1)))
        val today = java.time.LocalDate.of(2026, 12, 5)
        s = Logic.nouveauJour(s, today)
        assertTrue(s.tx.isEmpty()); assertEquals("2026-12-05", s.lastSeen)
        var so = Logic.calcSoldes(s, "2026-12", today)
        eq(1000.0, so.reel); eq(1000.0 - 600 - 13.49 + 2400, so.prev)      // le loyer pas coché compte dans la fin de mois
        val p = Logic.prochains(s, today)
        assertTrue(p[0].retard); assertEquals("r1", p[0].r.id); assertEquals("2026-12-01", p[0].date)
        s = Logic.toggleRecUser(s, "r1", "2026-12")
        so = Logic.calcSoldes(s, "2026-12", today)
        eq(400.0, so.reel); eq(1000.0 - 600 - 13.49 + 2400, so.prev)         // coché : le solde réel bouge, la fin de mois ne change pas
        assertTrue(Logic.prochains(s, today).none { it.retard })
        s = Logic.toggleRecUser(s, "r1", "2026-12")                          // décoché : de nouveau « à cocher »
        assertTrue(Logic.prochains(s, today).any { it.retard && it.r.id == "r1" })
    }

    @Test fun decocherLeMois() {
        var s = St(rec = listOf(Rec("r1", "Loyer", 600.0, DEBIT, "Logement & Charges", 1), Rec("r2", "Box", 30.0, DEBIT, "Factures & Abonnements", 1)))
        s = Logic.toggleRec(s, "r1", "2026-12"); s = Logic.toggleRec(s, "r2", "2026-12"); s = Logic.toggleRec(s, "r1", "2026-11")
        s = Logic.togglePointe(s, s.tx.first { it.recId == "r2" && it.mois == "2026-12" }.id)
        s = Logic.decocherMois(s, "2026-12")
        assertEquals(listOf("r2"), Logic.done(s, "2026-12")); assertEquals(listOf("r1"), Logic.done(s, "2026-11"))
        assertEquals(2, s.tx.size)
    }

    @Test fun doublonsCarte() {
        val s = St(tx = listOf(
            Tx(1, "2026-12-06", "Mcdo St Paul Les Dax", 36.95, "Restaurants & Sorties", DEBIT),
            Tx(2, "2026-12-07", "MCDO ST PAUL LES DAX", 36.95, "Restaurants & Sorties", DEBIT),   // doublon décalé d'un jour
            Tx(3, "2026-12-03", "Asf Benesse", 4.3, "Transport & Carburant", DEBIT),
            Tx(4, "2026-12-03", "Asf Benesse", 4.3, "Transport & Carburant", DEBIT),              // même jour, même commerçant
            Tx(5, "2026-12-05", "Leclerc", 20.0, "Alimentation", DEBIT),
            Tx(6, "2026-12-07", "Action", 20.0, "Divers", DEBIT),                                // même montant, autre commerçant
            Tx(7, "2026-12-01", "Loyer", 600.0, "Logement & Charges", DEBIT, type = "rec")))
        val L = Logic.carteEnCours(s, "2026-12-09")
        assertEquals(6, L.size)
        val d = Logic.doublonsPossibles(s, L)
        assertEquals(listOf(3L to 4L, 1L to 2L), d.map { it.first.id to it.second.id })
        assertEquals(listOf(1L to 2L), Logic.doublonsPossibles(s, L, setOf("3-4")).map { it.first.id to it.second.id })
    }

    @Test fun carteRecurrentesEtFinDeMois() {
        var s = St(rec = listOf(Rec("g1", "Google One", 2.99, DEBIT, "Divers", 1, carte = true), Rec("l1", "Loyer", 350.0, DEBIT, "Logement & Charges", 1)),
            tx = listOf(Tx(1, "2026-11-26", "Leclerc", 50.0, "Alimentation", DEBIT), Tx(2, "2026-11-27", "Lidl", 60.0, "Alimentation", DEBIT),
                Tx(3, "2026-12-02", "Action", 10.0, "Divers", DEBIT)))
        s = Logic.toggleRec(s, "g1", "2026-12"); s = Logic.toggleRec(s, "l1", "2026-12")
        assertTrue(Logic.isCard(s.tx.first { it.recId == "g1" })); assertFalse(Logic.isCard(s.tx.first { it.recId == "l1" }))
        // décalage 3 jours : l'achat du 27/11 (vendredi) est prélevé fin décembre, celui du 26/11 fin novembre
        assertEquals("2026-12-31", Logic.debitDate("2026-11-27", 3)); assertEquals("2026-11-30", Logic.debitDate("2026-11-26", 3))
        eq(72.99, Logic.encours(s, "2026-12-09"))
        eq(12.99, Logic.encours(s.copy(carteDecal = 0), "2026-12-09"))
        assertEquals(3, Json.parse(Json.write(s)).carteDecal); assertTrue(Json.parse(Json.write(s)).rec[0].carte)
        s = Logic.majCarteRec(s.copy(rec = s.rec.map { if (it.id == "g1") it.copy(carte = false) else it }), "g1")
        assertFalse(Logic.isCard(s.tx.first { it.recId == "g1" }))
    }

    @Test fun remboursementSurCarte() {
        val s = St(tx = listOf(Tx(1, "2026-12-02", "Action", 10.0, "Divers", DEBIT), Tx(2, "2026-12-01", "Google One", 0.79, "Revenus Autres", CREDIT, carte = true),
            Tx(3, "2026-12-01", "Salaire", 2000.0, "Revenus Salaire", CREDIT)))
        eq(9.21, Logic.encours(s, "2026-12-09")); assertEquals(2, Logic.carteEnCours(s, "2026-12-09").size)
    }
}
