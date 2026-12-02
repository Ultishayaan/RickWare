package com.rickroll.watchdog

import android.app.Activity
import android.os.Bundle

/**
 * Invisible bootstrap. Started once with
 * `am start -n com.rickroll.watchdog/.SetupActivity`; no launcher entry exists.
 */
class SetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread {
            try {
                Provisioner(this).provision()
            } finally {
                runOnUiThread { finish() }
            }
        }.start()
    }
}
