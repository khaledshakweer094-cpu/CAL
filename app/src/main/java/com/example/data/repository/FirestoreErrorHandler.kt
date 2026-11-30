package com.example.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    val errorInfoJson = JSONObject().apply {
        put("error", (rootError.message ?: rootError.javaClass.simpleName).take(200))
        put("operationType", operationType.value)
        put("path", path?.take(120))
        put("hasAuthUser", currentUser != null)
        put("emailVerified", currentUser?.isEmailVerified ?: false)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", jsonString)
    return jsonString
}
