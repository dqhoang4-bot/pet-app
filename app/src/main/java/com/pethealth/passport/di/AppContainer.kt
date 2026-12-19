package com.pethealth.passport.di

import android.content.Context
import androidx.room.withTransaction
import com.pethealth.passport.data.local.AppDatabase
import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.repository.AdoptionRepository
import com.pethealth.passport.data.repository.CommunityPostCreator
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.ContentRepository
import com.pethealth.passport.data.repository.FeedRepository
import com.pethealth.passport.data.repository.HealthRepository
import com.pethealth.passport.data.repository.ImageReferenceChecker
import com.pethealth.passport.data.repository.JourneyRepository
import com.pethealth.passport.data.repository.LostFoundRepository
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.NotificationRepository
import com.pethealth.passport.data.repository.PetRepository
import com.pethealth.passport.data.repository.RoomFeedIndexWriter
import com.pethealth.passport.data.repository.SettingsRepository
import com.pethealth.passport.data.seed.DatabaseSeeder
import com.pethealth.passport.util.ImageStore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: AppDatabase = AppDatabase.get(appContext)
    val settings: SettingsRepository = SettingsRepository(appContext)
    val imageStore: ImageStore = ImageStore(appContext)
    val petRepository: PetRepository = PetRepository(database.petDao())
    val healthRepository: HealthRepository = HealthRepository(database.healthDao(), database.petDao())

    private val transactionRunner: TransactionRunner = object : TransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R =
            database.withTransaction(block)
    }

    private val imageReferences: ImageReferenceChecker = ImageReferenceChecker { uri ->
        val normalized = uri.removePrefix("file://")
        database.imageReferenceDao().countReferences(normalized, "file://$normalized") > 0
    }

    private val feedIndexWriter = RoomFeedIndexWriter(database.feedDao())

    val communityRepository: CommunityRepository = CommunityRepository(
        dao = database.communityDao(),
        context = appContext,
        ownerNameProvider = { settings.ownerName },
        localUserIdProvider = { settings.localUserId },
        imageStorage = imageStore,
        imageReferences = imageReferences,
        reactionDao = database.reactionDao(),
        bookmarkDao = database.bookmarkDao(),
        notificationDao = database.notificationDao(),
        transactions = transactionRunner,
        feedIndex = feedIndexWriter
    )
    val contentRepository: ContentRepository = ContentRepository(settings)
    val seeder: DatabaseSeeder = DatabaseSeeder(database, settings)

    val journeyRepository: JourneyRepository = JourneyRepository(
        dao = database.journeyDao(),
        petDao = database.petDao(),
        transactions = transactionRunner,
        imageStorage = imageStore,
        imageReferences = imageReferences,
        userIdProvider = { settings.localUserId },
        postCreator = CommunityPostCreator { content, speciesTag, petName, imageUri ->
            communityRepository.createPost(content, speciesTag, petName, imageUri)
        }
    )

    val meetupRepository: MeetupRepository = MeetupRepository(
        dao = database.meetupDao(),
        petDao = database.petDao(),
        transactions = transactionRunner,
        userIdProvider = { settings.localUserId },
        imageStorage = imageStore,
        imageReferences = imageReferences,
        feedIndex = feedIndexWriter,
        notificationDao = database.notificationDao()
    )

    val adoptionRepository: AdoptionRepository = AdoptionRepository(
        dao = database.adoptionDao(),
        imageStorage = imageStore,
        imageReferences = imageReferences,
        transactions = transactionRunner,
        localUserIdProvider = { settings.localUserId },
        displayNameProvider = { settings.ownerName },
        feedIndex = feedIndexWriter
    )

    val lostFoundRepository: LostFoundRepository = LostFoundRepository(
        dao = database.lostFoundDao(),
        imageStorage = imageStore,
        imageReferences = imageReferences,
        localUserIdProvider = { settings.localUserId },
        displayNameProvider = { settings.ownerName },
        transactions = transactionRunner,
        feedIndex = feedIndexWriter
    )

    val feedRepository: FeedRepository = FeedRepository(
        feedDao = database.feedDao(),
        communityRepository = communityRepository,
        meetupRepository = meetupRepository,
        adoptionRepository = adoptionRepository,
        lostFoundRepository = lostFoundRepository,
        currentUserId = { settings.localUserId }
    )

    val notificationRepository: NotificationRepository = NotificationRepository(
        dao = database.notificationDao(),
        userIdProvider = { settings.localUserId }
    )
}
