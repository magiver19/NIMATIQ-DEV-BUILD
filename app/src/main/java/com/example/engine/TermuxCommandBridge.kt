package com.example.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal data class TermuxCommandResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val error: String = ""
)

/** Process-local rendezvous for the explicit PendingIntent result callback from Termux. */
internal object TermuxCommandCallbacks {
    private val pending = ConcurrentHashMap<String, CompletableDeferred<TermuxCommandResult>>()

    fun create(): Pair<String, CompletableDeferred<TermuxCommandResult>> {
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<TermuxCommandResult>()
        pending[id] = deferred
        return id to deferred
    }

    fun deliver(id: String?, intent: Intent) {
        if (id.isNullOrBlank()) return
        val deferred = pending.remove(id) ?: return
        val result = intent.getBundleExtra(RESULT_BUNDLE_KEY)
        val stdout = result?.getString("stdout").orEmpty()
        val stderr = result?.getString("stderr").orEmpty()
        val exitCode = result?.getInt("exitCode", 1) ?: 1
        val error = result?.getString("errmsg").orEmpty()
        deferred.complete(TermuxCommandResult(stdout, stderr, exitCode, error))
    }

    fun remove(id: String) {
        pending.remove(id)?.cancel()
    }

    const val CALLBACK_ID_KEY = "nimatiq.termux.execution_id"
    const val RESULT_BUNDLE_KEY = "result"
}

class TermuxCommandResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TermuxCommandCallbacks.deliver(
            id = intent.getStringExtra(TermuxCommandCallbacks.CALLBACK_ID_KEY),
            intent = intent
        )
    }
}
