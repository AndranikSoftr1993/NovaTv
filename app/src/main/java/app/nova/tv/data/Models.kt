package app.nova.tv.data

data class Credentials(
    val server: String,
    val username: String,
    val password: String,
    val allowCleartext: Boolean,
) {
    // Never print credentials, even by accident in a crash report.
    override fun toString() = "Credentials(server=<hidden>, username=<hidden>, password=<hidden>)"
}

data class Category(val id: String, val name: String)

data class Channel(
    val streamId: Int,
    val number: Int,
    val name: String,
    val logo: String?,
    val categoryId: String?,
    val epgChannelId: String?,
)

data class Programme(
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
)

data class AccountInfo(
    val status: String,
    val expiresAtMs: Long?,
    val maxConnections: Int?,
    val formats: List<String>,
)

class XtreamException(message: String) : Exception(message)
