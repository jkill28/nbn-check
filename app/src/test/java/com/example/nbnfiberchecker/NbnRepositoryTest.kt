package com.example.nbnfiberchecker

import com.example.nbnfiberchecker.data.NbnRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NbnRepositoryTest {
    @Test
    fun testSearchAddress() = runBlocking {
        val repo = NbnRepository()
        val result = repo.searchAddress("124 George Street")
        assertTrue("Search should succeed but was $result", result.isSuccess)
        val suggestions = result.getOrNull()
        assertNotNull(suggestions)
        assertFalse("Suggestions should not be empty", suggestions!!.isEmpty())
        println("Found ${suggestions.size} suggestions:")
        suggestions.forEach { println(" - ${it.id}: ${it.formattedAddress}") }
    }

    @Test
    fun testFetchDetails() = runBlocking {
        val repo = NbnRepository()
        val result = repo.fetchNbnDetails("LOC000029214177")
        assertTrue("Details should succeed but was $result", result.isSuccess)
        val detail = result.getOrNull()
        assertNotNull(detail)
        println("Fetched detail: ${detail?.formattedAddress}, techType=${detail?.techType}")
    }

    @Test
    fun testLocIdDirectSearch() = runBlocking {
        val repo = NbnRepository()
        val result = repo.searchAddress("LOC000029214177")
        assertTrue("Direct LOC search should succeed", result.isSuccess)
        val suggestions = result.getOrNull()
        assertNotNull(suggestions)
        assertTrue(suggestions!!.isNotEmpty())
        println("Direct LOC suggestion: ${suggestions[0].formattedAddress}")
    }
}
