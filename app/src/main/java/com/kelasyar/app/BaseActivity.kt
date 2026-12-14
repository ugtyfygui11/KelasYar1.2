package com.kelasyar.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Applies the colour theme the person picked before the screen is built. */
abstract class BaseActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(Prefs.themeRes(this))
        super.onCreate(savedInstanceState)
    }
}
