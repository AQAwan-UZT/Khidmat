package pk.khidmat.gharkarobar.data.local

import androidx.room.TypeConverter
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.model.ReserveMovementKind
import pk.khidmat.gharkarobar.domain.model.TxnKind

class Converters {
    @TypeConverter
    fun bookTypeToString(value: BookType): String = value.name

    @TypeConverter
    fun stringToBookType(value: String): BookType = BookType.valueOf(value)

    @TypeConverter
    fun accountKindToString(value: AccountKind): String = value.name

    @TypeConverter
    fun stringToAccountKind(value: String): AccountKind = AccountKind.valueOf(value)

    @TypeConverter
    fun contactKindToString(value: ContactKind): String = value.name

    @TypeConverter
    fun stringToContactKind(value: String): ContactKind = ContactKind.valueOf(value)

    @TypeConverter
    fun categoryKindToString(value: CategoryKind): String = value.name

    @TypeConverter
    fun stringToCategoryKind(value: String): CategoryKind = CategoryKind.valueOf(value)

    @TypeConverter
    fun txnKindToString(value: TxnKind): String = value.name

    @TypeConverter
    fun stringToTxnKind(value: String): TxnKind = TxnKind.valueOf(value)

    @TypeConverter
    fun reserveKindToString(value: ReserveKind): String = value.name

    @TypeConverter
    fun stringToReserveKind(value: String): ReserveKind = ReserveKind.valueOf(value)

    @TypeConverter
    fun reserveMovementKindToString(value: ReserveMovementKind): String = value.name

    @TypeConverter
    fun stringToReserveMovementKind(value: String): ReserveMovementKind = ReserveMovementKind.valueOf(value)

    @TypeConverter
    fun billRecurrenceToString(value: BillRecurrence): String = value.name

    @TypeConverter
    fun stringToBillRecurrence(value: String): BillRecurrence = BillRecurrence.valueOf(value)
}
