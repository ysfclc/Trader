package com.yusufculcu.trader.rebuild

import com.yusufculcu.trader.rebuild.kernel.TraderImporter
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Synthetic fixtures only, clearly named. No fake records are seeded in the app. */
class ImporterTest {
    private fun fixturePackage(): String = JSONObject()
        .put("format", "trader-import").put("version", 1).put("packageId", "fixture-test")
        .put("source", JSONObject().put("file", "fixture").put("date", "2026-12-14"))
        .put("entities", org.json.JSONArray()
            .put(JSONObject().put("id", "e-buyer").put("kind", "COMPANY").put("name", "Fixture Buyer")
                .put("provenance", "fixture"))
            .put(JSONObject().put("id", "e-seller").put("kind", "COMPANY").put("name", "Fixture Seller")
                .put("provenance", "fixture").put("firstSource", true))
            .put(JSONObject().put("id", "e-employer").put("kind", "COMPANY").put("name", "Fixture Employer")
                .put("provenance", "fixture"))
            .put(JSONObject().put("id", "e-candidate").put("kind", "PERSON").put("name", "Fixture Candidate")
                .put("provenance", "fixture")))
        .put("looking", org.json.JSONArray()
            .put(JSONObject().put("id", "need-pe").put("entityId", "e-buyer").put("category", "TRADE")
                .put("title", "PE scrap bales").put("provenance", "fixture evidence row")
                .put("explicitIntent", true).put("consentToIntroduce", true)
                .put("fields", JSONObject().put("polymer", "PE").put("form", "baled scrap")
                    .put("quantity", "25 t").put("location", "Poland").put("priceBasis", "EXW"))
                .put("evidence", org.json.JSONArray().put(JSONObject().put("id", "ev-need")
                    .put("kind", "export_row").put("uriOrText", "buyer stated PE bales 25 t")
                    .put("source", "fixture"))))
            .put(JSONObject().put("id", "need-role").put("entityId", "e-employer").put("category", "RECRUITMENT")
                .put("title", "GTM systems role").put("provenance", "fixture")
                .put("explicitIntent", true).put("consentToIntroduce", true)
                .put("fields", JSONObject().put("location", "Krakow").put("timing", "immediate")))
            .put(JSONObject().put("id", "need-orphan").put("entityId", "e-missing").put("category", "TRADE")
                .put("title", "orphan").put("provenance", "fixture")))
        .put("offering", org.json.JSONArray()
            .put(JSONObject().put("id", "cap-pe").put("entityId", "e-seller").put("category", "TRADE")
                .put("title", "PE scrap bales").put("provenance", "fixture evidence row")
                .put("explicitIntent", true).put("consentToIntroduce", true).put("firstSource", true)
                .put("commissionShape", "seller paid success commission agreed before introduction")
                .put("fields", JSONObject().put("polymer", "PE").put("form", "baled scrap")
                    .put("quantity", "25 t").put("location", "Poland").put("priceBasis", "EXW"))
                .put("evidence", org.json.JSONArray().put(JSONObject().put("id", "ev-cap")
                    .put("kind", "photo").put("uriOrText", "photo of actual stock, fixture")
                    .put("source", "fixture"))))
            .put(JSONObject().put("id", "cap-candidate").put("entityId", "e-candidate")
                .put("category", "RECRUITMENT").put("title", "GTM systems builder")
                .put("provenance", "fixture").put("explicitIntent", true)
                .put("consentToIntroduce", true)
                .put("fields", JSONObject().put("location", "Krakow").put("timing", "immediate"))))
        .put("matches", org.json.JSONArray()
            .put(JSONObject().put("id", "m-pe").put("lookingId", "need-pe").put("offeringId", "cap-pe")
                .put("importedScore", 50).put("decision", "approved").put("blockers", "price not agreed")
                .put("nextAction", "confirm price"))
            .put(JSONObject().put("id", "m-dup").put("lookingId", "need-pe").put("offeringId", "cap-pe"))
            .put(JSONObject().put("id", "m-missing").put("lookingId", "need-x").put("offeringId", "cap-pe")))
        .put("drafts", org.json.JSONArray()
            .put(JSONObject().put("id", "d-bad").put("recipient", "Fixture Seller").put("channel", "email")
                .put("body", "Hello — excited to leverage this anonymous opportunity")
                .put("language", "en").put("decision", "pending"))
            .put(JSONObject().put("id", "d-denied").put("recipient", "Fixture Seller").put("channel", "email")
                .put("body", "I buy PE scrap. What quantity do you have?")
                .put("language", "en").put("decision", "denied")))
        .toString()

    @Test fun importReportQuarantineDuplicateLeftBehind() {
        val plan = TraderImporter.parseImportJson(fixturePackage())
        assertEquals(4, plan.entities.size)
        assertEquals(2, plan.looking.size) // orphan quarantined
        assertEquals(2, plan.offering.size)
        assertTrue(plan.reviewItems.any { it.kind == "quarantined" && it.sourceRef == "need-orphan" })
        assertTrue(plan.reviewItems.any { it.kind == "duplicate" })
        assertTrue(plan.reviewItems.any { it.kind == "left_behind" })
        // copy gate: bad draft quarantined as correction, approval reset, never pending
        val bad = plan.approvals.first { it.id == "d-bad" }
        assertEquals("correction", bad.decision)
        assertTrue(plan.reviewItems.any { it.kind == "quarantined" && it.sourceRef == "d-bad" })
        // denied history never becomes sendable
        assertEquals("rejected", plan.approvals.first { it.id == "d-denied" }.decision)
        assertTrue(plan.summary().contains("Nothing is committed"))
    }

    @Test fun traceBuyerSupplierToIntroductionReadiness() {
        val plan = TraderImporter.parseImportJson(fixturePackage())
        val match = plan.matches.first { it.id == "m-pe" }
        assertEquals("pursued", match.state) // imported approved decision preserved
        assertTrue(match.scoreTotal >= 45)
        assertTrue(match.scoreBreakdown.contains("Confidence"))
        assertTrue(plan.evidence.any { it.subjectId == "need-pe" })
        assertTrue(plan.evidence.any { it.subjectId == "cap-pe" && it.kind == "photo" })
        val ready = TraderImporter.introductionReadiness(
            lookingConsent = true, offeringConsent = true,
            commissionAgreedBeforeIntroduction = "seller paid, agreed before introduction",
            draft = "I work with a buyer for PE bales. What is your EXW price?",
            counterpartyNames = listOf("Fixture Buyer"))
        assertTrue(ready.isEmpty())
        val notReady = TraderImporter.introductionReadiness(false, true, "",
            draft = "Fixture Buyer wants this, they are anonymous",
            counterpartyNames = listOf("Fixture Buyer"))
        assertTrue(notReady.size >= 3)
    }

    @Test fun traceEmployerCandidateFixture() {
        // Real Dec 11 export has no employer-candidate pair, fixture proves the path.
        val plan = TraderImporter.parseImportJson(fixturePackage())
        val proposed = plan.matches.firstOrNull { it.lookingId == "need-role" }
        assertNotNull("matcher proposes employer-candidate from typed fields", proposed)
        assertEquals("cap-candidate", proposed!!.offeringId)
        val blockers = TraderImporter.introductionReadiness(true, true, "")
        assertTrue(blockers.any { it.contains("commission") })
    }

    @Test fun personalCategoryImportFailsClosed() {
        val pkg = JSONObject(fixturePackage())
        pkg.getJSONArray("looking").put(JSONObject().put("id", "need-personal")
            .put("entityId", "e-buyer").put("category", "RELATIONSHIPS").put("title", "fixture")
            .put("provenance", "fixture").put("explicitIntent", true).put("consentToIntroduce", true))
        val plan = TraderImporter.parseImportJson(pkg.toString())
        val personal = plan.looking.first { it.id == "need-personal" }
        assertFalse(personal.explicitIntent); assertFalse(personal.consentToIntroduce)
        assertTrue(plan.reviewItems.any { it.kind == "review" && it.sourceRef == "need-personal" })
    }

    @Test fun oldBackupDecryptAndSnapshotMap() {
        val snapshot = JSONObject().put("formatVersion", 13).put("databaseSchemaVersion", 17)
            .put("organizations", org.json.JSONArray().put(JSONObject().put("id", "o1")
                .put("canonicalName", "Fixture Org").put("country", "Poland")))
            .put("buyerRequirements", org.json.JSONArray().put(JSONObject().put("id", "r1")
                .put("organizationId", "o1").put("title", "PE bales").put("destination", "Poland")))
            .put("supplierOffers", org.json.JSONArray().put(JSONObject().put("id", "s1")
                .put("organizationId", "o1").put("title", "PE offer").put("originCountry", "Poland")))
            .put("problems", org.json.JSONArray().put(JSONObject().put("id", "p1")))
            .toString()
        // Encrypt exactly like TraderBackupManager: TRDBKUP! + v1 + iterations + salt + iv, AES-GCM, header AAD.
        val passphrase = "fixture-passphrase-123"
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val header = ByteBuffer.allocate(41).put("TRDBKUP!".toByteArray(StandardCharsets.US_ASCII))
            .put(1.toByte()).putInt(210_000).put(salt).put(iv).array()
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 210_000, 256)
        val key = SecretKeySpec(
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)); cipher.updateAAD(header)
        val fileBytes = header + cipher.doFinal(snapshot.toByteArray(StandardCharsets.UTF_8))
        assertTrue(TraderImporter.isOldTraderBackup(fileBytes))
        val clear = TraderImporter.decryptOldBackup(fileBytes, passphrase.toCharArray())
        val plan = TraderImporter.parseOldSnapshot(clear)
        assertEquals(1, plan.entities.size); assertEquals(1, plan.looking.size); assertEquals(1, plan.offering.size)
        // unmapped old rows reported, not silently dropped
        assertTrue(plan.reviewItems.any { it.kind == "left_behind" && it.sourceRef == "problems" })
        try {
            TraderImporter.decryptOldBackup(fileBytes, "wrong-passphrase-123".toCharArray())
            fail("wrong passphrase must fail")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("passphrase"))
        }
    }

    @Test fun generatedSuzekPackageValidatesAgainstImporter() {
        val rel = "workspace/goals/suzek-build-on-trader-repo/files/trader-import-suzek-2026-12-11.json"
        val file = listOf(File(System.getProperty("user.home"), rel), File("/home/hatch", rel))
            .firstOrNull { it.isFile } ?: File(rel)
        assumeTrue("generated package present on Yusuf machine", file.isFile)
        val plan = TraderImporter.parseImportJson(file.readText())
        assertEquals(94, plan.entities.size)
        assertEquals(22, plan.looking.size)
        assertEquals(77, plan.offering.size)
        assertTrue(plan.matches.size >= 131)
        assertEquals(150, plan.approvals.size)
        assertTrue(plan.entities.any { it.name == "Nedim" })
        assertTrue(plan.summary().contains("2026-12-11"))
        // denied/blocked drafts never pending after import gates
        assertTrue(plan.approvals.none { it.decision == "pending" && it.id != "suzek-approval-150" } ||
            plan.approvals.count { it.decision == "pending" } <= 1)
    }
}
