package pk.khidmat.gharkarobar.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        AccountEntity::class,
        ContactEntity::class,
        CategoryEntity::class,
        LedgerTransactionEntity::class,
        ReserveEntity::class,
        ReserveMovementEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun contactDao(): ContactDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun reserveDao(): ReserveDao
    abstract fun reserveMovementDao(): ReserveMovementDao
}
