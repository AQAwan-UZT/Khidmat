package pk.khidmat.gharkarobar

import android.app.Application

class KhidmatApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
