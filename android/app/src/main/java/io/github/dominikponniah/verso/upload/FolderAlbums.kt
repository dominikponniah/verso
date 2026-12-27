package io.github.dominikponniah.verso.upload

import uniffi.verso_bridge.ApiConnection

private const val CHUNK = 500

/**
 * Puts uploaded photos into the album named after their folder: the person's own album of that name, made where there
 * is none. It only adds. One instance serves one run.
 */
class FolderAlbums(private val api: ApiConnection, private val settings: UploadSettings, private val ledger: Ledger) {
    private var albums: Map<String, String>? = null
    private var own: Map<String, String> = emptyMap()

    /** The person's albums, asked for once: id by id, to see which still exist, and id by name. */
    private suspend fun read() {
        if (albums != null) return
        // An API key may not be allowed to say who it is: then no album is taken over by its name.
        val me = runCatching { api.me().id }.getOrNull()
        val all = api.albums()
        own = all.filter { album -> album.members.any { it.role == "owner" && it.user.id == me } }.associate { it.name to it.id }
        albums = all.associate { it.id to it.name }
    }

    private suspend fun add(folderName: String, items: List<Pair<String, String>>) {
        read()
        var target = settings.album(folderName)?.takeIf { albums.orEmpty().containsKey(it) } ?: own[folderName]
        for (chunk in items.chunked(CHUNK)) {
            val album = target
            if (album == null) {
                val made = api.createAlbum(folderName, null, chunk.map { it.second })
                settings.setAlbum(folderName, made.id)
                albums = albums.orEmpty() + (made.id to folderName)
                target = made.id
                ledger.markAlbumed(chunk.map { it.first })
                continue
            }
            settings.setAlbum(folderName, album)
            val results = api.changeAlbumAssets(album, chunk.map { it.second }, false).associateBy { it.id }
            // Already there, or gone from the server: nothing more to do for either.
            val done = chunk.filter { (_, asset) ->
                val result = results[asset]
                result == null || result.success || result.error == "duplicate" || result.error == "not_found"
            }
            ledger.markAlbumed(done.map { it.first })
        }
    }

    /** Put those of [items] into their albums that the server has and that are not there yet. */
    suspend fun file(items: List<MediaItem>) {
        items.filter { !ledger.isAlbumed(it.key) && ledger.asset(it.key) != null && it.folderName.isNotBlank() }
            .groupBy { it.folderName }
            .forEach { (name, members) -> add(name, members.map { it.key to ledger.asset(it.key)!! }) }
    }
}
