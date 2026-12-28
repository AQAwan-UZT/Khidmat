package pk.khidmat.gharkarobar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import pk.khidmat.gharkarobar.ui.theme.KhidmatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KhidmatTheme { }
        }
    }
}
