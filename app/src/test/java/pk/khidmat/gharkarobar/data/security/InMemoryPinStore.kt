package pk.khidmat.gharkarobar.data.security

class InMemoryPinStore : PinStore {
    private var record: PinRecord? = null

    override fun read(): PinRecord? = record

    override fun write(record: PinRecord) {
        this.record = record
    }

    override fun clear() {
        record = null
    }
}
