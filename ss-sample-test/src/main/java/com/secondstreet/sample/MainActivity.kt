package com.secondstreet.sample

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = column()
        content.text("ss-sample-test", 26f)
        content.text("SDK source: ${getString(R.string.sdk_source)}")
        content.text("Enter a promotion ID or UUID and an optional test server.")
        val promoId = content.field("Promotion ID / UUID", R.id.promo_id, hint = "Enter promotion ID")
        val testServer = content.field("Test server", R.id.test_server, hint = "Optional, e.g. staging")
        content.text("Leave test server empty for production.", 14f)
        content.button("Continue") {
            val id = promoId.text.toString().trim()
            val server = testServer.text.toString().trim()
            when {
                id.isEmpty() -> promoId.error = "Enter a promotion ID or UUID"
                server.isNotEmpty() && !server.matches(Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?")) ->
                    testServer.error = "Enter a server name such as staging"
                else -> startActivity(Intent(this, OptionsActivity::class.java).apply {
                    putExtra(EXTRA_PROMO_ID, id)
                    putExtra(EXTRA_TEST_SERVER, server)
                })
            }
        }
        setContentView(scrollContent(content))
    }
}

internal const val EXTRA_PROMO_ID = "promoId"
internal const val EXTRA_TEST_SERVER = "testServer"
