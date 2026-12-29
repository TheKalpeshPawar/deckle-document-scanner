package com.thekalpeshpawar.documentscanner.core.drive.auth

import java.util.Properties

/** Registration of the Desktop app at Google. */
class GoogleClient(
    /** Client id, for example `"1234-abc.apps.googleusercontent.com"`. */
    val id: String,
    /** Client secret, or an empty text. */
    val secret: String,
) {
    companion object {
        /** The client this build was made with, or null when it was built without one. */
        fun ofThisBuild(): GoogleClient? {
            val properties = Properties()
            GoogleClient::class.java.getResourceAsStream("/google-client.properties")?.use(properties::load)
            val id = properties.getProperty("id").orEmpty()
            return if (id.isBlank()) null else GoogleClient(id, properties.getProperty("secret").orEmpty())
        }
    }
}
