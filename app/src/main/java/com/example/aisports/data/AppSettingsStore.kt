package com.example.aisports.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val useFrontCamera: Boolean = true,
)

class AppSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val _state = MutableStateFlow(readState())

    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun saveUseFrontCamera(useFrontCamera: Boolean) {
        preferences.edit()
            .putBoolean(KEY_USE_FRONT_CAMERA, useFrontCamera)
            .apply()
        _state.value = _state.value.copy(useFrontCamera = useFrontCamera)
    }

    private fun readState(): AppSettings = AppSettings(
        useFrontCamera = preferences.getBoolean(KEY_USE_FRONT_CAMERA, true),
    )

    private companion object {
        const val PREFERENCES_NAME = "ai_sports_app_settings"
        const val KEY_USE_FRONT_CAMERA = "use_front_camera"
    }
}
