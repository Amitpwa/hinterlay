package com.hinterlay.app.cloud

import android.content.Context
import android.telephony.TelephonyManager
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * When a festival look is offered: from [before] days ahead of the day until [after] days past it.
 * Festivals that follow the moon only name the [year] their date was checked for, so a wrong date is never shown.
 */
class Season(
    private val month: Int, private val day: Int,
    private val before: Int, private val after: Int = 1,
    private val year: Int? = null,
    /** Only in these countries (ISO codes), or everywhere when null. */
    private val countries: Set<String>? = null,
    /** Out of season the look moves to the end of the list instead of leaving it. */
    val keep: Boolean = false,
) {
    /** Days until the festival (negative just after it) while it is in season in [country], otherwise null. */
    fun daysUntil(today: LocalDate, country: String): Long? {
        if (countries != null && country !in countries) return null
        return (today.year..today.year + 1).filter { year == null || it == year }
            .map { ChronoUnit.DAYS.between(today, LocalDate.of(it, month, day)) }
            .firstOrNull { it in -after..before }
    }

    companion object {
        private val EID = setOf("IN", "PK", "BD", "ID", "MY", "TR", "EG", "SA", "AE", "TN", "LY", "PS", "JO", "IQ", "MA", "DZ", "NG")

        // The looks say "2027", so they only lead for that New Year.
        val NEW_YEAR = Season(1, 1, before = 17, after = 9, year = 2027, keep = true)
        val SANKRANTI = Season(1, 14, before = 7, countries = setOf("IN"))
        val REPUBLIC_DAY = Season(1, 26, before = 14, after = 0, countries = setOf("IN"))
        val VALENTINE = Season(2, 14, before = 14, after = 0)
        val EID_2027 = Season(3, 10, before = 9, after = 2, year = 2027, countries = EID)
        // 22 or 23 March depending on the calendar used: both are inside the window.
        val HOLI_2027 = Season(3, 22, before = 11, after = 1, year = 2027, countries = setOf("IN", "NP"))

        /** In-season looks first, the nearest festival leading; then everything without a season; then kept ones out of season. */
        fun arrange(all: List<Inspiration>, today: LocalDate, country: String): List<Inspiration> {
            val days = all.associateWith { it.season?.daysUntil(today, country) }
            val now = all.filter { days[it] != null }.sortedBy { val d = days.getValue(it)!!; if (d >= 0) d else 100 - d }
            return now + all.filter { it.season == null } + all.filter { it.season?.keep == true && days[it] == null }
        }

        /** Where the phone is used: the SIM's country, or the phone's region setting without a SIM. Stays on the phone. */
        fun country(context: Context): String {
            val sim = runCatching { context.getSystemService(TelephonyManager::class.java)?.simCountryIso }.getOrNull()
            return (sim?.ifBlank { null } ?: Locale.getDefault().country).uppercase(Locale.ROOT)
        }
    }
}
