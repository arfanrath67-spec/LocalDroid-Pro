package id.localdroid.pro.security

/**
 * JNI self-test packaged in the APK.
 *
 * This is not a pairing API: it accepts no user PIN, exports no session key,
 * creates no peer session, and never opens a network connection.
 */
internal object OpaqueBridge {
    private var loadError: String? = null

    val isLibraryLoaded: Boolean

    init {
        var loaded = false
        try {
            System.loadLibrary("localdroid_opaque_jni")
            loaded = true
        } catch (error: UnsatisfiedLinkError) {
            loadError = error.message ?: "Native library could not be loaded"
        } catch (error: SecurityException) {
            loadError = error.message ?: "Native library loading was blocked"
        }
        isLibraryLoaded = loaded
    }

    private external fun nativeOpaqueSelfTest(): Boolean

    fun runSelfTest(): Result<Boolean> {
        if (!isLibraryLoaded) {
            return Result.failure(IllegalStateException(loadError ?: "Native library unavailable"))
        }
        return runCatching { nativeOpaqueSelfTest() }
    }
}
