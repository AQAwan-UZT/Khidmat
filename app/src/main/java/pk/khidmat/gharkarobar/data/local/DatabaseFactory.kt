package pk.khidmat.gharkarobar.data.local

import android.content.Context
import androidx.room.Room
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory

object DatabaseFactory {
    private const val DATABASE_NAME = "ghar_karobar.db"

    fun create(context: Context, passphrase: CharArray): AppDatabase {
        try {
            SQLiteDatabase.loadLibs(context)
            val passphraseBytes = passphrase.concatToString().toByteArray(Charsets.UTF_8)
            val factory = SupportFactory(passphraseBytes)
            return Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                .openHelperFactory(factory)
                .build()
        } finally {
            passphrase.fill('\u0000')
        }
    }

    fun createInMemory(context: Context): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(DIRECT_EXECUTOR)
            .setTransactionExecutor(DIRECT_EXECUTOR)
            .build()

    // Executes Room work on the calling thread so tests can advance virtual time
    // deterministically with test dispatchers instead of racing real executors.
    private val DIRECT_EXECUTOR: java.util.concurrent.Executor = java.util.concurrent.Executor { it.run() }
}
