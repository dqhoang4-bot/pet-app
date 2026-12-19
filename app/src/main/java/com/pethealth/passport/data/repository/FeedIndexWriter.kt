package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.FeedDao
import com.pethealth.passport.data.local.entity.FeedItem

interface FeedIndexWriter {
    suspend fun index(type: String, sourceId: Long, createdAt: Long)
    suspend fun remove(type: String, sourceId: Long)
}

object NoOpFeedIndexWriter : FeedIndexWriter {
    override suspend fun index(type: String, sourceId: Long, createdAt: Long) = Unit
    override suspend fun remove(type: String, sourceId: Long) = Unit
}

class RoomFeedIndexWriter(private val dao: FeedDao) : FeedIndexWriter {
    override suspend fun index(type: String, sourceId: Long, createdAt: Long) {
        dao.insertIgnore(
            FeedItem(
                type = type,
                sourceId = sourceId,
                createdAt = createdAt,
                updatedAt = createdAt
            )
        )
    }

    override suspend fun remove(type: String, sourceId: Long) {
        dao.deleteBySource(type, sourceId)
    }
}
