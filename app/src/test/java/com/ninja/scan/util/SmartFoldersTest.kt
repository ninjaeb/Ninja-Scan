package com.ninja.scan.util

import com.ninja.scan.util.SmartFolders.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartFoldersTest {

    @Test fun groupsUntaggedDocumentsByDetectedType() {
        val plan = SmartFolders.plan(
            listOf(
                Candidate(1, "TAX INVOICE\nShopee Malaysia", false),
                Candidate(2, "Receipt\nTesco", false),
                Candidate(3, "Invoice no. 2231\nAcme", false),
            )
        )
        assertEquals(listOf("Invoice", "Receipt"), plan.keys.toList()) // biggest folder first
        assertEquals(listOf(1L, 3L), plan["Invoice"])
        assertEquals(listOf(2L), plan["Receipt"])
    }

    @Test fun leavesTaggedAndUnclearDocumentsAlone() {
        val plan = SmartFolders.plan(
            listOf(
                Candidate(1, "Invoice", hasTags = true),
                Candidate(2, "Just a photo of a cat", false),
                Candidate(3, "", false),
            )
        )
        assertTrue(plan.isEmpty())
    }

    @Test fun recognisesMalayAndChineseKeywords() {
        val plan = SmartFolders.plan(
            listOf(Candidate(1, "RESIT JUALAN", false), Candidate(2, "发票\n某某公司", false))
        )
        assertEquals(listOf(2L), plan["Invoice"])
        assertEquals(listOf(1L), plan["Receipt"])
    }

    @Test fun equalSizedFoldersAreOrderedByName() {
        val plan = SmartFolders.plan(listOf(Candidate(1, "Receipt", false), Candidate(2, "Contract", false)))
        assertEquals(listOf("Contract", "Receipt"), plan.keys.toList())
    }
}
