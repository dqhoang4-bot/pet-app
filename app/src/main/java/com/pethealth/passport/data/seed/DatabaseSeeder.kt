package com.pethealth.passport.data.seed

import com.pethealth.passport.data.local.AppDatabase
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.MedicalRecord
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.Vaccination
import com.pethealth.passport.data.local.entity.WeightEntry
import androidx.room.withTransaction
import com.pethealth.passport.data.repository.SettingsRepository
import com.pethealth.passport.util.Dates
import java.util.Calendar

class DatabaseSeeder(
    private val database: AppDatabase,
    private val settings: SettingsRepository
) {
    suspend fun seedIfNeeded() {
        if (settings.seeded) return
        if (database.petDao().count() == 0) seed()
        settings.seeded = true
    }

    suspend fun reset() {
        database.withTransaction {
            val communityDao = database.communityDao()
            database.reactionDao().deleteAllReactions()
            database.bookmarkDao().deleteAllBookmarks()
            database.feedDao().deleteAll()
            database.notificationDao().deleteAll()
            communityDao.deleteAllComments()
            communityDao.deleteAllPostImages()
            communityDao.deleteAllPosts()
            val healthDao = database.healthDao()
            healthDao.deleteAllWeights()
            healthDao.deleteAllMedicalRecords()
            healthDao.deleteAllVaccinations()
            val journeyDao = database.journeyDao()
            journeyDao.deleteAllImages()
            journeyDao.deleteAllMemories()
            val meetupDao = database.meetupDao()
            meetupDao.deleteAllInterests()
            meetupDao.deleteAllMeetupImages()
            meetupDao.deleteAllRequests()
            meetupDao.deleteAllMeetups()
            val adoptionDao = database.adoptionDao()
            adoptionDao.deleteAllApplications()
            adoptionDao.deleteAllListings()
            val lostFoundDao = database.lostFoundDao()
            lostFoundDao.deleteAllSightings()
            lostFoundDao.deleteAllReports()
            database.petDao().deleteAll()
        }
        settings.seeded = false
        seed()
        settings.seeded = true
    }

    private suspend fun seed() {
        val now = System.currentTimeMillis()
        val petDao = database.petDao()
        val healthDao = database.healthDao()
        val communityDao = database.communityDao()

        val miloId = petDao.insert(
            Pet(
                name = "Milo",
                species = "dog",
                breed = "Golden Retriever",
                gender = "male",
                birthDate = yearsAgo(3),
                weightKg = 12.5,
                color = "Vàng mật ong",
                microchip = "VN-982000123456789",
                ownerName = "Nguyễn Minh Anh",
                ownerPhone = "0912 345 678",
                notes = "Thân thiện, thích chơi bóng. Dị ứng với thức ăn nhiều cá."
            )
        )

        val lunaId = petDao.insert(
            Pet(
                name = "Luna",
                species = "cat",
                breed = "British Shorthair",
                gender = "female",
                birthDate = yearsAgo(2),
                weightKg = 4.3,
                color = "Xám xanh",
                microchip = "VN-982000987654321",
                ownerName = "Nguyễn Minh Anh",
                ownerPhone = "0912 345 678",
                notes = "Nhạy cảm với tiếng ồn, thích nằm cạnh cửa sổ."
            )
        )

        healthDao.insertVaccination(
            Vaccination(
                petId = miloId,
                name = "Vaccine dại",
                kind = Vaccination.KIND_VACCINE,
                date = Dates.addMonths(now, -11),
                nextDueDate = Dates.addDays(now, 20),
                clinic = "Bệnh viện Thú y Animal Doctors",
                vetName = "BS. Trần Quốc Huy",
                note = "Nhắc lại hằng năm."
            )
        )
        healthDao.insertVaccination(
            Vaccination(
                petId = miloId,
                name = "Vaccine 5 bệnh",
                kind = Vaccination.KIND_VACCINE,
                date = Dates.addMonths(now, -12),
                nextDueDate = Dates.addDays(now, 3),
                clinic = "Bệnh viện Thú y Animal Doctors",
                vetName = "BS. Trần Quốc Huy"
            )
        )
        healthDao.insertVaccination(
            Vaccination(
                petId = miloId,
                name = "Tẩy giun",
                kind = Vaccination.KIND_DEWORMER,
                date = Dates.addMonths(now, -3),
                nextDueDate = Dates.addDays(now, -2),
                clinic = "Phòng khám Thú y PetCare",
                note = "Đã quá hạn, cần tẩy lại."
            )
        )
        healthDao.insertVaccination(
            Vaccination(
                petId = lunaId,
                name = "Vaccine dại",
                kind = Vaccination.KIND_VACCINE,
                date = Dates.addMonths(now, -10),
                nextDueDate = Dates.addDays(now, 45),
                clinic = "Thú y Sài Gòn Vet",
                vetName = "BS. Lê Thu Hà"
            )
        )
        healthDao.insertVaccination(
            Vaccination(
                petId = lunaId,
                name = "Vaccine FVRCP",
                kind = Vaccination.KIND_VACCINE,
                date = Dates.addMonths(now, -11),
                nextDueDate = Dates.addDays(now, 10),
                clinic = "Thú y Sài Gòn Vet",
                vetName = "BS. Lê Thu Hà"
            )
        )
        healthDao.insertVaccination(
            Vaccination(
                petId = lunaId,
                name = "Tẩy giun",
                kind = Vaccination.KIND_DEWORMER,
                date = Dates.addMonths(now, -1),
                nextDueDate = Dates.addDays(now, 60),
                clinic = "Thú y Sài Gòn Vet"
            )
        )

        healthDao.insertMedicalRecord(
            MedicalRecord(
                petId = miloId,
                date = Dates.addDays(now, -25),
                clinic = "Bệnh viện Thú y Animal Doctors",
                vetName = "BS. Trần Quốc Huy",
                diagnosis = "Viêm da nhẹ do dị ứng thức ăn",
                prescription = "Kháng histamine 7 ngày, đổi sang thức ăn salmon-free",
                note = "Tái khám sau 2 tuần nếu còn ngứa."
            )
        )
        healthDao.insertMedicalRecord(
            MedicalRecord(
                petId = miloId,
                date = Dates.addDays(now, -120),
                clinic = "Phòng khám Thú y PetCare",
                vetName = "BS. Nguyễn Mai",
                diagnosis = "Khám sức khỏe định kỳ",
                prescription = "Không dùng thuốc",
                note = "Răng miệng tốt, cân nặng ổn định."
            )
        )
        healthDao.insertMedicalRecord(
            MedicalRecord(
                petId = lunaId,
                date = Dates.addDays(now, -40),
                clinic = "Thú y Sài Gòn Vet",
                vetName = "BS. Lê Thu Hà",
                diagnosis = "Viêm lợi nhẹ",
                prescription = "Gel răng miệng 10 ngày, tăng thức ăn ướt",
                note = "Kiểm tra lại sau 1 tháng."
            )
        )

        val miloWeights = listOf(11.4, 11.7, 12.0, 12.2, 12.4, 12.5)
        miloWeights.forEachIndexed { index, kg ->
            healthDao.insertWeight(
                WeightEntry(
                    petId = miloId,
                    date = Dates.addMonths(now, index - 5),
                    weightKg = kg,
                    note = if (index == miloWeights.lastIndex) "Cân gần nhất" else ""
                )
            )
        }
        val lunaWeights = listOf(3.7, 3.9, 4.0, 4.1, 4.2, 4.3)
        lunaWeights.forEachIndexed { index, kg ->
            healthDao.insertWeight(
                WeightEntry(
                    petId = lunaId,
                    date = Dates.addMonths(now, index - 5),
                    weightKg = kg
                )
            )
        }

        val post1 = communityDao.insertPost(
            Post(
                authorName = "Nguyễn Minh Anh",
                petName = "Milo",
                speciesTag = "dog",
                content = "Milo nhà mình vừa hoàn thành mũi vaccine dại hằng năm. Bé ngoan cực kỳ, chỉ run một chút rồi thôi 🐶 Các bạn nhớ kiểm tra lịch tiêm trong app nhé!",
                createdAt = now - 2 * 60 * 60 * 1000,
                likeCount = 24,
                commentCount = 2
            )
        )
        communityDao.insertComment(
            Comment(
                postId = post1,
                authorName = "Trần Bảo",
                content = "Milo dũng cảm quá! Bé nhà mình thì trốn dưới gầm ghế 😅",
                createdAt = now - 90 * 60 * 1000
            )
        )
        communityDao.insertComment(
            Comment(
                postId = post1,
                authorName = "Lê Thu Hà",
                content = "Nhớ giữ ấm và không tắm trong 7 ngày sau tiêm nha bạn.",
                createdAt = now - 60 * 60 * 1000
            )
        )

        val post2 = communityDao.insertPost(
            Post(
                authorName = "Trần Bảo",
                petName = "Bông",
                speciesTag = "cat",
                content = "Mèo nhà mình 3 tháng nay cứ đi tiểu nhiều lần mà chỉ ra vài giọt. Đi khám thì bác sĩ nói viêm đường tiết niệu. Mọi người cho mèo uống đủ nước và giữ khay cát sạch nhé, đừng chủ quan!",
                createdAt = now - 5 * 60 * 60 * 1000,
                likeCount = 41,
                commentCount = 1
            )
        )
        communityDao.insertComment(
            Comment(
                postId = post2,
                authorName = "Nguyễn Minh Anh",
                content = "Cảm ơn bạn đã chia sẻ. Mình cũng vừa đổi sang thức ăn ướt cho Luna.",
                createdAt = now - 4 * 60 * 60 * 1000
            )
        )

        val post3 = communityDao.insertPost(
            Post(
                authorName = "Lê Thu Hà",
                petName = "Bác sĩ thú y",
                speciesTag = "other",
                content = "Nhắc nhẹ mùa nắng: không để thú cưng trong xe hơi dù chỉ 10 phút. Nhiệt độ trong xe có thể tăng gấp đôi rất nhanh. Hãy mang theo nước và bát uống cho bé.",
                createdAt = now - 26 * 60 * 60 * 1000,
                likeCount = 67,
                commentCount = 0
            )
        )

        val post4 = communityDao.insertPost(
            Post(
                authorName = "Phạm Gia Hân",
                petName = "Cún",
                speciesTag = "dog",
                content = "Lần đầu dùng app, thích nhất là biểu đồ cân nặng. Trước giờ mình toàn ghi ra giấy rồi quên 😂 Giờ nhìn biểu đồ thấy Cún tăng cân đều quá.",
                createdAt = now - 2 * 24 * 60 * 60 * 1000,
                likeCount = 12,
                commentCount = 0
            )
        )

        val post5 = communityDao.insertPost(
            Post(
                authorName = "Hoàng Yến",
                petName = "Bông",
                speciesTag = "cat",
                content = "Mẹo nhỏ cho mèo lười uống nước: đặt thêm 2-3 bát nước ở các góc nhà và đổi nước mỗi sáng. Bông nhà mình từ hôm đó tự đi uống đều hơn hẳn 🐱",
                createdAt = now - 8 * 60 * 60 * 1000,
                likeCount = 18,
                commentCount = 0
            )
        )

        val post6 = communityDao.insertPost(
            Post(
                authorName = "Nguyễn Tuấn",
                petName = "Vẹt Xanh",
                speciesTag = "bird",
                content = "Vẹt nhà mình mới học được câu chào buổi sáng. Cả nhà cười nghiêng ngả! Có ai nuôi vẹt chia sẻ kinh nghiệm dạy nói thêm với 🦜",
                createdAt = now - 12 * 60 * 60 * 1000,
                likeCount = 33,
                commentCount = 0
            )
        )
        communityDao.insertComment(
            Comment(
                postId = post6,
                authorName = "Mai Lan",
                content = "Bé thông minh quá! Kiên nhẫn lặp lại mỗi sáng là bé học nhanh lắm.",
                createdAt = now - 11 * 60 * 60 * 1000
            )
        )

        val post7 = communityDao.insertPost(
            Post(
                authorName = "Đỗ Minh",
                petName = "Sẻ Nhỏ",
                speciesTag = "bird",
                content = "Nhắc mọi người: không nên cho chim ăn bơ, sô-cô-la hay thức ăn nhiều muối nhé. Mình vừa đọc được bài viết rất bổ ích trong app.",
                createdAt = now - 18 * 60 * 60 * 1000,
                likeCount = 9,
                commentCount = 0
            )
        )

        val post8 = communityDao.insertPost(
            Post(
                authorName = "Linh Trần",
                petName = "Mochi",
                speciesTag = "rabbit",
                content = "Mochi nhà mình thích gặm cà rốt và rau xanh mỗi sáng. Nhưng nhớ cho ăn cỏ khô là chính, rau chỉ là món phụ thôi nhé các bạn 🐰",
                createdAt = now - 20 * 60 * 60 * 1000,
                likeCount = 27,
                commentCount = 0
            )
        )

        val post9 = communityDao.insertPost(
            Post(
                authorName = "Trần Quốc Bảo",
                petName = "Thỏ Trắng",
                speciesTag = "rabbit",
                content = "Chuồng thỏ cần thoáng và khô ráo. Mình dọn chuồng 2 lần/ngày thấy bé khỏe hẳn, lông cũng mượt hơn.",
                createdAt = now - 30 * 60 * 60 * 1000,
                likeCount = 14,
                commentCount = 0
            )
        )

        val post10 = communityDao.insertPost(
            Post(
                authorName = "Lê Thu Hà",
                petName = "Bác sĩ thú y",
                speciesTag = "other",
                content = "Mẹo vệ sinh chuồng nuôi thú nhỏ: thay đệm lót định kỳ, rửa bát ăn mỗi ngày và tránh dùng chất tẩy mạnh gần chỗ bé nằm. Sức khỏe đường hô hấp rất quan trọng!",
                createdAt = now - 36 * 60 * 60 * 1000,
                likeCount = 22,
                commentCount = 0
            )
        )

        val feedDao = database.feedDao()
        listOf(post1, post2, post3, post4, post5, post6, post7, post8, post9, post10)
            .forEach { postId ->
                val post = communityDao.getPost(postId) ?: return@forEach
                feedDao.insertIgnore(
                    FeedItem(
                        type = FeedItem.TYPE_POST,
                        sourceId = post.id,
                        createdAt = post.createdAt
                    )
                )
            }

        seedMeetups(now, miloId, lunaId, feedDao)
        seedAdoptionAndLostFound(now, feedDao)
    }

    private suspend fun seedMeetups(
        now: Long,
        miloId: Long,
        lunaId: Long,
        feedDao: com.pethealth.passport.data.local.dao.FeedDao
    ) {
        val meetupDao = database.meetupDao()
        val day = 24 * 60 * 60 * 1000L
        val meetup1Id = meetupDao.insertMeetup(
            Meetup(
                hostPetId = miloId,
                ownerId = "seed-community",
                title = "Dạo bộ sáng cuối tuần",
                description = "Cùng Milo đi dạo quanh công viên, giao lưu với các bạn chó khác nhé!",
                activity = Meetup.ACTIVITY_WALK,
                placeName = "Công viên Thống Nhất",
                startAt = now + 2 * day,
                endAt = now + 2 * day + 2 * 60 * 60 * 1000,
                maxParticipants = null,
                status = Meetup.STATUS_OPEN,
                createdAt = now - 3 * 60 * 60 * 1000
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_MEETUP,
                sourceId = meetup1Id,
                createdAt = now - 3 * 60 * 60 * 1000
            )
        )

        val meetup2Id = meetupDao.insertMeetup(
            Meetup(
                hostPetId = lunaId,
                ownerId = "seed-community",
                title = "Gặp gỡ mèo chiều chủ nhật",
                description = "Buổi gặp nhẹ nhàng cho các bé mèo xã hội hóa, mang theo ghế ngồi nhỏ.",
                activity = Meetup.ACTIVITY_SOCIALIZE,
                placeName = "Quán cà phê thú cưng",
                startAt = now + 4 * day,
                endAt = null,
                maxParticipants = null,
                status = Meetup.STATUS_OPEN,
                createdAt = now - 5 * 60 * 60 * 1000
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_MEETUP,
                sourceId = meetup2Id,
                createdAt = now - 5 * 60 * 60 * 1000
            )
        )
    }

    private suspend fun seedAdoptionAndLostFound(
        now: Long,
        feedDao: com.pethealth.passport.data.local.dao.FeedDao
    ) {
        val adoptionDao = database.adoptionDao()
        val adoption1Created = now - 6 * 60 * 60 * 1000
        val adoption1Id = adoptionDao.insertListing(
            AdoptionListing(
                petId = null,
                creatorUserId = "seed-community",
                creatorName = "Trạm cứu hộ Paw",
                title = "Nhận nuôi bé mèo tam thể 5 tháng tuổi",
                petName = "Mướp",
                species = "cat",
                breed = "Mèo ta",
                ageMonths = 5,
                gender = "female",
                description = "Mướp khỏe mạnh, đã tiêm phòng đầy đủ, cực kỳ thân thiện với trẻ em.",
                reason = "Trạm cứu hộ đang quá tải",
                requirements = "Yêu thương bé, có không gian an toàn và cam kết triệt sản khi đủ tuổi.",
                contactPhone = "0901 234 567",
                contactEmail = "pawrescue@example.com",
                status = AdoptionListing.STATUS_AVAILABLE,
                createdAt = adoption1Created,
                updatedAt = adoption1Created
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_ADOPTION,
                sourceId = adoption1Id,
                createdAt = adoption1Created
            )
        )

        val adoption2Created = now - 14 * 60 * 60 * 1000
        val adoption2Id = adoptionDao.insertListing(
            AdoptionListing(
                petId = null,
                creatorUserId = "seed-community",
                creatorName = "Nguyễn Minh Anh",
                title = "Tìm mái ấm cho bé thỏ trắng",
                petName = "Bông",
                species = "rabbit",
                breed = "Thỏ New Zealand",
                ageMonths = 8,
                gender = "male",
                description = "Bông hiền, ăn cỏ khô tốt, thích được vuốt ve.",
                reason = "Gia đình chuyển nhà không thể mang theo",
                requirements = "Có chuồng thoáng, thời gian chăm sóc mỗi ngày.",
                contactPhone = "0987 654 321",
                contactEmail = "mintanh@example.com",
                status = AdoptionListing.STATUS_AVAILABLE,
                createdAt = adoption2Created,
                updatedAt = adoption2Created
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_ADOPTION,
                sourceId = adoption2Id,
                createdAt = adoption2Created
            )
        )

        val lostFoundDao = database.lostFoundDao()
        val lostCreated = now - 4 * 60 * 60 * 1000
        val lostId = lostFoundDao.insertReport(
            LostFoundReport(
                kind = LostFoundReport.KIND_LOST,
                status = LostFoundReport.STATUS_ACTIVE,
                petId = null,
                creatorUserId = "seed-community",
                petName = "Gấu",
                species = "dog",
                breed = "Poodle",
                color = "Trắng kem",
                distinguishingFeatures = "Đeo vòng cổ đỏ, có vết sẹo nhỏ ở tai trái.",
                location = "Khu vực phố đi bộ, Quận 1",
                occurredAt = now - 8 * 60 * 60 * 1000,
                description = "Bé Gấu đi lạc khi tối đi dạo, rất sợ tiếng lớn. Ai thấy xin gọi giúp.",
                contactPhone = "0911 222 333",
                contactEmail = "gau.owner@example.com",
                createdAt = lostCreated,
                updatedAt = lostCreated
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_LOST,
                sourceId = lostId,
                createdAt = lostCreated
            )
        )

        val foundCreated = now - 9 * 60 * 60 * 1000
        val foundId = lostFoundDao.insertReport(
            LostFoundReport(
                kind = LostFoundReport.KIND_FOUND,
                status = LostFoundReport.STATUS_ACTIVE,
                petId = null,
                creatorUserId = "seed-community",
                petName = "Mèo nhỏ chưa rõ tên",
                species = "cat",
                breed = "Mèo ta",
                color = "Đen trắng",
                distinguishingFeatures = "Đeo vòng cổ xanh có chuông nhỏ.",
                location = "Gần chợ Bến Thành",
                occurredAt = now - 10 * 60 * 60 * 1000,
                description = "Bé mèo ngoan, đang trú dưới mái hiên. Bạn nào mất mèo xin liên hệ nhận lại.",
                contactPhone = "0933 444 555",
                contactEmail = "finder@example.com",
                createdAt = foundCreated,
                updatedAt = foundCreated
            )
        )
        feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_FOUND,
                sourceId = foundId,
                createdAt = foundCreated
            )
        )
    }

    private fun yearsAgo(years: Int): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.YEAR, -years)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
