package app.stravadashboard.domain.gym

/** The muscle group of an exercise, from keywords at the start of a word in its name (feature 036). */
object MuscleGroups {
    // Checked in this order, so "Jump squat" is Plyo and "Single-leg calf raise" is Calf.
    private val KEYWORDS: List<Pair<MuscleGroup, Regex>> =
        listOf(
            MuscleGroup.PLYO to listOf("pogo", "hop", "jump", "bound", "plyo"),
            MuscleGroup.CALF to listOf("calf", "calves", "soleus", "heel raise"),
            MuscleGroup.LEGS to
                listOf(
                    "squat",
                    "lunge",
                    "leg press",
                    "deadlift",
                    "rdl",
                    "step-up",
                    "step up",
                    "hip thrust",
                    "glute",
                    "bridge",
                    "hamstring",
                    "nordic",
                    "leg curl",
                    "leg extension",
                ),
            // The At home tab is core work: front, side and Copenhagen planks.
            MuscleGroup.CORE to listOf("plank", "core", "dead bug", "bird dog", "pallof", "crunch", "sit-up"),
        ).map { (group, words) ->
            group to Regex("""\b(${words.joinToString("|") { Regex.escape(it) }})""", RegexOption.IGNORE_CASE)
        }

    fun classify(name: String): MuscleGroup =
        KEYWORDS.firstOrNull { (_, keywords) -> keywords.containsMatchIn(name) }?.first ?: MuscleGroup.OTHER

    /** A row in a "Warm-up" block ("Warm up", "WARMUP drills") is a warm-up row and never counts. */
    fun isWarmUp(block: String): Boolean = lettersOnly(block).startsWith("warmup")
}
