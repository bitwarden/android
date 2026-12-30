package com.bitwarden.core.data.repository.util

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.math.sign

class SpecialCharWithPrecedenceComparatorTest {

    private lateinit var defaultLocale: Locale

    @BeforeEach
    fun setup() {
        defaultLocale = Locale.getDefault()
    }

    @AfterEach
    fun tearDown() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `Sorting with comparator should return expected result of sorted string`() {
        val unsortedList = listOf(
            "__Za",
            "z",
            "___",
            "1a3",
            "aBc",
            "__a",
            "__A",
            "__a",
            "__4",
            "Z",
            "__3",
            "Abc",
        )
        val expectedSortedList = listOf(
            "___",
            "__3",
            "__4",
            "__a",
            "__a",
            "__A",
            "__Za",
            "1a3",
            "aBc",
            "Abc",
            "z",
            "Z",
        )

        assertEquals(
            expectedSortedList,
            unsortedList.sortedWith(SpecialCharWithPrecedenceComparator),
        )
    }

    @Test
    fun `comparator should return consistent values across locales`() {
        val unsortedList = listOf("i", "z", "j")
        val sortedList = listOf("i", "j", "z")
        val locales = listOf(
            Locale.forLanguageTag("tr-TR"),
            Locale.US,
        )

        locales.forEach { locale ->
            Locale.setDefault(locale)
            assertEquals(
                sortedList,
                unsortedList.sortedWith(SpecialCharWithPrecedenceComparator),
            )
        }
    }

    @Test
    fun `comparator should order letters that are equal ignoring case the same way`() {
        // Each pair is equal ignoring case, so both chars must compare the same way against
        // every other string.
        val equalIgnoringCase = listOf(
            "I" to "\u0130", // Latin capital I with dot above
            "K" to "\u212A", // Kelvin sign
            "\u00C5" to "\u212B", // Angstrom sign
            "\u03A9" to "\u2126", // Ohm sign
            "\u0398" to "\u03F4", // Greek capital theta symbol
        )
        val others = listOf("a", "J", "L", "Z", "\u00B5", "\u037B", "\u03C9")

        equalIgnoringCase.forEach { (str1, str2) ->
            assertEquals(0, SpecialCharWithPrecedenceComparator.compare(str1, str2))
            others.forEach { other ->
                assertEquals(
                    SpecialCharWithPrecedenceComparator.compare(str1, other).sign,
                    SpecialCharWithPrecedenceComparator.compare(str2, other).sign,
                    "$str1 and $str2 compare differently against $other",
                )
            }
        }
    }

    @Test
    fun `Sorting with comparator should not throw for letters that are equal ignoring case`() {
        // "I" and "\u0130" are equal ignoring case, so they must both sort before "J". When they
        // didn't, the comparator was not transitive and TimSort threw an
        // IllegalArgumentException for this list.
        val unsortedList = List(32) { listOf("I", "\u0130", "J")[(it + it / 3) % 3] }

        val sortedList = unsortedList.sortedWith(SpecialCharWithPrecedenceComparator)

        assertEquals(unsortedList.count { it == "J" }, sortedList.takeLastWhile { it == "J" }.size)
        sortedList.zipWithNext().forEach { (str1, str2) ->
            assertTrue(SpecialCharWithPrecedenceComparator.compare(str1, str2) <= 0)
        }
    }
}
