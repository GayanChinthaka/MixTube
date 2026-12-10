package com.pokerlanka.mixtube.platform

/** User-selected interface mode for the shared MixTube APK. */
enum class AppUiMode {
    AUTOMATIC,
    MOBILE,
    TV,
    ;

    fun resolve(deviceFormFactor: DeviceFormFactor): AppUiRoot =
        when (this) {
            AUTOMATIC -> if (deviceFormFactor == DeviceFormFactor.TV) AppUiRoot.TV else AppUiRoot.MOBILE
            MOBILE -> AppUiRoot.MOBILE
            TV -> AppUiRoot.TV
        }

    companion object {
        fun fromStorage(value: String?): AppUiMode = entries.firstOrNull { it.name == value } ?: AUTOMATIC
    }
}

/** The UI root rendered by [com.pokerlanka.mixtube.MainActivity]. */
enum class AppUiRoot {
    MOBILE,
    TV,
}
