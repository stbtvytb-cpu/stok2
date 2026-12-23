package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String, val description: String) {
    SYSTEM("Ikuti Sistem", "Menyesuaikan tema terang/gelap perangkat"),
    LIGHT("Mode Terang", "Tampilan cerah dan bersih sepanjang waktu"),
    DARK("Mode Gelap", "Nyaman di mata saat pencahayaan redup"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val defaultMinStock: Long = 5L,
    val showLowStockAlerts: Boolean = true,
    val confirmBeforeDelete: Boolean = true,
    val useSackUnit: Boolean = false,
    val sackWeightKg: Int = 25,
    val ownerName: String = "",
    val businessName: String = "",
    val businessRole: String = "Pemilik Usaha",
    val phoneNumber: String = "",
    val businessAddress: String = "",
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readSettings(): AppSettings {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.DARK
        return AppSettings(
            themeMode = theme,
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
            defaultMinStock = prefs.getLong(KEY_DEFAULT_MIN_STOCK, 5L).coerceIn(0L, 1_000_000L),
            showLowStockAlerts = prefs.getBoolean(KEY_SHOW_LOW_STOCK_ALERTS, true),
            confirmBeforeDelete = prefs.getBoolean(KEY_CONFIRM_BEFORE_DELETE, true),
            useSackUnit = prefs.getBoolean(KEY_USE_SACK_UNIT, false),
            sackWeightKg = prefs.getInt(KEY_SACK_WEIGHT_KG, 25).coerceIn(1, 500),
            ownerName = prefs.getString(KEY_OWNER_NAME, "").orEmpty(),
            businessName = prefs.getString(KEY_BUSINESS_NAME, "").orEmpty(),
            businessRole = prefs.getString(KEY_BUSINESS_ROLE, "Pemilik Usaha").orEmpty()
                .ifBlank { "Pemilik Usaha" },
            phoneNumber = prefs.getString(KEY_PHONE_NUMBER, "").orEmpty(),
            businessAddress = prefs.getString(KEY_BUSINESS_ADDRESS, "").orEmpty(),
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setDefaultMinStock(value: Long) {
        val clamped = value.coerceIn(0L, 1_000_000L)
        prefs.edit().putLong(KEY_DEFAULT_MIN_STOCK, clamped).apply()
        _settings.value = _settings.value.copy(defaultMinStock = clamped)
    }

    fun setShowLowStockAlerts(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_LOW_STOCK_ALERTS, enabled).apply()
        _settings.value = _settings.value.copy(showLowStockAlerts = enabled)
    }

    fun setConfirmBeforeDelete(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_BEFORE_DELETE, enabled).apply()
        _settings.value = _settings.value.copy(confirmBeforeDelete = enabled)
    }

    fun setUseSackUnit(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_SACK_UNIT, enabled).apply()
        _settings.value = _settings.value.copy(useSackUnit = enabled)
    }

    fun setSackWeightKg(weightKg: Int) {
        val clamped = weightKg.coerceIn(1, 500)
        prefs.edit().putInt(KEY_SACK_WEIGHT_KG, clamped).apply()
        _settings.value = _settings.value.copy(sackWeightKg = clamped)
    }

    fun updateProfile(
        ownerName: String,
        businessName: String,
        businessRole: String,
        phoneNumber: String,
        businessAddress: String,
    ) {
        val cleanOwner = ownerName.trim()
        val cleanBusiness = businessName.trim()
        val cleanRole = businessRole.trim().ifBlank { "Pemilik Usaha" }
        val cleanPhone = phoneNumber.trim()
        val cleanAddress = businessAddress.trim()
        prefs.edit()
            .putString(KEY_OWNER_NAME, cleanOwner)
            .putString(KEY_BUSINESS_NAME, cleanBusiness)
            .putString(KEY_BUSINESS_ROLE, cleanRole)
            .putString(KEY_PHONE_NUMBER, cleanPhone)
            .putString(KEY_BUSINESS_ADDRESS, cleanAddress)
            .apply()
        _settings.value = _settings.value.copy(
            ownerName = cleanOwner,
            businessName = cleanBusiness,
            businessRole = cleanRole,
            phoneNumber = cleanPhone,
            businessAddress = cleanAddress,
        )
    }

    private companion object {
        const val PREFS_NAME = "stokku_settings_prefs"
        const val KEY_THEME_MODE = "theme_mode_v3"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_DEFAULT_MIN_STOCK = "default_min_stock"
        const val KEY_SHOW_LOW_STOCK_ALERTS = "show_low_stock_alerts"
        const val KEY_CONFIRM_BEFORE_DELETE = "confirm_before_delete"
        const val KEY_USE_SACK_UNIT = "use_sack_unit"
        const val KEY_SACK_WEIGHT_KG = "sack_weight_kg_v2"
        const val KEY_OWNER_NAME = "profile_owner_name"
        const val KEY_BUSINESS_NAME = "profile_business_name"
        const val KEY_BUSINESS_ROLE = "profile_business_role"
        const val KEY_PHONE_NUMBER = "profile_phone_number"
        const val KEY_BUSINESS_ADDRESS = "profile_business_address"
    }
}
