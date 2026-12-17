package dev.career.desk

import java.text.Normalizer
import java.util.Locale

/**
 * Kotlin ports of CareerDesk's application identity + concurrent note merge, and
 * ai-job-search-cn's company alias lookup. See third_party for notices.
 * A fuzzy alias may help search. It can never establish a recipient or a thread.
 */
internal object Integration {
    private val spaces = setOf(
        9, 10, 11, 12, 13, 28, 29, 30, 31, 32, 133, 160, 5760,
        8192, 8193, 8194, 8195, 8196, 8197, 8198, 8199, 8200, 8201, 8202,
        8232, 8233, 8239, 8287, 12288
    )
    fun identity(value: String) = value.filterNot { it.code in spaces }.lowercase(Locale.ROOT)

    private fun distinct(a: String, b: String) = when {
        b.isEmpty() || a == b || a.endsWith("\n$b") -> a
        a.isEmpty() || b.endsWith("\n$a") -> b
        else -> "$a\n$b"
    }

    fun mergeNote(original: String, edited: String, remote: String): String {
        val base = original.trim()
        val draft = edited.trim()
        val saved = remote.trim()
        return when {
            saved == base || draft == saved -> draft
            draft == base -> saved
            saved.startsWith(base) -> distinct(draft, saved.drop(base.length).trim())
            draft.startsWith(base) -> distinct(saved, draft.drop(base.length).trim())
            else -> distinct(draft, saved)
        }
    }

    private val companySuffix = Regex("""(?:股份有限公司|有限责任公司|有限公司|集团|信息技术|科技|网络|\b(?:inc|llc|ltd|corp|corporation|group))$""")
    private val localeSuffix = Regex("""(?<=[\p{L}\p{N}])\(中国\)(?=(?:股份有限公司|有限责任公司|有限公司)?$)""")
    private val nonWord = Regex("""[^\p{L}\p{N}_]+""")

    fun companyKey(value: String): String {
        var key = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT).replace(localeSuffix, "").replace(nonWord, " ").trim()
        while (key.isNotBlank()) {
            val shorter = key.replace(companySuffix, "").trim()
            if (shorter.isEmpty() || shorter == key) break
            key = shorter
        }
        return key
    }

    fun sameListing(a: Job, b: Job): Boolean {
        if (a.id == b.id) return true
        if (a.city != b.city) return false
        val exact = identity(a.company) == identity(b.company) && identity(a.role) == identity(b.role)
        val commonPage = a.url.isNotBlank() && a.url.substringBefore('#') == b.url.substringBefore('#')
        return exact || (commonPage && identity(a.role) == identity(b.role) &&
            companyKey(a.company) == companyKey(b.company))
    }

    // Pay bands adapted for monthly *regular* pay. No annualization of daily stipends.
    fun payBand(low: Int, high: Int, target: IntRange): Int? = when {
        high <= 0 -> null
        low > target.last -> 90
        low >= target.first -> 85
        high >= target.first -> 55
        else -> 25
    }
}
