package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupImage
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.model.MeetupInterestWithPet
import com.pethealth.passport.data.local.model.MeetupRequestWithPet
import com.pethealth.passport.data.local.model.MeetupSummary
import kotlinx.coroutines.flow.Flow

@Dao
interface MeetupDao {
    @Query("SELECT * FROM meetups ORDER BY startAt ASC")
    fun observeMeetups(): Flow<List<Meetup>>

    @Query(
        "SELECT m.*, p.name AS hostPetName, p.species AS hostSpecies, " +
            "(SELECT COUNT(*) FROM meetup_requests r " +
            "WHERE r.meetupId = m.id AND r.status = 'accepted') AS acceptedCount, " +
            "(SELECT COUNT(*) FROM meetup_interests i " +
            "WHERE i.meetupId = m.id AND i.status = 'attending') AS attendingCount, " +
            "(SELECT COUNT(*) FROM meetup_interests i " +
            "WHERE i.meetupId = m.id AND i.status = 'interested') AS interestedCount " +
            "FROM meetups m INNER JOIN pets p ON p.id = m.hostPetId " +
            "ORDER BY m.startAt ASC"
    )
    fun observeMeetupSummaries(): Flow<List<MeetupSummary>>

    @Query("SELECT * FROM meetups WHERE id = :id")
    fun observeMeetup(id: Long): Flow<Meetup?>

    @Query("SELECT * FROM meetups WHERE id = :id")
    suspend fun getMeetup(id: Long): Meetup?

    @Query("SELECT * FROM meetups ORDER BY id ASC")
    suspend fun getAllMeetups(): List<Meetup>

    @Query("SELECT * FROM meetup_interests ORDER BY id ASC")
    suspend fun getAllInterests(): List<MeetupInterest>

    @Query("SELECT * FROM meetup_requests ORDER BY id ASC")
    suspend fun getAllRequests(): List<MeetupRequest>

    @Insert
    suspend fun insertMeetup(meetup: Meetup): Long

    @Update
    suspend fun updateMeetup(meetup: Meetup)

    @Query("UPDATE meetups SET status = :status WHERE id = :id")
    suspend fun updateMeetupStatus(id: Long, status: String)

    @Query(
        "UPDATE meetups SET status = 'completed' " +
            "WHERE status IN ('open', 'full') AND COALESCE(endAt, startAt) < :now"
    )
    suspend fun completePastMeetups(now: Long): Int

    @Query("SELECT * FROM meetup_requests WHERE meetupId = :meetupId ORDER BY createdAt ASC")
    fun observeRequests(meetupId: Long): Flow<List<MeetupRequest>>

    @Query(
        "SELECT r.*, p.name AS petName, p.species AS petSpecies " +
            "FROM meetup_requests r INNER JOIN pets p ON p.id = r.requesterPetId " +
            "WHERE r.meetupId = :meetupId ORDER BY r.createdAt ASC"
    )
    fun observeRequestDetails(meetupId: Long): Flow<List<MeetupRequestWithPet>>

    @Query("SELECT * FROM meetup_requests WHERE id = :id")
    suspend fun getRequest(id: Long): MeetupRequest?

    @Query("SELECT * FROM meetup_requests WHERE meetupId = :meetupId AND requesterId = :requesterId LIMIT 1")
    suspend fun getRequestByUser(meetupId: Long, requesterId: String): MeetupRequest?

    @Query("SELECT COUNT(*) FROM meetup_requests WHERE meetupId = :meetupId AND status = 'accepted'")
    suspend fun countAccepted(meetupId: Long): Int

    @Insert
    suspend fun insertRequest(request: MeetupRequest): Long

    @Update
    suspend fun updateRequest(request: MeetupRequest)

    @Query("UPDATE meetup_requests SET status = :status, respondedAt = :respondedAt WHERE id = :id")
    suspend fun updateRequestStatus(id: Long, status: String, respondedAt: Long?)

    @Query(
        "UPDATE meetup_requests SET status = 'rejected', respondedAt = :respondedAt " +
            "WHERE meetupId = :meetupId AND status = 'pending'"
    )
    suspend fun rejectPendingRequests(meetupId: Long, respondedAt: Long)

    @Query("SELECT * FROM meetup_interests WHERE meetupId = :meetupId ORDER BY createdAt ASC")
    fun observeInterests(meetupId: Long): Flow<List<MeetupInterest>>

    @Query(
        "SELECT i.*, p.name AS petName, p.species AS petSpecies FROM meetup_interests i " +
            "LEFT JOIN pets p ON p.id = i.petId " +
            "WHERE i.meetupId = :meetupId ORDER BY i.createdAt ASC"
    )
    fun observeInterestDetails(meetupId: Long): Flow<List<MeetupInterestWithPet>>

    @Query(
        "SELECT * FROM meetup_interests WHERE userId = :userId " +
            "ORDER BY createdAt DESC"
    )
    fun observeInterestsForUser(userId: String): Flow<List<MeetupInterest>>

    @Query(
        "SELECT i.*, p.name AS petName, p.species AS petSpecies FROM meetup_interests i " +
            "LEFT JOIN pets p ON p.id = i.petId " +
            "WHERE i.userId = :userId ORDER BY i.createdAt DESC"
    )
    fun observeInterestDetailsForUser(userId: String): Flow<List<MeetupInterestWithPet>>

    @Query(
        "SELECT * FROM meetup_interests WHERE meetupId = :meetupId AND userId = :userId LIMIT 1"
    )
    suspend fun getInterest(meetupId: Long, userId: String): MeetupInterest?

    @Query("SELECT COUNT(*) FROM meetup_interests WHERE meetupId = :meetupId AND status = :status")
    suspend fun countInterests(meetupId: Long, status: String): Int

    @Insert
    suspend fun insertInterest(interest: MeetupInterest): Long

    @Update
    suspend fun updateInterest(interest: MeetupInterest)

    @androidx.room.Delete
    suspend fun deleteInterest(interest: MeetupInterest)

    @Query("SELECT * FROM meetup_images WHERE meetupId = :meetupId ORDER BY position ASC, id ASC")
    fun observeMeetupImages(meetupId: Long): Flow<List<MeetupImage>>

    @Query("SELECT * FROM meetup_images WHERE meetupId = :meetupId ORDER BY position ASC, id ASC")
    suspend fun getMeetupImages(meetupId: Long): List<MeetupImage>

    @Insert
    suspend fun insertMeetupImages(images: List<MeetupImage>)

    @Query("DELETE FROM meetup_images WHERE meetupId = :meetupId")
    suspend fun deleteMeetupImages(meetupId: Long)

    @Query("DELETE FROM meetup_interests")
    suspend fun deleteAllInterests()

    @Query("DELETE FROM meetup_images")
    suspend fun deleteAllMeetupImages()

    @Query("DELETE FROM meetups WHERE ownerId LIKE 'seed-%'")
    suspend fun deleteDemoMeetups()

    @Query("DELETE FROM meetup_requests")
    suspend fun deleteAllRequests()

    @Query("DELETE FROM meetups")
    suspend fun deleteAllMeetups()
}
