package com.obak.ai.persona

import android.content.Context

class PersonaPrefs(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("obak_persona", Context.MODE_PRIVATE)

    fun getStyle(): PersonaStyle =
        PersonaStyle.fromKey(prefs.getString(KEY_STYLE, null))

    fun setStyle(style: PersonaStyle) {
        prefs.edit().putString(KEY_STYLE, style.key).apply()
    }

    fun getUserName(): String? = prefs.getString(KEY_NAME, null)

    fun setUserName(name: String) {
        prefs.edit().putString(KEY_NAME, name).apply()
    }

    private companion object {
        const val KEY_STYLE = "style"
        const val KEY_NAME = "user_name"
    }
}