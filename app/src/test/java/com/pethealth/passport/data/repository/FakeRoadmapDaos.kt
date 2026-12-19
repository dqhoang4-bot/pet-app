package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.FollowDao
import com.pethealth.passport.data.local.dao.PetProfileDao
import com.pethealth.passport.data.local.dao.PetStoryDao
import com.pethealth.passport.data.local.dao.QuickStatusDao
import com.pethealth.passport.data.local.entity.Follow
import com.pethealth.passport.data.local.entity.PetProfile
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.QuickStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeQuickStatusDao : QuickStatusDao {
    private val statuses = MutableStateFlow<List<QuickStatus>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<QuickStatus>> =
        statuses.map { list ->
            list.sortedWith(compareByDescending<QuickStatus> { it.createdAt }.thenByDescending { it.id })
        }

    override suspend fun get(id: Long): QuickStatus? = statuses.value.firstOrNull { it.id == id }

    override suspend fun insert(status: QuickStatus): Long {
        val id = if (status.id != 0L) status.id else nextId++
        statuses.value = statuses.value + status.copy(id = id)
        return id
    }

    override suspend fun delete(status: QuickStatus) {
        statuses.value = statuses.value.filterNot { it.id == status.id }
    }

    override suspend fun deleteDemoStatuses() {
        statuses.value = statuses.value.filterNot { it.authorUserId.startsWith("seed-") }
    }

    override suspend fun deleteAll() {
        statuses.value = emptyList()
    }
}

class FakePetProfileDao : PetProfileDao {
    private val profiles = MutableStateFlow<List<PetProfile>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<PetProfile>> =
        profiles.map { list -> list.sortedWith(compareBy({ it.createdAt }, { it.id })) }

    override fun observeById(id: Long): Flow<PetProfile?> =
        profiles.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getById(id: Long): PetProfile? = profiles.value.firstOrNull { it.id == id }

    override suspend fun getAllProfiles(): List<PetProfile> = profiles.value

    override fun observeByOwner(ownerUserId: String): Flow<List<PetProfile>> =
        profiles.map { list -> list.filter { it.ownerUserId == ownerUserId }.sortedBy { it.id } }

    override suspend fun getByOwnerUserId(ownerUserId: String): PetProfile? =
        profiles.value.firstOrNull { it.ownerUserId == ownerUserId }

    override suspend fun findByOwnerAndName(ownerUserId: String, petName: String): PetProfile? =
        profiles.value.firstOrNull {
            it.ownerUserId == ownerUserId && it.petName == petName
        }

    override suspend fun insert(profile: PetProfile): Long {
        val id = if (profile.id != 0L) profile.id else nextId++
        profiles.value = profiles.value + profile.copy(id = id)
        return id
    }

    override suspend fun update(profile: PetProfile) {
        profiles.value = profiles.value.map { if (it.id == profile.id) profile else it }
    }

    override suspend fun deleteDemoProfiles() {
        profiles.value = profiles.value.filterNot { it.ownerUserId.startsWith("seed-") }
    }

    override suspend fun deleteAll() {
        profiles.value = emptyList()
    }
}

class FakeFollowDao : FollowDao {
    private val follows = MutableStateFlow<List<Follow>>(emptyList())
    private var nextId = 1L

    override fun observeFollowing(followerUserId: String): Flow<List<Follow>> =
        follows.map { list ->
            list.filter { it.followerUserId == followerUserId }.sortedByDescending { it.createdAt }
        }

    override fun observeFollowedOwnerIds(followerUserId: String): Flow<List<String>> =
        follows.map { list ->
            list.filter { it.followerUserId == followerUserId }.map { it.ownerUserId }.distinct()
        }

    override fun observeFollowedTargetIds(
        followerUserId: String,
        targetType: String
    ): Flow<List<String>> =
        follows.map { list ->
            list.filter { it.followerUserId == followerUserId && it.targetType == targetType }
                .map { it.targetId }
        }

    override fun observeTargetIdsByType(targetType: String): Flow<List<String>> =
        follows.map { list -> list.filter { it.targetType == targetType }.map { it.targetId } }

    override fun observeFollowingCount(followerUserId: String): Flow<Int> =
        follows.map { list -> list.count { it.followerUserId == followerUserId } }

    override suspend fun getAllFollows(): List<Follow> = follows.value

    override suspend fun get(
        followerUserId: String,
        targetType: String,
        targetId: String
    ): Follow? = follows.value.firstOrNull {
        it.followerUserId == followerUserId &&
            it.targetType == targetType &&
            it.targetId == targetId
    }

    override suspend fun insert(follow: Follow): Long {
        if (get(follow.followerUserId, follow.targetType, follow.targetId) != null) {
            throw IllegalStateException("duplicate follow")
        }
        val id = nextId++
        follows.value = follows.value + follow.copy(id = id)
        return id
    }

    override suspend fun delete(follow: Follow) {
        follows.value = follows.value.filterNot { it.id == follow.id }
    }

    override fun observeFollowerCount(targetType: String, targetId: String): Flow<Int> =
        follows.map { list ->
            list.count { it.targetType == targetType && it.targetId == targetId }
        }

    override fun observeFollowers(targetType: String, targetId: String): Flow<List<Follow>> =
        follows.map { list ->
            list.filter { it.targetType == targetType && it.targetId == targetId }
                .sortedByDescending { it.createdAt }
        }

    override suspend fun deleteDemoFollows() {
        follows.value = follows.value.filterNot { it.ownerUserId.startsWith("seed-") }
    }

    override suspend fun deleteAll() {
        follows.value = emptyList()
    }
}

class FakePetStoryDao : PetStoryDao {
    private val stories = MutableStateFlow<List<PetStory>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<PetStory>> =
        stories.map { list ->
            list.sortedWith(compareByDescending<PetStory> { it.createdAt }.thenByDescending { it.id })
        }

    override suspend fun get(id: Long): PetStory? = stories.value.firstOrNull { it.id == id }

    override suspend fun getAllStories(): List<PetStory> = stories.value

    override suspend fun insert(story: PetStory): Long {
        val id = if (story.id != 0L) story.id else nextId++
        stories.value = stories.value + story.copy(id = id)
        return id
    }

    override suspend fun delete(story: PetStory) {
        stories.value = stories.value.filterNot { it.id == story.id }
    }

    override suspend fun deleteDemoStories() {
        stories.value = stories.value.filterNot { it.authorUserId.startsWith("seed-") }
    }

    override suspend fun deleteAll() {
        stories.value = emptyList()
    }
}
