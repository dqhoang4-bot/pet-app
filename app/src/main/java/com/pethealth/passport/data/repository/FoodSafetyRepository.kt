package com.pethealth.passport.data.repository

import java.text.Normalizer
import java.util.Locale

enum class FoodRisk { TOXIC, CAUTION, BENEFICIAL }

data class FoodInfo(
    val namesVi: List<String>,
    val namesEn: List<String>,
    val risk: FoodRisk,
    val species: Set<String>,
    val benefitVi: String = "",
    val benefitEn: String = "",
    val warningVi: String = "",
    val warningEn: String = "",
    val servingVi: String = "",
    val servingEn: String = ""
)

/** Curated offline references, not a complete food database or a diagnostic tool. */
object FoodSafetyRepository {
    private val foods = listOf(
        FoodInfo(listOf("Sô-cô-la", "Chocolate"), listOf("Chocolate", "Cocoa"), FoodRisk.TOXIC, setOf("dog", "cat"), warningVi = "Theobromine và caffeine có thể gây nôn, rối loạn nhịp tim, co giật; chocolate đen/cacao càng nguy hiểm.", warningEn = "Theobromine and caffeine can cause vomiting, abnormal heart rhythm and seizures; dark chocolate/cocoa are especially dangerous."),
        FoodInfo(listOf("Nho", "Nho khô"), listOf("Grapes", "Raisins", "Sultanas"), FoodRisk.TOXIC, setOf("dog"), warningVi = "Có thể gây suy thận cấp ở chó; lượng gây độc không dự đoán được. Không cho ăn.", warningEn = "Can cause acute kidney failure in dogs; the toxic amount is unpredictable. Do not feed."),
        FoodInfo(listOf("Hành", "Tỏi", "Hẹ", "Hành lá"), listOf("Onion", "Garlic", "Chives", "Leek"), FoodRisk.TOXIC, setOf("dog", "cat"), warningVi = "Họ hành có thể làm tổn thương hồng cầu và gây thiếu máu; dạng sống, chín hay bột đều cần tránh.", warningEn = "Alliums can damage red blood cells and cause anaemia; avoid raw, cooked and powdered forms."),
        FoodInfo(listOf("Xylitol", "Kẹo không đường"), listOf("Xylitol", "Sugar-free gum"), FoodRisk.TOXIC, setOf("dog"), warningVi = "Chất tạo ngọt này có thể gây tụt đường huyết nhanh và tổn thương gan ở chó.", warningEn = "This sweetener can cause rapid hypoglycaemia and liver injury in dogs."),
        FoodInfo(listOf("Cà phê", "Trà", "Caffeine"), listOf("Coffee", "Tea", "Caffeine"), FoodRisk.TOXIC, setOf("dog", "cat"), warningVi = "Caffeine có thể gây kích động, tim đập nhanh, run và co giật.", warningEn = "Caffeine can cause agitation, rapid heartbeat, tremors and seizures."),
        FoodInfo(listOf("Rượu", "Bia"), listOf("Alcohol", "Beer", "Wine"), FoodRisk.TOXIC, setOf("dog", "cat"), warningVi = "Một lượng nhỏ cũng có thể gây ngộ độc, hạ thân nhiệt, khó thở hoặc hôn mê.", warningEn = "Even small amounts may cause poisoning, low body temperature, breathing problems or coma."),
        FoodInfo(listOf("Hạt mắc ca"), listOf("Macadamia nuts"), FoodRisk.TOXIC, setOf("dog"), warningVi = "Có thể gây yếu chân, nôn, run và tăng thân nhiệt ở chó.", warningEn = "Can cause weakness, vomiting, tremors and increased body temperature in dogs."),
        FoodInfo(listOf("Bơ"), listOf("Avocado"), FoodRisk.CAUTION, setOf("dog", "cat"), warningVi = "Hạt có nguy cơ hóc/tắc ruột; phần thịt nhiều béo có thể gây rối loạn tiêu hóa. Không phải món ăn cần thiết.", warningEn = "The pit can choke or obstruct; the fatty flesh may upset digestion. It is not a necessary food."),
        FoodInfo(listOf("Xương nấu chín", "Xương gà"), listOf("Cooked bones", "Chicken bones"), FoodRisk.TOXIC, setOf("dog", "cat"), warningVi = "Xương chín dễ vỡ thành mảnh sắc gây hóc, thủng hoặc tắc đường tiêu hóa.", warningEn = "Cooked bones can splinter and cause choking, punctures or intestinal blockage."),
        FoodInfo(listOf("Sữa bò", "Sữa"), listOf("Cow's milk", "Milk"), FoodRisk.CAUTION, setOf("dog", "cat"), warningVi = "Nhiều thú trưởng thành khó tiêu hóa lactose; có thể tiêu chảy. Không thay thế nước hay thức ăn hoàn chỉnh.", warningEn = "Many adult pets digest lactose poorly and may develop diarrhoea. It does not replace water or complete food."),
        FoodInfo(listOf("Thịt gà nấu chín", "Gà luộc"), listOf("Cooked chicken", "Boiled chicken"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Nguồn đạm nạc, có thể dùng làm món ăn thêm hoặc phần thưởng.", benefitEn = "A lean protein that can be used as an occasional topper or treat.", servingVi = "Nấu chín kỹ, bỏ xương/da, không nêm muối, hành, tỏi; chỉ cho lượng nhỏ bên cạnh khẩu phần cân bằng.", servingEn = "Cook thoroughly, remove bones/skin, use no salt, onion or garlic; give only a small amount alongside a balanced diet."),
        FoodInfo(listOf("Bí đỏ"), listOf("Pumpkin"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Có chất xơ; một ít bí đỏ nguyên chất có thể bổ sung chất xơ cho khẩu phần.", benefitEn = "Contains fibre; a little plain pumpkin can add fibre to the diet.", servingVi = "Dùng bí đỏ chín nguyên chất, không đường/gia vị; hỏi bác sĩ nếu thú cưng đang bệnh tiêu hóa.", servingEn = "Use plain cooked pumpkin with no sugar or seasoning; consult a vet for digestive illness."),
        FoodInfo(listOf("Cà rốt"), listOf("Carrot"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Có chất xơ và beta-carotene; có thể làm món ăn vặt ít năng lượng.", benefitEn = "Provides fibre and beta-carotene; can be a lower-calorie treat.", servingVi = "Rửa sạch, cắt miếng nhỏ; cho lượng vừa phải. Không thay thế thức ăn hoàn chỉnh.", servingEn = "Wash and cut into small pieces; feed moderately. Not a replacement for complete food."),
        FoodInfo(listOf("Táo bỏ hạt"), listOf("Apple", "Seedless apple"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Một ít phần thịt táo cung cấp nước và chất xơ.", benefitEn = "A small amount of apple flesh provides water and fibre.", servingVi = "Bỏ lõi và hạt, cắt nhỏ; tránh táo tẩm đường.", servingEn = "Remove core and seeds, cut small; avoid sweetened apple products."),
        FoodInfo(listOf("Việt quất"), listOf("Blueberries"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Có chất xơ và các vi chất; dùng được như phần thưởng nhỏ.", benefitEn = "Contains fibre and micronutrients; suitable as a small treat.", servingVi = "Rửa sạch, cho vài quả và theo dõi khả năng dung nạp.", servingEn = "Wash, offer a few berries and monitor tolerance."),
        FoodInfo(listOf("Trứng chín"), listOf("Cooked egg", "Egg"), FoodRisk.BENEFICIAL, setOf("dog", "cat"), benefitVi = "Cung cấp đạm và một số vi chất.", benefitEn = "Provides protein and some micronutrients.", servingVi = "Chỉ cho trứng nấu chín, không gia vị; lượng nhỏ, vì trứng có năng lượng và có thể gây dị ứng.", servingEn = "Serve fully cooked and unseasoned in small amounts; it is calorie-dense and may trigger allergies."),
        FoodInfo(listOf("Cơm trắng"), listOf("White rice", "Rice"), FoodRisk.CAUTION, setOf("dog", "cat"), benefitVi = "Cơm trắng chín dễ tiêu với một số thú cưng, nhưng không phải chế độ ăn đầy đủ dinh dưỡng.", benefitEn = "Plain cooked white rice is tolerated by some pets, but is not a nutritionally complete diet.", servingVi = "Không nêm gia vị; hỏi bác sĩ nếu thú cưng nôn/tiêu chảy kéo dài hoặc có bệnh nền.", servingEn = "Keep it unseasoned; consult a vet for persistent vomiting/diarrhoea or existing illness."),
        FoodInfo(listOf("Cá ngừ"), listOf("Tuna"), FoodRisk.CAUTION, setOf("cat", "dog"), benefitVi = "Có đạm, nhưng không phải thức ăn cân bằng để dùng thường xuyên.", benefitEn = "Contains protein, but is not a balanced food for regular feeding.", servingVi = "Nếu cho ăn, chọn cá chín không muối và rất ít; tránh cá sống/đóng hộp nhiều muối.", servingEn = "If offered, use a tiny amount of plain cooked fish; avoid raw or salty canned tuna."),
        FoodInfo(listOf("Bơ đậu phộng không xylitol"), listOf("Peanut butter without xylitol"), FoodRisk.CAUTION, setOf("dog"), benefitVi = "Có thể dùng lượng rất nhỏ làm phần thưởng, nhưng giàu năng lượng.", benefitEn = "May be used as a tiny treat, but is energy-dense.", servingVi = "Kiểm tra nhãn tuyệt đối không có xylitol; tránh loại nhiều muối/đường.", servingEn = "Check the label carefully for xylitol; avoid high-salt or sugary products.")
    )

    fun find(query: String, species: String, english: Boolean): FoodInfo? {
        val needle = normalize(query)
        if (needle.isBlank()) return null
        return foods.firstOrNull { food ->
            species in food.species &&
                (food.namesVi + food.namesEn).any { name ->
                    val normalizedName = normalize(name)
                    normalizedName == needle || normalizedName.contains(needle) || needle.contains(normalizedName)
                }
        }
    }

    fun displayName(food: FoodInfo, english: Boolean): String =
        (if (english) food.namesEn else food.namesVi).first()

    private fun normalize(value: String): String = Normalizer
        .normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .replace("đ", "d")
        .replace("[^a-z0-9]+".toRegex(), " ")
        .trim()
}
