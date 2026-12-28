package pk.khidmat.gharkarobar.domain.model

enum class AppLanguage(val tag: String, val isRtl: Boolean) {
    ENGLISH("en", false),
    ROMAN_URDU("roman", false),
    URDU("ur", true);

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}
