package com.basketplaybook.data

import com.basketplaybook.model.Play
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Podsumowanie zagrywki na liście (bez dekodowania całego JSON-a). */
data class PlaySummary(
    val id: Long,
    val name: String,
    val stepCount: Int,
    val playerCount: Int,
    val updatedAt: Long,
)

class PlayRepository(private val dao: PlayDao) {

    fun observeSummaries(): Flow<List<PlaySummary>> = dao.observeAll().map { list ->
        list.map { PlaySummary(it.id, it.name, it.stepCount, it.playerCount, it.updatedAt) }
    }

    suspend fun get(id: Long): Play? = dao.getById(id)?.toPlay()

    /** Zapisuje zagrywkę i zwraca jej id (nowe dla nowej zagrywki). */
    suspend fun save(play: Play): Long {
        val now = System.currentTimeMillis()
        val entity = PlayEntity(
            id = play.id,
            name = play.name,
            dataJson = PlayJson.encode(play.data),
            stepCount = play.data.steps.count { it.moves.isNotEmpty() },
            playerCount = play.data.players.size,
            createdAt = if (play.id == 0L) now else play.createdAt,
            updatedAt = now,
        )
        val result = dao.upsert(entity)
        // @Upsert zwraca -1, gdy wiersz został zaktualizowany.
        return if (play.id != 0L) play.id else result
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun count(): Int = dao.count()

    private fun PlayEntity.toPlay() = Play(id, name, PlayJson.decode(dataJson), createdAt, updatedAt)
}
