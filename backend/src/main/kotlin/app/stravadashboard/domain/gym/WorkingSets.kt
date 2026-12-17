package app.stravadashboard.domain.gym

/** Working sets of a prescription: the whole number before its first times sign ("3 × 8/leg" is 3). */
object WorkingSets {
    private val LEADING_COUNT = Regex("""^\s*(\d+)\s*[×xX]""")

    fun count(prescription: String?): Int? =
        prescription
            ?.let { LEADING_COUNT.find(it) }
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
}
