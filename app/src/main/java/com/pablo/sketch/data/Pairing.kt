package com.pablo.sketch.data

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "sketch_prefs"
private const val KEY_IS_MY_PHONE = "is_my_phone"

private const val DOC_FOR_ME = "to_pablo"
private const val DOC_FOR_HER = "to_lucie"

private const val LABEL_ME = "This is Pablo's phone"
private const val LABEL_HER = "This is Lucie's phone"

object Pairing {
    fun isMyPhone(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_MY_PHONE, true)

    fun setMyPhone(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY_IS_MY_PHONE, value) }
    }

    fun outbox(isMyPhone: Boolean): String = if (isMyPhone) DOC_FOR_HER else DOC_FOR_ME

    fun inbox(isMyPhone: Boolean): String = if (isMyPhone) DOC_FOR_ME else DOC_FOR_HER

    fun buttonLabel(isMyPhone: Boolean): String =
        if (isMyPhone) "$LABEL_ME → Sends to her" else "$LABEL_HER → Sends to Pablo"
}
