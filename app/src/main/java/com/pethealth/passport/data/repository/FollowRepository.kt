package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.FollowDao
import com.pethealth.passport.data.local.entity.Follow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class FollowRepository(
    private val dao: FollowDao,
    private val profileRepository: PetProfileRepository,
    private val userIdProvider: () -> String,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    fun followedOwnerIds(): Flow<Set<String>> =
        dao.observeFollowedOwnerIds(userIdProvider()).map { it.toSet() }

    fun followedPetProfileIds(): Flow<Set<Long>> =
        dao.observeFollowedTargetIds(userIdProvider(), Follow.TYPE_PET).map { ids ->
            ids.mapNotNull { it.toLongOrNull() }.toSet()
        }

    fun followedPetNames(): Flow<Set<String>> = combine(
        followedPetProfileIds(),
        profileRepository.profiles
    ) { ids, profiles ->
        profiles.filter { it.id in ids }.map { it.petName }.toSet()
    }

    fun followingTargets(): Flow<List<Follow>> =
        dao.observeFollowing(userIdProvider())

    fun followingCount(userId: String): Flow<Int> =
        dao.observeFollowingCount(userId)

    fun petFollowerCounts(): Flow<Map<Long, Int>> =
        dao.observeTargetIdsByType(Follow.TYPE_PET).map { ids ->
            ids.mapNotNull { it.toLongOrNull() }.groupingBy { it }.eachCount()
        }

    fun followersForOwner(ownerUserId: String): Flow<List<Follow>> =
        dao.observeFollowers(Follow.TYPE_OWNER, ownerUserId)

    fun followerCount(ownerUserId: String): Flow<Int> =
        dao.observeFollowerCount(Follow.TYPE_OWNER, ownerUserId)

    fun petFollowerCount(profileId: Long): Flow<Int> =
        dao.observeFollowerCount(Follow.TYPE_PET, profileId.toString())

    suspend fun isFollowing(ownerUserId: String): Boolean =
        dao.get(userIdProvider(), Follow.TYPE_OWNER, ownerUserId) != null

    suspend fun isFollowingPet(profileId: Long): Boolean =
        dao.get(userIdProvider(), Follow.TYPE_PET, profileId.toString()) != null

    suspend fun toggleFollow(ownerUserId: String): Boolean =
        toggle(Follow.TYPE_OWNER, ownerUserId, ownerUserId, ownerUserId)

    suspend fun togglePetFollow(profileId: Long, ownerUserId: String): Boolean =
        toggle(Follow.TYPE_PET, profileId.toString(), ownerUserId, ownerUserId)

    private suspend fun toggle(
        targetType: String,
        targetId: String,
        ownerUserId: String,
        selfCheckId: String
    ): Boolean {
        val actorId = userIdProvider()
        require(actorId.isNotBlank()) { "Local user ID is not available" }
        require(actorId != selfCheckId) { "You cannot follow yourself" }
        val existing = dao.get(actorId, targetType, targetId)
        return if (existing != null) {
            dao.delete(existing)
            false
        } else {
            dao.insert(
                Follow(
                    followerUserId = actorId,
                    targetType = targetType,
                    targetId = targetId,
                    ownerUserId = ownerUserId,
                    createdAt = clock()
                )
            )
            true
        }
    }
}
