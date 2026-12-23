package eu.kanade.tachiyomi

/** Version of the app, for extensions that send it (set when extensions are set up). */
object AppInfo {
    @Volatile
    private var code: Int = 0

    @Volatile
    private var name: String = ""

    fun getVersionCode(): Int = code

    fun getVersionName(): String = name

    internal fun set(versionCode: Int, versionName: String) {
        code = versionCode
        name = versionName
    }
}
