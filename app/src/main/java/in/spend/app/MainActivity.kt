package `in`.spend.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import `in`.spend.app.data.Store
import `in`.spend.app.ui.SpendApp
import `in`.spend.app.ui.SpendTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store.get(this)
        setContent { SpendTheme { SpendApp(store) } }
    }
}
