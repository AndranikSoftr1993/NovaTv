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
    val tvArchive: Boolean = false,
    val archiveDays: Int = 0,
)

data class Programme(
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
    val hasArchive: Boolean = false,
)

data class AccountInfo(
    val status: String,
    val expiresAtMs: Long?,
    val maxConnections: Int?,
    val formats: List<String>,
    val timezone: String?,
)

data class VodItem(
    val id: Int,
    val name: String,
    val poster: String?,
    val rating: String?,
    val categoryId: String?,
    val ext: String,
    val added: Long,
)

data class VodInfo(
    val plot: String,
    val durationSecs: Int,
    val year: String?,
    val genre: String?,
    val backdrop: String?,
)

data class SeriesItem(
    val id: Int,
    val name: String,
    val cover: String?,
    val plot: String,
    val rating: String?,
    val categoryId: String?,
    val year: String?,
)

data class Episode(
    val id: Int,
    val season: Int,
    val number: Int,
    val title: String,
    val ext: String,
    val plot: String,
    val image: String?,
    val durationSecs: Int,
)

data class SeriesInfo(
    val plot: String,
    val backdrop: String?,
    val seasons: Map<Int, List<Episode>>,
)

/** A family member's profile. Each has its own favorites, history, list and progress. */
data class Profile(
    val id: Int,
    val name: String,
    val color: Int,
    val kids: Boolean,
)

class XtreamException(message: String) : Exception(message)
