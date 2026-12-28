package pk.khidmat.gharkarobar.ui.i18n

import pk.khidmat.gharkarobar.domain.model.AppLanguage

class MissingStringException(key: UiTextKey, language: AppLanguage) :
    IllegalStateException("Missing string for key=$key language=${language.tag}")

enum class UiTextKey {
    APP_NAME,
    GHAR,
    KAROBAR,
    KHARCH_KE_LIYE_BACHA,
    TODAY_SALES,
    CASH_RECEIVED,
    UDHAAR_REMAINING,
    ENABLE_DRIVE_BACKUP,
    DRIVE_PRIVACY_DISCLOSURE,
    MANUAL_BACKUP_WARNING,
    SAVE,
    CANCEL,
    CONTINUE,
    BACK,
    RETRY,
    OK,
    DELETE,
    EDIT,
    DONE,
    AMOUNT,
    DATE,
    NOTE,
    SEARCH,
    EMPTY_TITLE,
    EMPTY_MESSAGE,
    ERROR_GENERIC,
    REQUIRED_FIELD,
    INVALID_AMOUNT,
    CONFIRM,
    DISMISS,
}

class UiStrings(
    val language: AppLanguage,
    private val strings: Map<UiTextKey, String> = builtIn(language),
) {
    operator fun get(key: UiTextKey): String =
        strings[key] ?: throw MissingStringException(key, language)

    companion object {
        private fun builtIn(language: AppLanguage): Map<UiTextKey, String> = when (language) {
            AppLanguage.ENGLISH -> english
            AppLanguage.ROMAN_URDU -> romanUrdu
            AppLanguage.URDU -> urdu
        }

        private val english: Map<UiTextKey, String> = mapOf(
            UiTextKey.APP_NAME to "Ghar aur Karobar",
            UiTextKey.GHAR to "Ghar",
            UiTextKey.KAROBAR to "Karobar",
            UiTextKey.KHARCH_KE_LIYE_BACHA to "Left to spend",
            UiTextKey.TODAY_SALES to "Today's sales",
            UiTextKey.CASH_RECEIVED to "Cash received",
            UiTextKey.UDHAAR_REMAINING to "Udhaar remaining",
            UiTextKey.ENABLE_DRIVE_BACKUP to "Back up with Google Drive",
            UiTextKey.DRIVE_PRIVACY_DISCLOSURE to "Google Drive backup is protected by your Google account. It is not end-to-end encrypted by this app.",
            UiTextKey.MANUAL_BACKUP_WARNING to "If you forget this backup password, the backup file cannot be opened.",
            UiTextKey.SAVE to "Save",
            UiTextKey.CANCEL to "Cancel",
            UiTextKey.CONTINUE to "Continue",
            UiTextKey.BACK to "Back",
            UiTextKey.RETRY to "Try again",
            UiTextKey.OK to "OK",
            UiTextKey.DELETE to "Delete",
            UiTextKey.EDIT to "Edit",
            UiTextKey.DONE to "Done",
            UiTextKey.AMOUNT to "Amount",
            UiTextKey.DATE to "Date",
            UiTextKey.NOTE to "Note",
            UiTextKey.SEARCH to "Search",
            UiTextKey.EMPTY_TITLE to "Nothing here yet",
            UiTextKey.EMPTY_MESSAGE to "Add your first entry to get started.",
            UiTextKey.ERROR_GENERIC to "Something went wrong. Please try again.",
            UiTextKey.REQUIRED_FIELD to "This is needed.",
            UiTextKey.INVALID_AMOUNT to "Enter a valid amount.",
            UiTextKey.CONFIRM to "Confirm",
            UiTextKey.DISMISS to "Not now",
        )

        private val romanUrdu: Map<UiTextKey, String> = mapOf(
            UiTextKey.APP_NAME to "Ghar aur Karobar",
            UiTextKey.GHAR to "Ghar",
            UiTextKey.KAROBAR to "Karobar",
            UiTextKey.KHARCH_KE_LIYE_BACHA to "Kharch ke liye bacha",
            UiTextKey.TODAY_SALES to "Aaj ki sale",
            UiTextKey.CASH_RECEIVED to "Cash received",
            UiTextKey.UDHAAR_REMAINING to "Udhaar baqi",
            UiTextKey.ENABLE_DRIVE_BACKUP to "Google Drive se backup karein",
            UiTextKey.DRIVE_PRIVACY_DISCLOSURE to "Google Drive backup aap ke Google account se mehfooz hota hai. Ye app ise end-to-end encrypt nahi karti.",
            UiTextKey.MANUAL_BACKUP_WARNING to "Agar ye backup password bhool gaye to backup file khul nahi sakegi.",
            UiTextKey.SAVE to "Save karein",
            UiTextKey.CANCEL to "Cancel karein",
            UiTextKey.CONTINUE to "Aage barhein",
            UiTextKey.BACK to "Wapas",
            UiTextKey.RETRY to "Dobara koshish karein",
            UiTextKey.OK to "Theek hai",
            UiTextKey.DELETE to "Delete karein",
            UiTextKey.EDIT to "Badlein",
            UiTextKey.DONE to "Ho gaya",
            UiTextKey.AMOUNT to "Raqam",
            UiTextKey.DATE to "Tareekh",
            UiTextKey.NOTE to "Note",
            UiTextKey.SEARCH to "Talaash karein",
            UiTextKey.EMPTY_TITLE to "Abhi kuch nahi hai",
            UiTextKey.EMPTY_MESSAGE to "Shuru karne ke liye pehli entry add karein.",
            UiTextKey.ERROR_GENERIC to "Kuch masla ho gaya. Dobara koshish karein.",
            UiTextKey.REQUIRED_FIELD to "Ye zaroori hai.",
            UiTextKey.INVALID_AMOUNT to "Sahi raqam likhein.",
            UiTextKey.CONFIRM to "Pakka karein",
            UiTextKey.DISMISS to "Abhi nahi",
        )

        private val urdu: Map<UiTextKey, String> = mapOf(
            UiTextKey.APP_NAME to "گھر اور کاروبار",
            UiTextKey.GHAR to "گھر",
            UiTextKey.KAROBAR to "کاروبار",
            UiTextKey.KHARCH_KE_LIYE_BACHA to "خرچ کے لیے بچا",
            UiTextKey.TODAY_SALES to "آج کی فروخت",
            UiTextKey.CASH_RECEIVED to "نقد موصول",
            UiTextKey.UDHAAR_REMAINING to "ادھار باقی",
            UiTextKey.ENABLE_DRIVE_BACKUP to "گوگل ڈرائیو سے بیک اپ کریں",
            UiTextKey.DRIVE_PRIVACY_DISCLOSURE to "گوگل ڈرائیو بیک اپ آپ کے گوگل اکاؤنٹ سے محفوظ ہوتا ہے۔ یہ ایپ اسے اینڈ ٹو اینڈ انکرپٹ نہیں کرتی۔",
            UiTextKey.MANUAL_BACKUP_WARNING to "اگر یہ بیک اپ پاس ورڈ بھول گئے تو بیک اپ فائل نہیں کھل سکے گی۔",
            UiTextKey.SAVE to "محفوظ کریں",
            UiTextKey.CANCEL to "منسوخ کریں",
            UiTextKey.CONTINUE to "آگے بڑھیں",
            UiTextKey.BACK to "واپس",
            UiTextKey.RETRY to "دوبارہ کوشش کریں",
            UiTextKey.OK to "ٹھیک ہے",
            UiTextKey.DELETE to "حذف کریں",
            UiTextKey.EDIT to "بدلیں",
            UiTextKey.DONE to "ہو گیا",
            UiTextKey.AMOUNT to "رقم",
            UiTextKey.DATE to "تاریخ",
            UiTextKey.NOTE to "نوٹ",
            UiTextKey.SEARCH to "تلاش کریں",
            UiTextKey.EMPTY_TITLE to "ابھی کچھ نہیں ہے",
            UiTextKey.EMPTY_MESSAGE to "شروع کرنے کے لیے پہلی اندراج شامل کریں۔",
            UiTextKey.ERROR_GENERIC to "کچھ مسئلہ ہو گیا۔ دوبارہ کوشش کریں۔",
            UiTextKey.REQUIRED_FIELD to "یہ ضروری ہے۔",
            UiTextKey.INVALID_AMOUNT to "درست رقم لکھیں۔",
            UiTextKey.CONFIRM to "پکا کریں",
            UiTextKey.DISMISS to "ابھی نہیں",
        )
    }
}
