package iq.pharmacy.app.core

import iq.pharmacy.app.core.ProviderType.DOCTOR
import iq.pharmacy.app.core.ProviderType.HOSPITAL
import iq.pharmacy.app.core.ProviderType.LAB
import iq.pharmacy.app.core.ProviderType.PHARMACY
import iq.pharmacy.app.core.ProviderType.RADIOLOGY

/**
 * بيانات مثال للنسخة التجريبية فقط: الأسماء والأسعار والتقييمات هنا غير حقيقية.
 * عند ربط الخادم يحل محلها دليل مقدمي الخدمة المسجلين.
 */
object DemoCatalog {
    val governorates = listOf(
        "بغداد", "البصرة", "نينوى", "أربيل", "السليمانية", "دهوك", "كركوك", "النجف", "كربلاء", "بابل",
        "ذي قار", "الأنبار", "ديالى", "صلاح الدين", "واسط", "ميسان", "المثنى", "القادسية", "حلبجة",
    )

    val baghdadAreas = listOf(
        "الكرادة", "المنصور", "زيونة", "الجادرية", "الأعظمية", "الكاظمية", "الحارثية", "مدينة الصدر",
        "الدورة", "حي الجامعة", "الشعب", "البياع", "العامرية", "بغداد الجديدة",
    )

    val specialties = listOf(
        "طب الأطفال", "باطنية", "علاج طبيعي", "نسائية وتوليد", "قلبية", "جلدية", "أسنان", "عيون",
        "عظام ومفاصل", "أنف وأذن وحنجرة", "جراحة عامة", "نفسية",
    )

    private val brands = mapOf(
        "paracetamol" to "بنادول Panadol، أدول Adol",
        "ibuprofen" to "بروفين Brufen، أدفيل Advil",
        "amoxicillin" to "أموكسيل Amoxil",
        "azithromycin" to "زيثروماكس Zithromax",
        "metformin" to "غلوكوفاج Glucophage",
        "glargine" to "لانتوس Lantus",
        "amlodipine" to "نورفاسك Norvasc",
        "losartan" to "كوزار Cozaar",
        "atorvastatin" to "ليبيتور Lipitor",
        "salbutamol" to "فنتولين Ventolin",
        "loratadine" to "كلاريتين Claritine",
        "cetirizine" to "زيرتك Zyrtec",
        "omeprazole" to "لوسك Losec",
        "ors" to "محلول الجفاف ORS",
        "vitaminc" to "ريدوكسون Redoxon",
        "paracetamolsyrup" to "أدول شراب Adol syrup",
        "diclofenac" to "فولتارين Voltaren",
        "mefenamic" to "بونستان Ponstan",
        "coamoxiclav" to "أوغمنتين Augmentin",
        "cefixime" to "سوبراكس Suprax",
        "ciprofloxacin" to "سيبرو Cipro",
        "metronidazole" to "فلاجيل Flagyl",
        "glimepiride" to "أماريل Amaryl",
        "sitagliptin" to "جانوفيا Januvia",
        "bisoprolol" to "كونكور Concor",
        "valsartan" to "ديوفان Diovan",
        "furosemide" to "لازكس Lasix",
        "rosuvastatin" to "كريستور Crestor",
        "montelukast" to "سينغولير Singulair",
        "desloratadine" to "إيريوس Aerius",
        "esomeprazole" to "نكسيوم Nexium",
        "domperidone" to "موتيليوم Motilium",
        "hyoscine" to "بسكوبان Buscopan",
        "fusidic" to "فيوسيدين Fucidin",
        "clotrimazole" to "كانستن Canesten",
        "levothyroxine" to "يوثيروكس Euthyrox",
    )

    val medicines = listOf(
        Medicine("paracetamol", "باراسيتامول 500 ملغم", "Paracetamol 500 mg", "20 حبة", "مسكنات"),
        Medicine("ibuprofen", "إيبوبروفين 400 ملغم", "Ibuprofen 400 mg", "20 حبة", "مسكنات"),
        Medicine("amoxicillin", "أموكسيسيلين 500 ملغم", "Amoxicillin 500 mg", "21 كبسولة", "مضادات حيوية", true),
        Medicine("azithromycin", "أزيثرومايسين 500 ملغم", "Azithromycin 500 mg", "3 حبات", "مضادات حيوية", true),
        Medicine("metformin", "ميتفورمين 500 ملغم", "Metformin 500 mg", "30 حبة", "السكري", true),
        Medicine("glargine", "إنسولين غلارجين قلم", "Insulin glargine pen", "قلم واحد", "السكري", true),
        Medicine("strips", "شرائط فحص السكر", "Glucose test strips", "50 شريطاً", "السكري"),
        Medicine("glucometer", "جهاز قياس السكر", "Blood glucose meter", "جهاز واحد", "أجهزة طبية"),
        Medicine("amlodipine", "أملوديبين 5 ملغم", "Amlodipine 5 mg", "30 حبة", "الضغط والقلب", true),
        Medicine("losartan", "لوسارتان 50 ملغم", "Losartan 50 mg", "30 حبة", "الضغط والقلب", true),
        Medicine("atorvastatin", "أتورفاستاتين 20 ملغم", "Atorvastatin 20 mg", "30 حبة", "الضغط والقلب", true),
        Medicine("bpmonitor", "جهاز قياس ضغط الدم", "Blood pressure monitor", "جهاز واحد", "أجهزة طبية"),
        Medicine("salbutamol", "سالبوتامول بخاخ", "Salbutamol inhaler", "200 جرعة", "الربو والحساسية", true),
        Medicine("loratadine", "لوراتادين 10 ملغم", "Loratadine 10 mg", "10 حبات", "الربو والحساسية"),
        Medicine("cetirizine", "سيتريزين 10 ملغم", "Cetirizine 10 mg", "10 حبات", "الربو والحساسية"),
        Medicine("omeprazole", "أوميبرازول 20 ملغم", "Omeprazole 20 mg", "14 كبسولة", "المعدة"),
        Medicine("ors", "محلول إماهة فموي", "Oral rehydration salts", "10 أكياس", "المعدة"),
        Medicine("vitamind", "فيتامين د3 1000 وحدة", "Vitamin D3 1000 IU", "60 كبسولة", "فيتامينات"),
        Medicine("vitaminc", "فيتامين سي 1000 ملغم فوار", "Vitamin C 1000 mg", "20 قرصاً", "فيتامينات"),
        Medicine("omega3", "أوميغا 3", "Omega 3", "60 كبسولة", "فيتامينات"),
        Medicine("iron", "حديد وحمض الفوليك", "Iron and folic acid", "30 حبة", "فيتامينات"),
        Medicine("tears", "قطرة مرطبة للعين", "Artificial tears", "10 مل", "العناية"),
        Medicine("sunscreen", "واقي شمس SPF 50", "Sunscreen SPF 50", "50 مل", "العناية"),
        Medicine("masks", "كمامات طبية", "Surgical masks", "50 قطعة", "العناية"),
        Medicine("paracetamolsyrup", "باراسيتامول شراب 120 ملغم", "Paracetamol 120 mg/5 ml", "100 مل", "مسكنات"),
        Medicine("ibuprofensyrup", "إيبوبروفين شراب 100 ملغم", "Ibuprofen 100 mg/5 ml", "100 مل", "مسكنات"),
        Medicine("diclofenac", "ديكلوفيناك 50 ملغم", "Diclofenac 50 mg", "20 حبة", "مسكنات", true),
        Medicine("mefenamic", "حمض الميفيناميك 500 ملغم", "Mefenamic acid 500 mg", "20 حبة", "مسكنات", true),
        Medicine("amoxicillinsyrup", "أموكسيسيلين شراب 250 ملغم", "Amoxicillin 250 mg/5 ml", "100 مل", "مضادات حيوية", true),
        Medicine("coamoxiclav", "أموكسيسيلين وكلافولانيك 625 ملغم", "Amoxicillin and clavulanic acid 625 mg", "14 حبة", "مضادات حيوية", true),
        Medicine("cefixime", "سيفيكسيم 400 ملغم", "Cefixime 400 mg", "5 كبسولات", "مضادات حيوية", true),
        Medicine("ciprofloxacin", "سيبروفلوكساسين 500 ملغم", "Ciprofloxacin 500 mg", "10 حبات", "مضادات حيوية", true),
        Medicine("metronidazole", "ميترونيدازول 500 ملغم", "Metronidazole 500 mg", "20 حبة", "مضادات حيوية", true),
        Medicine("nitrofurantoin", "نيتروفورانتوين 100 ملغم", "Nitrofurantoin 100 mg", "14 كبسولة", "مضادات حيوية", true),
        Medicine("glimepiride", "غليميبيريد 2 ملغم", "Glimepiride 2 mg", "30 حبة", "السكري", true),
        Medicine("sitagliptin", "سيتاغليبتين 100 ملغم", "Sitagliptin 100 mg", "28 حبة", "السكري", true),
        Medicine("bisoprolol", "بيسوبرولول 5 ملغم", "Bisoprolol 5 mg", "30 حبة", "الضغط والقلب", true),
        Medicine("valsartan", "فالسارتان 80 ملغم", "Valsartan 80 mg", "28 حبة", "الضغط والقلب", true),
        Medicine("aspirin", "أسبرين 100 ملغم", "Aspirin 100 mg", "30 حبة", "الضغط والقلب", true),
        Medicine("furosemide", "فوروسيميد 40 ملغم", "Furosemide 40 mg", "20 حبة", "الضغط والقلب", true),
        Medicine("rosuvastatin", "روزوفاستاتين 10 ملغم", "Rosuvastatin 10 mg", "28 حبة", "الضغط والقلب", true),
        Medicine("montelukast", "مونتيلوكاست 10 ملغم", "Montelukast 10 mg", "28 حبة", "الربو والحساسية", true),
        Medicine("desloratadine", "ديسلوراتادين 5 ملغم", "Desloratadine 5 mg", "10 حبات", "الربو والحساسية"),
        Medicine("pantoprazole", "بانتوبرازول 40 ملغم", "Pantoprazole 40 mg", "14 حبة", "المعدة", true),
        Medicine("esomeprazole", "إيزوميبرازول 40 ملغم", "Esomeprazole 40 mg", "14 حبة", "المعدة", true),
        Medicine("domperidone", "دومبيريدون 10 ملغم", "Domperidone 10 mg", "30 حبة", "المعدة", true),
        Medicine("hyoscine", "هيوسين بوتيل بروميد 10 ملغم", "Hyoscine butylbromide 10 mg", "20 حبة", "المعدة"),
        Medicine("calcium", "كالسيوم مع فيتامين د3", "Calcium with vitamin D3", "30 حبة", "فيتامينات"),
        Medicine("b12", "فيتامين ب12 1000 ميكروغرام", "Vitamin B12 1000 mcg", "30 حبة", "فيتامينات"),
        Medicine("hydrocortisone", "هيدروكورتيزون كريم 1%", "Hydrocortisone cream 1%", "15 غم", "الجلدية"),
        Medicine("fusidic", "حمض الفيوسيديك كريم 2%", "Fusidic acid cream 2%", "15 غم", "الجلدية", true),
        Medicine("clotrimazole", "كلوتريمازول كريم 1%", "Clotrimazole cream 1%", "20 غم", "الجلدية"),
        Medicine("levothyroxine", "ليفوثيروكسين 50 ميكروغرام", "Levothyroxine 50 mcg", "100 حبة", "الغدة الدرقية", true),
    ).map { it.copy(brands = brands[it.id].orEmpty()) }

    private val basePrices = mapOf(
        "paracetamol" to 1_500, "ibuprofen" to 2_500, "amoxicillin" to 5_000, "azithromycin" to 6_000,
        "metformin" to 4_500, "glargine" to 22_000, "strips" to 18_000, "glucometer" to 25_000,
        "amlodipine" to 4_000, "losartan" to 6_500, "atorvastatin" to 8_000, "bpmonitor" to 45_000,
        "salbutamol" to 6_000, "loratadine" to 2_500, "cetirizine" to 2_500, "omeprazole" to 4_000,
        "ors" to 3_000, "vitamind" to 9_000, "vitaminc" to 5_000, "omega3" to 14_000,
        "iron" to 5_500, "tears" to 6_000, "sunscreen" to 16_000, "masks" to 3_500,
        "paracetamolsyrup" to 2_000, "ibuprofensyrup" to 2_750, "diclofenac" to 2_500, "mefenamic" to 3_000,
        "amoxicillinsyrup" to 4_500, "coamoxiclav" to 9_000, "cefixime" to 8_500, "ciprofloxacin" to 4_500,
        "metronidazole" to 2_500, "nitrofurantoin" to 5_500, "glimepiride" to 5_000, "sitagliptin" to 24_000,
        "bisoprolol" to 6_000, "valsartan" to 8_500, "aspirin" to 2_000, "furosemide" to 2_500,
        "rosuvastatin" to 10_000, "montelukast" to 9_000, "desloratadine" to 4_000, "pantoprazole" to 4_500,
        "esomeprazole" to 7_000, "domperidone" to 3_000, "hyoscine" to 3_000, "calcium" to 6_000,
        "b12" to 6_500, "hydrocortisone" to 2_500, "fusidic" to 4_000, "clotrimazole" to 3_000,
        "levothyroxine" to 7_000,
    )

    fun suggestedPrice(medicineId: String): Int = basePrices[medicineId] ?: 5_000

    /** مخزون مثال: سعر كل صيدلية يختلف قليلاً، وبعض الأدوية غير متوفر عندها. */
    private fun stock(seed: Int): List<StockItem> = medicines.mapIndexedNotNull { index, medicine ->
        val mix = (index * 7 + seed * 5) % 11
        if (mix == 3) return@mapIndexedNotNull null
        val base = suggestedPrice(medicine.id)
        val step = maxOf(250, base * 6 / 100 / 250 * 250)
        // الصيدليات الأربع تأخذ أربع درجات مختلفة، فتظهر فائدة المقارنة
        val price = base + ((index + seed) % 4 - 1) * step
        StockItem(medicine.id, price, available = mix != 8)
    }

    private val allDay = Schedule(days = (1..7).toSet(), startMinute = 0, endMinute = 24 * 60)
    private val shopHours = Schedule(days = (1..7).toSet(), startMinute = 9 * 60, endMinute = 23 * 60)
    private val dayHours = Schedule(days = setOf(6, 7, 1, 2, 3, 4), startMinute = 8 * 60, endMinute = 20 * 60)

    private fun evening(fromHour: Int, toHour: Int, vararg days: Int = intArrayOf(6, 7, 1, 2, 3, 4)) =
        Schedule(days = days.toSet(), startMinute = fromHour * 60, endMinute = toHour * 60)

    private val pharmacies = listOf(
        Provider(
            id = "ph-shifa", type = PHARMACY, name = "صيدلية الشفاء", governorate = "بغداد", area = "الكرادة",
            distanceKm = 1.2, rating = 4.7, ratingCount = 186, confirmedVisits = 1_240, schedule = shopHours,
            stock = stock(1), deliveryFee = 2_000, about = "توصيل داخل الكرادة والجادرية.",
        ),
        Provider(
            id = "ph-noor", type = PHARMACY, name = "صيدلية النور", governorate = "بغداد", area = "الجادرية",
            distanceKm = 2.1, rating = 4.5, ratingCount = 94, confirmedVisits = 610, schedule = allDay,
            stock = stock(2), deliveryFee = 2_500, nightDuty = true, about = "صيدلية خافرة تعمل ليلاً ونهاراً.",
        ),
        Provider(
            id = "ph-rafidain", type = PHARMACY, name = "صيدلية الرافدين", governorate = "بغداد", area = "المنصور",
            distanceKm = 3.4, rating = 4.6, ratingCount = 132, confirmedVisits = 890, schedule = shopHours,
            stock = stock(3), deliveryFee = 3_000, about = "أدوية الأمراض المزمنة والأجهزة الطبية.",
        ),
        Provider(
            id = "ph-amal", type = PHARMACY, name = "صيدلية الأمل", governorate = "بغداد", area = "زيونة",
            distanceKm = 4.0, rating = 4.3, ratingCount = 71, confirmedVisits = 402, schedule = shopHours,
            stock = stock(4), deliveryFee = 2_500, about = "توصيل إلى زيونة والمناطق القريبة.",
        ),
    )

    private val doctors = listOf(
        Provider(
            id = "dr-ali", type = DOCTOR, name = "د. علي حسن", specialty = "طب الأطفال", governorate = "بغداد",
            area = "الكرادة", distanceKm = 0.8, fee = 15_000, rating = 4.9, ratingCount = 212, confirmedVisits = 940,
            schedule = evening(16, 21), about = "متابعة نمو الطفل واللقاحات والأمراض الشائعة عند الأطفال.",
        ),
        Provider(
            id = "dr-zainab", type = DOCTOR, name = "د. زينب كريم", specialty = "علاج طبيعي", governorate = "بغداد",
            area = "الكرادة", distanceKm = 1.4, fee = 20_000, rating = 4.8, ratingCount = 168, confirmedVisits = 1_130,
            schedule = evening(15, 20), about = "تأهيل بعد الإصابات والعمليات، وآلام الظهر والرقبة.",
        ),
        Provider(
            id = "dr-haider", type = DOCTOR, name = "د. حيدر جاسم", specialty = "باطنية", governorate = "بغداد",
            area = "المنصور", distanceKm = 3.1, fee = 25_000, rating = 4.6, ratingCount = 143, confirmedVisits = 780,
            schedule = evening(17, 21), about = "أمراض الجهاز الهضمي ومتابعة الضغط والسكري.",
        ),
        Provider(
            id = "dr-sara", type = DOCTOR, name = "د. سارة محمود", specialty = "نسائية وتوليد", governorate = "بغداد",
            area = "زيونة", distanceKm = 3.9, fee = 25_000, rating = 4.7, ratingCount = 190, confirmedVisits = 860,
            schedule = evening(15, 20, 6, 7, 1, 2, 3), about = "متابعة الحمل والولادة والفحص الدوري.",
        ),
        Provider(
            id = "dr-ahmed", type = DOCTOR, name = "د. أحمد عبد الله", specialty = "قلبية", governorate = "بغداد",
            area = "الحارثية", distanceKm = 4.6, fee = 30_000, rating = 4.8, ratingCount = 121, confirmedVisits = 530,
            schedule = evening(16, 20, 6, 7, 2, 3, 4), about = "تخطيط القلب والإيكو ومتابعة ارتفاع الضغط.",
        ),
        Provider(
            id = "dr-maryam", type = DOCTOR, name = "د. مريم صالح", specialty = "جلدية", governorate = "بغداد",
            area = "المنصور", distanceKm = 3.6, fee = 20_000, rating = 4.4, ratingCount = 88, confirmedVisits = 415,
            schedule = evening(16, 21), about = "أمراض الجلد والشعر وحساسية البشرة.",
        ),
        Provider(
            id = "dr-omar", type = DOCTOR, name = "د. عمر فاضل", specialty = "أسنان", governorate = "بغداد",
            area = "الجادرية", distanceKm = 2.3, fee = 15_000, rating = 4.5, ratingCount = 104, confirmedVisits = 690,
            schedule = evening(14, 21), about = "حشوات وتنظيف وتقويم الأسنان.",
        ),
        Provider(
            id = "dr-noor", type = DOCTOR, name = "د. نور عادل", specialty = "عيون", governorate = "بغداد",
            area = "الأعظمية", distanceKm = 5.8, fee = 20_000, rating = 4.6, ratingCount = 77, confirmedVisits = 350,
            schedule = evening(15, 19, 6, 1, 3), about = "فحص النظر وجفاف العين ومتابعة شبكية مرضى السكري.",
        ),
        Provider(
            id = "dr-karrar", type = DOCTOR, name = "د. كرار مهدي", specialty = "عظام ومفاصل", governorate = "بغداد",
            area = "الكاظمية", distanceKm = 7.2, fee = 25_000, rating = 4.7, ratingCount = 115, confirmedVisits = 640,
            schedule = evening(16, 21, 7, 1, 2, 3, 4), about = "الكسور وخشونة الركبة وآلام المفاصل.",
        ),
    )

    val labServices = listOf(
        Service("cbc", "صورة دم كاملة CBC", 10_000),
        Service("sugar", "سكر صائم", 3_000),
        Service("kidney", "وظائف الكلى", 12_000),
        Service("liver", "وظائف الكبد", 15_000),
        Service("tsh", "الغدة الدرقية TSH", 15_000),
        Service("vitd", "فيتامين د", 25_000),
        Service("full", "باقة التحاليل الشاملة", 60_000),
    )

    val radiologyServices = listOf(
        Service("us-abdomen", "سونار البطن والحوض", 25_000),
        Service("xray-chest", "أشعة سينية للصدر", 15_000),
        Service("echo", "إيكو القلب", 40_000),
        Service("ct", "مفراس", 75_000),
        Service("mri", "رنين مغناطيسي", 125_000),
    )

    val hospitalServices = listOf(
        Service("internal", "استشارية الباطنية", 25_000),
        Service("surgery", "استشارية الجراحة", 30_000),
        Service("gyn", "استشارية النسائية", 30_000),
        Service("checkup", "فحص شامل", 100_000),
    )

    private val centers = listOf(
        Provider(
            id = "lab-hayat", type = LAB, name = "مختبر الحياة", governorate = "بغداد", area = "المنصور",
            distanceKm = 3.5, rating = 4.6, ratingCount = 98, confirmedVisits = 720, schedule = dayHours,
            services = labServices, homeVisit = true, about = "سحب العينة من المنزل داخل بغداد.",
        ),
        Provider(
            id = "lab-diqqa", type = LAB, name = "مختبر الدقة", governorate = "بغداد", area = "الكرادة",
            distanceKm = 1.1, rating = 4.4, ratingCount = 63, confirmedVisits = 380, schedule = dayHours,
            services = labServices.dropLast(1), about = "نتائج التحاليل الاعتيادية في اليوم نفسه.",
        ),
        Provider(
            id = "ray-noor", type = RADIOLOGY, name = "مركز النور للأشعة", governorate = "بغداد", area = "زيونة",
            distanceKm = 4.0, rating = 4.5, ratingCount = 81, confirmedVisits = 540, schedule = dayHours,
            services = radiologyServices, about = "سونار وأشعة سينية ومفراس ورنين.",
        ),
        Provider(
            id = "ray-ruya", type = RADIOLOGY, name = "مركز الرؤية للسونار", governorate = "بغداد", area = "المنصور",
            distanceKm = 3.2, rating = 4.7, ratingCount = 59, confirmedVisits = 310, schedule = dayHours,
            services = radiologyServices.take(3), about = "سونار البطن والحمل وإيكو القلب.",
        ),
        Provider(
            id = "hos-nakhla", type = HOSPITAL, name = "مستشفى النخلة الأهلي", governorate = "بغداد", area = "الكرادة",
            distanceKm = 2.7, rating = 4.3, ratingCount = 156, confirmedVisits = 1_020, schedule = dayHours,
            services = hospitalServices, about = "استشاريات وعمليات وطوارئ على مدار الساعة.",
        ),
        Provider(
            id = "hos-sidra", type = HOSPITAL, name = "مستشفى السدرة الأهلي", governorate = "بغداد", area = "الحارثية",
            distanceKm = 4.9, rating = 4.5, ratingCount = 119, confirmedVisits = 830, schedule = dayHours,
            services = hospitalServices, about = "أجنحة خاصة وعمليات صغرى وكبرى.",
        ),
    )

    val providers: List<Provider> = pharmacies + doctors + centers

    fun offers(today: Long): List<Offer> = listOf(
        Offer(
            "of-1", "ph-shifa", PHARMACY, "خصم 10%", "خصم على الفيتامينات والمكملات",
            "صيدلية الشفاء · الكرادة · 1.2 كم", today + 9, "توصيل مجاني",
        ),
        Offer(
            "of-2", "lab-hayat", LAB, "خصم 20%", "باقة التحاليل الشاملة",
            "مختبر الحياة · المنصور · 3.5 كم", today + 22, "سحب العينة من المنزل",
        ),
        Offer(
            "of-3", "dr-ali", DOCTOR, "كشفية مخفضة", "الكشف الأول بـ 15,000 د.ع",
            "د. علي حسن · أطفال · الكرادة · 0.8 كم", today + 17,
        ),
        Offer(
            "of-4", "ray-noor", RADIOLOGY, "خصم 15%", "سونار البطن والحوض",
            "مركز النور للأشعة · زيونة · 4.0 كم", today + 38,
        ),
        Offer(
            "of-5", "hos-nakhla", HOSPITAL, "باقة", "فحص شامل مع مراجعة النتائج",
            "مستشفى النخلة الأهلي · الكرادة · 2.7 كم", today + 30,
        ),
    )

    fun seasonTitle(month: Int): String = when (month) {
        11, 12 -> "عروض نهاية العام"
        1 -> "عروض بداية العام"
        else -> "عروض الموسم"
    }

    /** خدمات مبدئية تظهر للمختبر أو المركز عند التسجيل، ويعدّلها كما يريد. */
    fun starterServices(type: ProviderType): List<Service> = when (type) {
        LAB -> labServices
        RADIOLOGY -> radiologyServices
        HOSPITAL -> hospitalServices
        else -> emptyList()
    }

    /** بضاعة مثال للصيدلية الجديدة، بكميات وتواريخ انتهاء مختلفة. */
    fun starterStock(today: Long): List<StockItem> = listOf(
        Triple("paracetamol", 46, 580L), Triple("ibuprofen", 31, 430L), Triple("amoxicillin", 18, 330L), Triple("metformin", 28, 610L),
        Triple("amlodipine", 24, 670L), Triple("vitamind", 11, 730L), Triple("vitaminc", 3, 62L), Triple("strips", 9, 390L),
    ).map { (id, quantity, days) -> StockItem(id, suggestedPrice(id), quantity = quantity, expiresOn = today + days) }
}
