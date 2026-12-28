package pk.khidmat.gharkarobar.ui.karobar

import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.money.Money

object ReminderMessageBuilder {
    fun build(customerName: String, balance: Money, language: AppLanguage): String {
        val amount = balance.format()
        return when (language) {
            AppLanguage.ENGLISH ->
                "Assalam-o-Alaikum $customerName, kindly clear your remaining udhaar of $amount. Thank you."
            AppLanguage.ROMAN_URDU ->
                "Assalam-o-Alaikum $customerName, aap ka baqi udhaar $amount hai. Meharbani farma kar clear kar dein. Shukriya."
            AppLanguage.URDU ->
                "السلام علیکم $customerName، آپ کا باقی ادھار $amount ہے۔ مہربانی فرما کر ادا کر دیں۔ شکریہ۔"
        }
    }
}
