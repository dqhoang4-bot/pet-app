package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.PetStoryDao
import com.pethealth.passport.data.local.dao.ReactionDao
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.Reaction
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StoryRepository(
    private val dao: PetStoryDao,
    private val reactionDao: ReactionDao,
    private val imageStorage: ImageStorage,
    private val imageReferences: ImageReferenceChecker,
    private val transactions: TransactionRunner,
    private val userIdProvider: () -> String,
    private val ownerNameProvider: () -> String,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    val activeStories: Flow<List<PetStory>> = dao.observeAll().map { stories ->
        val now = clock()
        stories.filter { it.expiresAt > now }
            .sortedWith(compareByDescending<PetStory> { it.createdAt }.thenByDescending { it.id })
    }

    suspend fun getStory(id: Long): PetStory? = dao.get(id)

    suspend fun createStory(
        imageUri: String,
        caption: String,
        petName: String = "",
        species: String = "other"
    ): Long {
        require(imageUri.isNotBlank()) { "Story image is required" }
        val actorId = userIdProvider().takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Local user ID is not available")
        val stored = imageStorage.copyToInternal(imageUri)
            ?: throw IllegalStateException("Could not copy story image")
        val now = clock()
        return try {
            transactions.runInTransaction {
                dao.insert(
                    PetStory(
                        authorUserId = actorId,
                        authorName = ownerNameProvider(),
                        petName = petName.trim(),
                        species = species,
                        imageUri = stored,
                        caption = caption.trim(),
                        createdAt = now,
                        expiresAt = now + PetStory.DURATION_MS
                    )
                )
            }
        } catch (t: Throwable) {
            cleanupImageIfUnused(imageStorage, imageReferences, stored)
            throw t
        }
    }

    suspend fun deleteStory(storyId: Long) {
        val story = dao.get(storyId) ?: return
        require(story.authorUserId == userIdProvider()) {
            "Only the author can delete this story"
        }
        transactions.runInTransaction { dao.delete(story) }
        cleanupImageIfUnused(imageStorage, imageReferences, story.imageUri)
    }

    fun reactionCount(storyId: Long): Flow<Int> =
        reactionDao.observeReactionCount(Reaction.TARGET_STORY, storyId)

    suspend fun hasReacted(storyId: Long): Boolean =
        reactionDao.getReaction(Reaction.TARGET_STORY, storyId, userIdProvider()) != null

    suspend fun toggleReaction(storyId: Long): Boolean = transactions.runInTransaction {
        val actorId = userIdProvider()
        val existing = reactionDao.getReaction(Reaction.TARGET_STORY, storyId, actorId)
        if (existing != null) {
            reactionDao.deleteReaction(existing)
            false
        } else {
            reactionDao.insertReaction(
                Reaction(
                    targetType = Reaction.TARGET_STORY,
                    targetId = storyId,
                    userId = actorId,
                    type = Reaction.TYPE_LIKE,
                    createdAt = clock()
                )
            )
            true
        }
    }
}
