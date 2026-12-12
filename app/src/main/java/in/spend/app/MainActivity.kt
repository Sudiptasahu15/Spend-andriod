package `in`.spend.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import `in`.spend.app.data.Store
import `in`.spend.app.ui.SpendApp
import `in`.spend.app.ui.SpendTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = Store.get(this)
        setContent { SpendTheme { SpendApp(store, resumeTick.intValue) } }
    }

    private val resumeTick = androidx.compose.runtime.mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }
}
