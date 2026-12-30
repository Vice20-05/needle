package app.needle.player.data

import app.needle.player.library.Song
import kotlinx.coroutines.CancellationException

data class DeleteResult(val deleted: Int, val failed: Int)

class Deleter(
    private val source: SongSource,
    private val repository: Repository,
    private val removeFromQueue: (Set<String>) -> Unit,
) {
    /** Call with the answer from Android's own "delete?" window. Looks for itself what is really gone. */
    suspend fun finish(songs: List<Song>, approved: Boolean): DeleteResult {
        if (!approved) return DeleteResult(0, 0)
        val left = try {
            source.read().map { it.key }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return DeleteResult(0, songs.size)
        }
        val gone = songs.map { it.key }.filter { it !in left }.toSet()
        if (gone.isNotEmpty()) {
            removeFromQueue(gone)
            repository.forget(gone)
        }
        return DeleteResult(gone.size, songs.size - gone.size)
    }
}
