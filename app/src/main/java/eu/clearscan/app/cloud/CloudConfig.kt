package eu.clearscan.app.cloud

/** In the order in which they are offered. */
enum class CloudService(val title: String) {
    KOOFR("Koofr"),
    GOOGLE_DRIVE("Google Drive"),
    DROPBOX("Dropbox"),
}

/**
 * How clearscan is registered with the services; the owner has a guide for all clear apps.
 * A service without its registration is not offered.
 */
data class CloudConfig(
    val koofrClientId: String = "",
    /** Not a secret in fact: Koofr has no PKCE and lets public apps carry it. */
    val koofrClientSecret: String = "",
    val dropboxAppKey: String = "",
    /** Google knows the app by its package and signing key, so there is no id to put here. */
    val googleRegistered: Boolean = false,
) {
    val services: List<CloudService>
        get() = CloudService.entries.filter {
            when (it) {
                CloudService.KOOFR -> koofrClientId.isNotEmpty() && koofrClientSecret.isNotEmpty()
                CloudService.GOOGLE_DRIVE -> googleRegistered
                CloudService.DROPBOX -> dropboxAppKey.isNotEmpty()
            }
        }

    companion object {
        val REGISTERED = CloudConfig(
            koofrClientId = "5P3Y3DRJI7XCZVXDESC7L7VECUUWOVZZ",
            koofrClientSecret = "CKT4GYXKYDQHQ4DHE2PFD4WMAUHUFSWDKL7W7AEMHYEGCAZPHPQD47WCAZWK6GEL",
            dropboxAppKey = "ch3bitfg9rm7qhb",
            googleRegistered = true,
        )
    }
}
