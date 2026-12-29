package com.example

import com.example.data.local.FilingEntity
import com.example.data.local.FilingWithDetails
import com.example.data.local.OwnerEntity
import com.example.data.local.TransactionEntity
import com.example.data.remote.FilingsResponse
import com.example.data.remote.NetworkClient
import com.example.domain.model.FilingDomainMapper
import com.example.domain.model.ParseHealthState
import com.example.domain.model.RoleCategory
import com.example.domain.model.RoleClassifier
import com.example.domain.model.RoleTier
import com.example.domain.model.TerminalFormatters
import com.example.domain.model.TransactionCategory
import com.example.domain.model.TransactionClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecMonitorUnitTests {

    @Test
    fun `transaction classifier distinguishes P S G A M F D J and unknown`() {
        val codes = listOf(
            "P" to TransactionCategory.PURCHASE,
            "S" to TransactionCategory.SALE,
            "G" to TransactionCategory.GIFT,
            "A" to TransactionCategory.AWARD,
            "M" to TransactionCategory.OPTION_EXERCISE,
            "F" to TransactionCategory.TAX_WITHHOLDING,
            "D" to TransactionCategory.DISPOSITION_TO_ISSUER,
            "J" to TransactionCategory.OTHER,
            "Z" to TransactionCategory.UNCLASSIFIED
        )

        codes.forEach { (code, expected) ->
            val entity = TransactionEntity(
                id = "acc|nonDerivative|0|2026-12-23|$code|1000|10.0",
                accessionNumber = "acc",
                tableType = "nonDerivative",
                rowOrder = 0,
                security = "Common Stock",
                transactionDate = "2026-12-23",
                code = code,
                codeMeaning = null,
                shares = 1000.0,
                pricePerShare = 10.0,
                estimatedValueUsd = null,
                acquiredDisposed = if (code in listOf("P", "A", "M")) "A" else "D",
                ownershipNature = "D",
                priorityPurchase = code == "P"
            )
            val classified = TransactionClassifier.classify(entity)
            assertEquals(expected, classified.category)
        }
    }

    @Test
    fun `missing price does not fabricate dollar value and gift reports no consideration`() {
        val giftEntity = TransactionEntity(
            id = "acc_gift|nonDerivative|0|2026-12-22|G|35000|",
            accessionNumber = "acc_gift",
            tableType = "nonDerivative",
            rowOrder = 0,
            security = "Common Stock",
            transactionDate = "2026-12-22",
            code = "G",
            codeMeaning = "Gift",
            shares = 35000.0,
            pricePerShare = null,
            estimatedValueUsd = null,
            acquiredDisposed = "D",
            ownershipNature = "D",
            priorityPurchase = false
        )

        val classified = TransactionClassifier.classify(giftEntity)
        assertNull(classified.estimatedValueUsd)
        assertFalse(classified.isPriorityPurchase)
        assertEquals("No consideration reported", classified.valueDisclosureText)
    }

    @Test
    fun `unknown code marked D is never labeled acquisition`() {
        val entity = TransactionEntity(
            id = "acc_unk|nonDerivative|0|2026-12-22|X|500|20.0",
            accessionNumber = "acc_unk",
            tableType = "nonDerivative",
            rowOrder = 0,
            security = "Common Stock",
            transactionDate = "2026-12-22",
            code = "X",
            codeMeaning = null,
            shares = 500.0,
            pricePerShare = 20.0,
            estimatedValueUsd = null,
            acquiredDisposed = "D",
            ownershipNature = "D",
            priorityPurchase = false
        )
        val classified = TransactionClassifier.classify(entity)
        assertEquals("Unclassified disposition", classified.displayLabel)
        assertFalse(classified.isPriorityPurchase)
    }

    @Test
    fun `role classifier assigns tiers accurately and preserves unspecified`() {
        assertEquals(
            RoleCategory.CEO,
            RoleClassifier.classifyCategory("Chief Executive Officer", isDirector = true, isOfficer = true, isTenPercentOwner = false)
        )
        assertEquals(
            RoleCategory.CFO,
            RoleClassifier.classifyCategory("Chief Financial Officer", isDirector = false, isOfficer = true, isTenPercentOwner = false)
        )
        assertEquals(
            RoleCategory.DIRECTOR,
            RoleClassifier.classifyCategory(null, isDirector = true, isOfficer = false, isTenPercentOwner = false)
        )
        assertEquals(
            RoleTier.UNSPECIFIED,
            RoleClassifier.classifyCategory(null, isDirector = false, isOfficer = false, isTenPercentOwner = false).tier
        )
    }

    @Test
    fun `insiders grouper combines multiple filings for same person under one card`() {
        val filing1 = sampleFiling("0001-26-000001", "2026-12-28", "Alex Morgan", "Chief Financial Officer", "P", 25000.0, 42.5)
        val filing2 = sampleFiling("0001-26-000002", "2026-12-24", "Alex Morgan", "Chief Financial Officer", "S", 1000.0, 44.0)

        val insiders = FilingDomainMapper.groupInsiders(listOf(filing1, filing2))
        assertEquals(1, insiders.size)
        assertEquals(2, insiders.first().filingCount)
        assertTrue(insiders.first().hasQualifyingPurchase)
        assertEquals(listOf("P", "S"), insiders.first().transactionCodes)
    }

    @Test
    fun `defensive moshi parsing handles parse_empty and document_error with missing arrays`() {
        val json = """
            {
              "ok": true,
              "apiVersion": 2,
              "filings": [
                {
                  "company": "Apple Inc.",
                  "ticker": "AAPL",
                  "accessionNumber": "0000320193-26-000001",
                  "filingDate": "2026-12-28",
                  "parseStatus": "parse_empty"
                },
                {
                  "company": "NVIDIA Corporation",
                  "ticker": "NVDA",
                  "accessionNumber": "0001045810-26-000002",
                  "filingDate": "2026-12-27",
                  "parseStatus": "document_error",
                  "error": "Timeout fetching XML"
                }
              ],
              "parseIssues": [
                {
                  "ticker": "NVDA",
                  "accessionNumber": "0001045810-26-000002",
                  "status": "document_error",
                  "message": "Timeout fetching XML"
                }
              ]
            }
        """.trimIndent()

        val adapter = NetworkClient.createMoshi().adapter(FilingsResponse::class.java)
        val parsed = adapter.fromJson(json)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.filings?.size)
        assertEquals("parse_empty", parsed.filings?.get(0)?.parseStatus)
        assertNull(parsed.filings?.get(0)?.transactions)
        assertEquals(1, parsed.parseIssues?.size)
    }

    @Test
    fun `currency formatter formats USD accurately without NaN`() {
        assertEquals("$1,062,500", TerminalFormatters.formatUsd(1062500.0))
        assertEquals("$1.06M", TerminalFormatters.formatUsd(1062500.0, compact = true))
        assertEquals("Not available", TerminalFormatters.formatUsd(Double.NaN))
    }

    private fun sampleFiling(
        accession: String,
        filingDate: String,
        ownerName: String,
        title: String,
        code: String,
        shares: Double,
        price: Double
    ) = FilingDomainMapper.toDomain(
        FilingWithDetails(
            filing = FilingEntity(
                accessionNumber = accession,
                ticker = "NVDA",
                companyName = "NVIDIA Corporation",
                cik = "0001045810",
                form = "4",
                filingDate = filingDate,
                reportDate = filingDate,
                ownerName = ownerName,
                officerTitle = title,
                seniorityScore = 98,
                priorityInsider = true,
                tenB5One = false,
                filingUrl = "https://www.sec.gov/Archives/edgar/data/example",
                sourceUrl = null,
                parseStatus = "parsed",
                parseIssueMessage = null,
                rawSummaryJson = null,
                firstSeenAtEpochMs = 1000L,
                lastUpdatedAtEpochMs = 1000L
            ),
            owners = listOf(
                OwnerEntity(
                    id = "$accession|owner|0",
                    accessionNumber = accession,
                    name = ownerName,
                    officerTitle = title,
                    otherText = null,
                    isDirector = false,
                    isOfficer = true,
                    isTenPercentOwner = false,
                    isOther = false,
                    seniorityScore = 98,
                    ownerOrder = 0
                )
            ),
            transactions = listOf(
                TransactionEntity(
                    id = "$accession|nonDerivative|0",
                    accessionNumber = accession,
                    tableType = "nonDerivative",
                    rowOrder = 0,
                    security = "Common Stock",
                    transactionDate = filingDate,
                    code = code,
                    codeMeaning = null,
                    shares = shares,
                    pricePerShare = price,
                    estimatedValueUsd = shares * price,
                    acquiredDisposed = if (code == "P") "A" else "D",
                    ownershipNature = "D",
                    priorityPurchase = code == "P"
                )
            )
        )
    )
}
