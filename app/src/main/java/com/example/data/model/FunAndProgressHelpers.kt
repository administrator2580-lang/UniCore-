package com.example.data.model

import java.util.Locale
import kotlin.math.roundToInt

data class FunTriviaQuestion(
    val id: String,
    val categoryAr: String,
    val categoryEn: String,
    val qAr: String,
    val qEn: String,
    val optionsAr: List<String>,
    val optionsEn: List<String>,
    val correctIdx: Int,
    val courseId: String? = null,
    val explanationAr: String = "",
    val explanationEn: String = "",
    val isCurriculumQuestion: Boolean = false
)

object FunTriviaEngine {
    const val ROUND_PERIOD_MILLIS = 43_200_000L // 12 hours UTC

    fun currentRoundId(nowMillis: Long = System.currentTimeMillis()): Long =
        nowMillis / ROUND_PERIOD_MILLIS

    fun nextRefreshMillis(roundId: Long): Long =
        (roundId + 1L) * ROUND_PERIOD_MILLIS

    fun targetQuestionCount(roundsCompleted: Int): Int =
        (3 + roundsCompleted).coerceIn(3, 10)

    fun formatCountdown(remainingMillis: Long): String {
        val totalSec = (remainingMillis.coerceAtLeast(0L)) / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun shuffleOptions(question: FunTriviaQuestion, seed: Long): FunTriviaQuestion {
        val count = minOf(question.optionsAr.size, question.optionsEn.size)
        if (count <= 1) return question
        val indices = (0 until count).toMutableList()
        indices.shuffle(kotlin.random.Random(seed))
        val safeOriginalCorrect = question.correctIdx.coerceIn(0, count - 1)
        val newCorrectIdx = indices.indexOf(safeOriginalCorrect).coerceAtLeast(0)
        return question.copy(
            optionsAr = indices.map { question.optionsAr[it] },
            optionsEn = indices.map { question.optionsEn[it] },
            correctIdx = newCorrectIdx
        )
    }

    fun selectRoundQuestions(
        roundId: Long,
        count: Int,
        seenQuestionIds: Set<String>
    ): Pair<List<FunTriviaQuestion>, Boolean> {
        val safeCount = count.coerceIn(3, 10)
        val unseen = BANK.filter { it.id !in seenQuestionIds }
        val resetSeen = unseen.size < safeCount
        val pool = if (resetSeen) BANK else unseen

        // Deterministic permutation seeded cleanly by roundId + size
        val seeded = pool.sortedBy { q ->
            val h = (q.id.hashCode().toLong() * 1103515245L + roundId * 12345L) and 0x7FFFFFFFL
            h
        }
        val selected = seeded.take(safeCount).mapIndexed { idx, q ->
            val optSeed = (roundId * 6364136223846793005L) xor
                (q.id.hashCode().toLong() * 1442695040888963407L) xor
                (idx.toLong() + 1L)
            shuffleOptions(q, optSeed)
        }
        return selected to resetSeen
    }

    fun findById(id: String, roundId: Long? = null): FunTriviaQuestion? {
        val base = BANK.firstOrNull { it.id == id } ?: return null
        return if (roundId != null) {
            val optSeed = (roundId * 6364136223846793005L) xor
                (base.id.hashCode().toLong() * 1442695040888963407L) xor
                (base.optionsEn.size.toLong())
            shuffleOptions(base, optSeed)
        } else {
            base
        }
    }

    fun fromChallengeQuestion(cq: ChallengeQuestion): FunTriviaQuestion {
        val cleanTitle = cq.courseTitle.ifBlank { "Course" }
        val cleanOpts = cq.options.ifEmpty { listOf("True", "False") }
        return FunTriviaQuestion(
            id = "cq_${cq.id}",
            categoryAr = cleanTitle,
            categoryEn = cleanTitle,
            qAr = cq.question,
            qEn = cq.question,
            optionsAr = cleanOpts,
            optionsEn = cleanOpts,
            correctIdx = cq.correctIdx.coerceIn(0, cleanOpts.lastIndex),
            courseId = cq.courseId,
            explanationAr = cq.explanation,
            explanationEn = cq.explanation,
            isCurriculumQuestion = true
        )
    }

    fun filterQuestionsForUser(
        challengeQuestions: List<ChallengeQuestion>,
        studentCourses: List<Course>,
        userProfile: UserProfile?,
        userRole: UserRole
    ): List<FunTriviaQuestion> {
        val visibleCourseIds = studentCourses
            .filter { course ->
                AcademicScopeFilter.matchesStudentScope(
                    userProfile = userProfile,
                    userRole = userRole,
                    itemDeptId = course.departmentId,
                    itemDeptName = course.departmentName,
                    itemYear = course.academicYear,
                    itemSection = course.sectionName,
                    itemCourseId = course.id
                )
            }
            .map { it.id }
            .toSet()

        return challengeQuestions
            .asSequence()
            .filter { it.published && it.question.isNotBlank() && it.options.size >= 2 }
            .filter { q ->
                if (userRole != UserRole.STUDENT) {
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = q.departmentId,
                        itemDeptName = q.departmentName,
                        itemYear = q.academicYear,
                        itemSection = q.sectionName,
                        itemCourseId = q.courseId
                    )
                } else {
                    val scopeOk = AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = q.departmentId,
                        itemDeptName = q.departmentName,
                        itemYear = q.academicYear,
                        itemSection = q.sectionName,
                        itemCourseId = q.courseId
                    )
                    scopeOk && (visibleCourseIds.isEmpty() || q.courseId in visibleCourseIds || q.academicYear.equals("ALL", ignoreCase = true))
                }
            }
            .map { fromChallengeQuestion(it) }
            .toList()
    }

    fun buildCourseFallbackQuestions(
        studentCourses: List<Course>,
        userProfile: UserProfile?,
        userRole: UserRole
    ): List<FunTriviaQuestion> {
        val scopedCourses = studentCourses.filter { course ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = course.departmentId,
                itemDeptName = course.departmentName,
                itemYear = course.academicYear,
                itemSection = course.sectionName,
                itemCourseId = course.id
            )
        }
        if (scopedCourses.isEmpty()) return emptyList()

        val list = mutableListOf<FunTriviaQuestion>()
        scopedCourses.forEach { c ->
            val cleanTitle = c.title.trim()
            if (cleanTitle.length < 2) return@forEach
            val deptLabelAr = c.departmentName?.takeIf { it.isNotBlank() } ?: "القسم العام"
            val deptLabelEn = c.departmentName?.takeIf { it.isNotBlank() } ?: "General Department"
            val yearLabelAr = c.academicYear?.takeIf { it.isNotBlank() && !it.equals("ALL", true) } ?: "كل الفرق"
            val yearLabelEn = c.academicYear?.takeIf { it.isNotBlank() && !it.equals("ALL", true) } ?: "All Years"

            if (c.description.trim().length >= 12) {
                val snippet = c.description.trim().take(120)
                list.add(
                    FunTriviaQuestion(
                        id = "course_desc_${c.id}",
                        categoryAr = cleanTitle,
                        categoryEn = cleanTitle,
                        qAr = "أي وصف يطابق موضوع ومحتوى مقرر «$cleanTitle»؟",
                        qEn = "Which description matches the scope of \"$cleanTitle\"?",
                        optionsAr = listOf(
                            snippet,
                            "تدريب عملي منفصل عن مقررات $deptLabelAr",
                            "أنشطة إدارية عامة غير مقررة على $yearLabelAr"
                        ),
                        optionsEn = listOf(
                            snippet,
                            "Unrelated lab orientation outside $deptLabelEn",
                            "General administrative guidelines not tied to $yearLabelEn"
                        ),
                        correctIdx = 0,
                        courseId = c.id,
                        explanationAr = "وفق توصيف مقرر $cleanTitle ($yearLabelAr): $snippet",
                        explanationEn = "Per $cleanTitle ($yearLabelEn) syllabus: $snippet",
                        isCurriculumQuestion = true
                    )
                )
            }
            if (c.hasAttachment && !c.attachmentName.isNullOrBlank()) {
                val attName = c.attachmentName.trim()
                list.add(
                    FunTriviaQuestion(
                        id = "course_file_${c.id}",
                        categoryAr = cleanTitle,
                        categoryEn = cleanTitle,
                        qAr = "ما اسم الملف العلمي المعتمد المرفوع حالياً لمقرر «$cleanTitle»؟",
                        qEn = "Which official study file is attached for \"$cleanTitle\"?",
                        optionsAr = listOf(attName, "لا توجد ملفات مرفوعة للمادة", "ملف إرشادات عامة فقط"),
                        optionsEn = listOf(attName, "No study file uploaded", "General campus notice only"),
                        correctIdx = 0,
                        courseId = c.id,
                        explanationAr = "الملف المرفوع لمقرر $cleanTitle هو: $attName، ويمكنك تلخيصه في المساعد الذكي.",
                        explanationEn = "The uploaded material for $cleanTitle is $attName (ready in AI Tutor).",
                        isCurriculumQuestion = true
                    )
                )
            }
        }
        return list
    }

    fun selectCurriculumRoundQuestions(
        roundId: Long,
        count: Int,
        seenQuestionIds: Set<String>,
        challengeQuestions: List<ChallengeQuestion>,
        studentCourses: List<Course>,
        userProfile: UserProfile?,
        userRole: UserRole
    ): Pair<List<FunTriviaQuestion>, Boolean> {
        val dbPool = filterQuestionsForUser(challengeQuestions, studentCourses, userProfile, userRole)
        val courseFallback = if (dbPool.isEmpty()) {
            buildCourseFallbackQuestions(studentCourses, userProfile, userRole)
        } else {
            emptyList()
        }
        val activePool = when {
            dbPool.isNotEmpty() -> dbPool
            courseFallback.isNotEmpty() -> courseFallback
            else -> BANK
        }

        val targetSize = if (dbPool.isNotEmpty()) {
            count.coerceIn(1, 10).coerceAtMost(activePool.size)
        } else {
            count.coerceIn(3, 10).coerceAtMost(activePool.size.coerceAtLeast(1))
        }

        val unseen = activePool.filter { it.id !in seenQuestionIds }
        val resetSeen = unseen.size < targetSize
        val candidatePool = if (resetSeen) activePool else unseen

        val seeded = candidatePool.sortedBy { q ->
            (q.id.hashCode().toLong() * 1103515245L + roundId * 12345L) and 0x7FFFFFFFL
        }
        val selected = seeded.take(targetSize).mapIndexed { idx, q ->
            val optSeed = (roundId * 6364136223846793005L) xor
                (q.id.hashCode().toLong() * 1442695040888963407L) xor
                (idx.toLong() + 1L)
            shuffleOptions(q, optSeed)
        }
        return selected to resetSeen
    }

    fun findCurriculumQuestionById(
        id: String,
        roundId: Long? = null,
        challengeQuestions: List<ChallengeQuestion> = emptyList(),
        studentCourses: List<Course> = emptyList(),
        userProfile: UserProfile? = null,
        userRole: UserRole = UserRole.STUDENT
    ): FunTriviaQuestion? {
        val raw = if (id.startsWith("cq_")) {
            challengeQuestions.firstOrNull { "cq_${it.id}" == id }?.let { fromChallengeQuestion(it) }
        } else {
            buildCourseFallbackQuestions(studentCourses, userProfile, userRole).firstOrNull { it.id == id }
                ?: BANK.firstOrNull { it.id == id }
        } ?: return null

        return if (roundId != null) {
            val optSeed = (roundId * 6364136223846793005L) xor
                (raw.id.hashCode().toLong() * 1442695040888963407L) xor
                (raw.optionsEn.size.toLong())
            shuffleOptions(raw, optSeed)
        } else {
            raw
        }
    }

    fun defaultExplanation(question: FunTriviaQuestion, isArabic: Boolean): String {
        val explicit = if (isArabic) question.explanationAr else question.explanationEn
        if (explicit.isNotBlank()) return explicit
        val opts = if (isArabic) question.optionsAr else question.optionsEn
        val answer = opts.getOrNull(question.correctIdx).orEmpty()
        val courseLabel = if (isArabic) question.categoryAr else question.categoryEn
        return if (isArabic) {
            "الإجابة الصحيحة في $courseLabel هي: $answer"
        } else {
            "Correct answer in $courseLabel: $answer"
        }
    }

    val BANK: List<FunTriviaQuestion> = listOf(
        FunTriviaQuestion("q01", "طاقة متجددة", "Renewable Energy", "أي قانون يربط بين الجهد (V) والتيار (I) والمقاومة (R)؟", "Which law relates Voltage (V), Current (I), and Resistance (R)?", listOf("قانون أوم (V = I×R)", "قانون بويل", "قانون كبلر"), listOf("Ohm's Law (V = I×R)", "Boyle's Law", "Kepler's Law"), 0),
        FunTriviaQuestion("q02", "طاقة متجددة", "Renewable Energy", "ما الظاهرة الفيزيائية المسؤولة عن توليد الكهرباء في الخلايا الشمسية؟", "Which physical effect generates electricity in solar PV cells?", listOf("التأثير الكهروضوئي", "الاحتكاك المغناطيسي", "التوصيل الحراري"), listOf("Photovoltaic effect", "Magnetic friction", "Thermal conduction"), 0),
        FunTriviaQuestion("q03", "طاقة متجددة", "Renewable Energy", "أي وحدة تُقاس بها القدرة الكهربائية الفعّالة؟", "Which unit measures active electrical power?", listOf("الأوم (Ω)", "الواط (Watt)", "الكولوم (C)"), listOf("Ohm (Ω)", "Watt (W)", "Coulomb (C)"), 1),
        FunTriviaQuestion("q04", "طاقة متجددة", "Renewable Energy", "ما الجهاز الذي يحوّل التيار المستمر (DC) من الألواح الشمسية إلى تيار متردد (AC)؟", "Which device converts DC from solar panels into AC power?", listOf("العاكس (Inverter)", "المقوّم (Rectifier)", "المكثف (Capacitor)"), listOf("Inverter", "Rectifier", "Capacitor"), 0),
        FunTriviaQuestion("q05", "طاقة متجددة", "Renewable Energy", "تتناسب طاقة الرياح المتاحة في التوربين طردياً مع:", "Available wind power in a turbine is proportional to:", listOf("مكعب سرعة الرياح (v³)", "سرعة الرياح خطياً (v)", "جذر سرعة الرياح"), listOf("Cube of wind speed (v³)", "Linear wind speed (v)", "Square root of speed"), 0),
        FunTriviaQuestion("q06", "طاقة متجددة", "Renewable Energy", "ما الحد الأقصى النظري لكفاءة توربين الرياح المعروف بحد بيتز (Betz Limit)؟", "What is the theoretical maximum efficiency of a wind turbine (Betz Limit)?", listOf("59.3%", "100%", "25%"), listOf("59.3%", "100%", "25%"), 0),
        FunTriviaQuestion("q07", "طاقة متجددة", "Renewable Energy", "أي معدن يُستخدم بكثرة في صناعة بطاريات السيارات الكهربائية؟", "Which metal is key in modern EV batteries?", listOf("الليثيوم", "الزئبق", "الرصاص النقي"), listOf("Lithium", "Mercury", "Pure Lead"), 0),
        FunTriviaQuestion("q08", "طاقة متجددة", "Renewable Energy", "ما العنصر الأساسي في تصنيع معظم الخلايا الشمسية التجارية؟", "What semiconductor material dominates commercial solar cells?", listOf("السيليكون", "النحاس", "الألومنيوم"), listOf("Silicon", "Copper", "Aluminum"), 0),
        FunTriviaQuestion("q09", "فيزياء وهندسة", "Physics & Eng.", "ما تردد الشبكة الكهربائية القياسي في مصر والشرق الأوسط؟", "What is the standard grid AC frequency in Egypt and Europe?", listOf("50 هرتز", "60 هرتز", "100 هرتز"), listOf("50 Hz", "60 Hz", "100 Hz"), 0),
        FunTriviaQuestion("q10", "فيزياء وهندسة", "Physics & Eng.", "إذا زادت مقاومة دائرة إلى الضعف مع ثبوت الجهد، فإن التيار:", "If resistance doubles while voltage stays constant, current:", listOf("يقل إلى النصف", "يتضاعف", "لا يتغير"), listOf("Halves", "Doubles", "Stays constant"), 0),
        FunTriviaQuestion("q11", "فيزياء وهندسة", "Physics & Eng.", "ما وحدة قياس السعة الكهربائية للمكثف؟", "What is the SI unit of electrical capacitance?", listOf("الفاراد (F)", "الهنري (H)", "التسلا (T)"), listOf("Farad (F)", "Henry (H)", "Tesla (T)"), 0),
        FunTriviaQuestion("q12", "فيزياء وهندسة", "Physics & Eng.", "أي قانون ينص على أن مجموع التيارات الداخلة لعقدة يساوي مجموع الخارجة منها؟", "Which law states sum of currents entering a node equals sum leaving?", listOf("قانون كيرشوف للتيار (KCL)", "قانون فاراداي", "قانون سنيل"), listOf("Kirchhoff's Current Law (KCL)", "Faraday's Law", "Snell's Law"), 0),
        FunTriviaQuestion("q13", "تقنية وبرمجة", "Tech & CS", "ما التعقيد الزمني لخوارزمية البحث الثنائي (Binary Search)؟", "What is the time complexity of Binary Search?", listOf("O(log n)", "O(n²)", "O(n!)"), listOf("O(log n)", "O(n²)", "O(n!)"), 0),
        FunTriviaQuestion("q14", "تقنية وبرمجة", "Tech & CS", "أي هيكل بيانات يتبع مبدأ LIFO (الأخير دخولاً أول خروجاً)؟", "Which data structure follows LIFO (Last In, First Out)?", listOf("المكدس (Stack)", "الطابور (Queue)", "الشجرة الثنائية"), listOf("Stack", "Queue", "Binary Tree"), 0),
        FunTriviaQuestion("q15", "تقنية وبرمجة", "Tech & CS", "ما البروتوكول الآمن لتشفير تصفح المواقع عبر الشبكة؟", "Which protocol provides encrypted web communication?", listOf("HTTPS / TLS", "HTTP Plain", "Telnet"), listOf("HTTPS / TLS", "HTTP Plain", "Telnet"), 0),
        FunTriviaQuestion("q16", "تقنية وبرمجة", "Tech & CS", "كم عدد البتات (Bits) في البايت الواحد (Byte)؟", "How many bits make one Byte?", listOf("8 بت", "16 بت", "4 بت"), listOf("8 bits", "16 bits", "4 bits"), 0),
        FunTriviaQuestion("q17", "تقنية وبرمجة", "Tech & CS", "ما القيمة العشرية للرقم الثنائي 1010؟", "What is the decimal value of binary 1010?", listOf("10", "8", "12"), listOf("10", "8", "12"), 0),
        FunTriviaQuestion("q18", "تقنية وبرمجة", "Tech & CS", "أي لغة برمجة رسمية يُبنى بها أندرويد الحديث مع Jetpack Compose؟", "Which official language powers modern Android with Jetpack Compose?", listOf("Kotlin", "Pascal", "COBOL"), listOf("Kotlin", "Pascal", "COBOL"), 0),
        FunTriviaQuestion("q19", "منطق ورياضيات", "Logic & Math", "ما العدد الأولي التالي بعد الرقم 13؟", "What is the next prime number after 13?", listOf("17", "15", "19"), listOf("17", "15", "19"), 0),
        FunTriviaQuestion("q20", "منطق ورياضيات", "Logic & Math", "إذا كان 3x + 6 = 21، فما قيمة x؟", "If 3x + 6 = 21, what is x?", listOf("5", "7", "3"), listOf("5", "7", "3"), 0),
        FunTriviaQuestion("q21", "منطق ورياضيات", "Logic & Math", "ما مجموع زوايا المثلث الداخلية بالدرجات؟", "What is the sum of interior angles in any triangle?", listOf("180°", "360°", "90°"), listOf("180°", "360°", "90°"), 0),
        FunTriviaQuestion("q22", "منطق ورياضيات", "Logic & Math", "في المتسلسلة: 2، 6، 12، 20، 30 ... ما الرقم التالي؟", "In the sequence 2, 6, 12, 20, 30... what comes next?", listOf("42", "38", "40"), listOf("42", "38", "40"), 0),
        FunTriviaQuestion("q23", "منطق ورياضيات", "Logic & Math", "ما قيمة sin(90°) في حساب المثلثات؟", "What is the value of sin(90°)?", listOf("1", "0", "0.5"), listOf("1", "0", "0.5"), 0),
        FunTriviaQuestion("q24", "مهارات الدراسة", "Study Skills", "كم دقيقة تستمر جلسة التركيز الكلاسيكية في تقنية بومودورو؟", "How long is one classic Pomodoro focus interval?", listOf("25 دقيقة", "75 دقيقة", "5 دقائق"), listOf("25 minutes", "75 minutes", "5 minutes"), 0),
        FunTriviaQuestion("q25", "مهارات الدراسة", "Study Skills", "أي أسلوب علمي أثبت كفاءته في تثبيت الحفظ طويل المدى؟", "Which technique is proven for long-term memory retention?", listOf("التكرار المتباعد (Spaced Repetition)", "القراءة السريعة لمرة واحدة", "السهر المتواصل قبل الامتحان"), listOf("Spaced Repetition", "Single-pass skimming", "All-night cramming"), 0),
        FunTriviaQuestion("q26", "علوم وبيئة", "Science & Env.", "أي غاز يشكل النسبة الأكبر من الغلاف الجوي للأرض (~78%)؟", "Which gas makes up ~78% of Earth's atmosphere?", listOf("النيتروجين", "الأكسجين", "ثاني أكسيد الكربون"), listOf("Nitrogen", "Oxygen", "Carbon Dioxide"), 0),
        FunTriviaQuestion("q27", "علوم وبيئة", "Science & Env.", "ما اسم الطاقة المستخلصة من حرارة باطن الأرض؟", "What is energy harnessed from Earth's internal heat called?", listOf("الطاقة الحرارية الأرضية (Geothermal)", "طاقة المد والجزر", "طاقة الكتلة الحيوية"), listOf("Geothermal Energy", "Tidal Energy", "Biomass Energy"), 0),
        FunTriviaQuestion("q28", "علوم وبيئة", "Science & Env.", "ما المقصود بالهيدروجين الأخضر (Green Hydrogen)؟", "How is Green Hydrogen produced?", listOf("تحليل الماء كهربائياً باستخدام طاقة متجددة", "حرق الغاز الطبيعي مباشرة", "تكرير الفحم الحجري"), listOf("Water electrolysis powered by renewables", "Burning natural gas", "Coal gasification"), 0),
        FunTriviaQuestion("q29", "فيزياء وهندسة", "Physics & Eng.", "وحدة قياس شدة الإضاءة الشمسية الساقطة على المتر المربع (Irradiance) هي:", "Solar irradiance per unit area is measured in:", listOf("W/m²", "km/h", "kg/m³"), listOf("W/m²", "km/h", "kg/m³"), 0),
        FunTriviaQuestion("q30", "فيزياء وهندسة", "Physics & Eng.", "ما زاوية الميل المثلى غالباً للألواح الشمسية الثابتة في مصر تقريباً؟", "Roughly what fixed tilt angle matches Cairo's latitude (~30°N)?", listOf("حوالي 30 درجة باتجاه الجنوب", "90 درجة عمودية باتجاه الشمال", "0 درجة مقلوبة"), listOf("Around 30° facing South", "90° facing North", "0° inverted"), 0),
        FunTriviaQuestion("q31", "تقنية وبرمجة", "Tech & CS", "ما وظيفة تقنية MPPT في متحكمات الشحن الشمسي؟", "What does MPPT stand for in solar charge controllers?", listOf("تتبع نقطة القدرة القصوى", "تبديل تردد الشبكة يدوياً", "تبريد الألواح بالهواء"), listOf("Maximum Power Point Tracking", "Manual Power Phase Toggle", "Module Passive Thermal Transfer"), 0),
        FunTriviaQuestion("q32", "منطق ورياضيات", "Logic & Math", "ما الجذر التربيعي للعدد 144؟", "What is the square root of 144?", listOf("12", "14", "11"), listOf("12", "14", "11"), 0),
        FunTriviaQuestion("q33", "طاقة متجددة", "Renewable Energy", "أي محطة مصرية تُعد من أكبر مجمعات الطاقة الشمسية في العالم؟", "Which Egyptian complex is among the world's largest solar parks?", listOf("بنبان (أسوان)", "سيوة الحرارية", "مرسى علم النووية"), listOf("Benban Solar Park (Aswan)", "Siwa Thermal", "Marsa Alam Nuclear"), 0),
        FunTriviaQuestion("q34", "طاقة متجددة", "Renewable Energy", "في محطات طاقة الرياح، تقع أشهر مزارع الرياح المصرية في:", "Egypt's major wind farms are located near:", listOf("جبل الزيت والزعفرانة", "واحة الداخلة", "دلتا النيل فقط"), listOf("Gabal El Zeit & Zafarana", "Dakhla Oasis", "Nile Delta only"), 0),
        FunTriviaQuestion("q35", "فيزياء وهندسة", "Physics & Eng.", "عند توصيل مقاومتين متساويتين (10Ω) على التوازي، تكون المقاومة المكافئة:", "Two equal 10Ω resistors connected in parallel yield:", listOf("5 أوم", "20 أوم", "10 أوم"), listOf("5 Ω", "20 Ω", "10 Ω"), 0),
        FunTriviaQuestion("q36", "فيزياء وهندسة", "Physics & Eng.", "ماذا يعني مصطلح SCADA في شبكات الطاقة الحديثة؟", "What does SCADA manage in modern energy & utility grids?", listOf("التحكم الإشرافي واكتساب البيانات", "تغليف الكابلات البحرية فقط", "تكرير الوقود الحيوي"), listOf("Supervisory Control & Data Acquisition", "Subsea cable wrapping", "Biofuel refining"), 0),
        FunTriviaQuestion("q37", "تقنية وبرمجة", "Tech & CS", "في Git، أي أمر يُستخدم لرفع التعديلات المحلية إلى المستودع البعيد؟", "Which Git command uploads local commits to a remote repository?", listOf("git push", "git clone", "git status"), listOf("git push", "git clone", "git status"), 0),
        FunTriviaQuestion("q38", "تقنية وبرمجة", "Tech & CS", "أي بوابة منطقية تعطي (1) فقط عندما يكون جميع المدخلات (1)؟", "Which logic gate outputs 1 only when all inputs are 1?", listOf("AND", "OR", "XOR"), listOf("AND", "OR", "XOR"), 0),
        FunTriviaQuestion("q39", "علوم وبيئة", "Science & Env.", "ما وحدة قياس الطاقة الكهربائية المستهلكة في فواتير الكهرباء؟", "Which unit measures electrical energy consumption on utility bills?", listOf("كيلوواط ساعة (kWh)", "أمبير (A)", "أوم (Ω)"), listOf("Kilowatt-hour (kWh)", "Ampere (A)", "Ohm (Ω)"), 0),
        FunTriviaQuestion("q40", "مهارات الدراسة", "Study Skills", "أفضل طريقة لمراجعة مسألة هندسية قبل الامتحان هي:", "What is the best way to revise an engineering problem before an exam?", listOf("حل المسألة باليد بدون النظر للحل ثم التحقق", "قراءة الحل بالعين فقط", "حفظ الأرقام النهائية"), listOf("Solve it by hand closed-book then verify", "Skim the answer visually", "Memorize final numbers"), 0)
    )
}

data class StudentProgressSummary(
    val overallPct: Int,
    val solvedQuizzes: Int,
    val totalQuizzes: Int,
    val completedAssignments: Int,
    val totalAssignments: Int,
    val followedLectures: Int,
    val totalLectures: Int,
    val attendedSessions: Int = 0,
    val totalAttendanceSessions: Int = 0,
    val attendancePct: Int = 0,
    val overdueAssignments: Int,
    val avgQuizScore: Int?,
    val isAtRisk: Boolean
) {
    val attendedQrSessions: Int get() = attendedSessions
    val totalQrSessions: Int get() = totalAttendanceSessions
    val qrAttendancePct: Int get() = attendancePct
}

object StudentProgressCalculator {
    fun compute(
        studentProfile: UserProfile,
        allCourses: List<Course>,
        allAssignments: List<AssignmentItem>,
        allQuizzes: List<Quiz>,
        allAttempts: List<QuizAttempt>,
        allAttendanceSessions: List<AttendanceSession> = emptyList(),
        allAttendanceRecords: List<AttendanceRecord> = emptyList(),
        showAttendanceInProgress: Boolean = true,
        progressAttendanceWeight: Int = 25,
        filterCourseId: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): StudentProgressSummary {
        val scopedCourses = allCourses.filter { course ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = course.departmentId,
                itemDeptName = course.departmentName,
                itemYear = course.academicYear,
                itemSection = course.sectionName
            ) && (filterCourseId == null || course.id == filterCourseId)
        }
        val scopedAssignments = allAssignments.filter { item ->
            val personalOrCourse = item.ownerUid == "ALL" || item.ownerUid == studentProfile.userId
            personalOrCourse && AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = item.departmentId,
                itemDeptName = item.departmentName,
                itemYear = item.academicYear,
                itemSection = item.sectionName
            ) && (filterCourseId == null || item.courseId == filterCourseId)
        }
        val scopedQuizzes = allQuizzes.filter { quiz ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = quiz.departmentId,
                itemDeptName = quiz.departmentName,
                itemYear = quiz.academicYear,
                itemSection = quiz.sectionName
            ) && (filterCourseId == null || quiz.courseId == filterCourseId)
        }
        val scopedAttendanceSessions = allAttendanceSessions.filter { session ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = session.departmentId,
                itemDeptName = session.departmentName,
                itemYear = session.academicYear,
                itemSection = session.sectionName,
                itemCourseId = session.courseId
            ) && (filterCourseId == null || session.courseId == filterCourseId)
        }

        val completedAssignmentSet = studentProfile.completedAssignmentIds.toSet()
        val watchedLectureSet = studentProfile.watchedLectureIds.toSet()
        val scopedQuizIds = scopedQuizzes.map { it.id }.toSet()
        val studentAttempts = allAttempts.filter {
            it.userId == studentProfile.userId &&
                it.status != "CANCELLED_VIOLATION" &&
                (filterCourseId == null || it.quizId in scopedQuizIds)
        }
        val attemptedQuizIds = studentAttempts.map { it.quizId }.toSet()

        val scopedSessionIds = scopedAttendanceSessions.map { it.id }.toSet()
        val attendedSessionIds = allAttendanceRecords
            .filter { it.userId == studentProfile.userId && it.sessionId in scopedSessionIds }
            .map { it.sessionId }
            .toSet()
        val attendedSessions = scopedAttendanceSessions.count { it.id in attendedSessionIds }
        val totalAttendanceSessions = scopedAttendanceSessions.size
        val attendancePct = if (totalAttendanceSessions > 0) {
            ((attendedSessions.toDouble() / totalAttendanceSessions.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        val followedLectures = scopedCourses.count { it.id in watchedLectureSet }
        val completedAssignments = scopedAssignments.count { it.id in completedAssignmentSet }
        val solvedQuizzes = scopedQuizzes.count { it.id in attemptedQuizIds }

        val overdueAssignments = scopedAssignments.count {
            it.id !in completedAssignmentSet && it.dueAtMillis > 0L && it.dueAtMillis < nowMillis
        }

        val totalUnits = scopedCourses.size + scopedAssignments.size + scopedQuizzes.size
        val doneUnits = followedLectures + completedAssignments + solvedQuizzes
        val basePct = if (totalUnits > 0) {
            (doneUnits.toDouble() / totalUnits.toDouble()) * 100.0
        } else {
            0.0
        }
        val safeWeight = progressAttendanceWeight.coerceIn(0, 60)
        val overallPct = if (showAttendanceInProgress && totalAttendanceSessions > 0 && safeWeight > 0) {
            if (totalUnits > 0) {
                val w = safeWeight / 100.0
                (((1.0 - w) * basePct) + (w * attendancePct.toDouble())).roundToInt().coerceIn(0, 100)
            } else {
                attendancePct
            }
        } else {
            basePct.roundToInt().coerceIn(0, 100)
        }

        val gradedScores = studentAttempts.filter { it.graded }.map { it.score.toInt() }
        val avgQuizScore = if (gradedScores.isNotEmpty()) gradedScores.average().roundToInt() else null
        val isAtRisk = overdueAssignments > 0 || ((totalUnits > 0 || (showAttendanceInProgress && totalAttendanceSessions > 0)) && overallPct < 50)

        return StudentProgressSummary(
            overallPct = overallPct,
            solvedQuizzes = solvedQuizzes,
            totalQuizzes = scopedQuizzes.size,
            completedAssignments = completedAssignments,
            totalAssignments = scopedAssignments.size,
            followedLectures = followedLectures,
            totalLectures = scopedCourses.size,
            attendedSessions = attendedSessions,
            totalAttendanceSessions = totalAttendanceSessions,
            attendancePct = attendancePct,
            overdueAssignments = overdueAssignments,
            avgQuizScore = avgQuizScore,
            isAtRisk = isAtRisk
        )
    }

    fun matchesDoctorStudent(
        doctorProfile: UserProfile?,
        studentProfile: UserProfile,
        allCourses: List<Course>
    ): Boolean {
        val doc = doctorProfile ?: return false
        if (!AcademicScopeFilter.hasDoctorScope(doc)) return false
        val yearMatch = !studentProfile.academicYear.isNullOrBlank() &&
            doc.assignedYears.any { it.equals(studentProfile.academicYear, ignoreCase = true) }
        val deptMatch = !studentProfile.departmentId.isNullOrBlank() &&
            studentProfile.departmentId in doc.assignedDepartmentIds
        val courseYearOrDeptMatch = if (doc.assignedCourseIds.isNotEmpty()) {
            allCourses.any { course ->
                course.id in doc.assignedCourseIds &&
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile = studentProfile,
                        userRole = UserRole.STUDENT,
                        itemDeptId = course.departmentId,
                        itemDeptName = course.departmentName,
                        itemYear = course.academicYear,
                        itemSection = course.sectionName
                    )
            }
        } else {
            false
        }
        return yearMatch || deptMatch || courseYearOrDeptMatch
    }
}

enum class LeaderboardScope {
    SECTION,
    YEAR,
    ALL
}

data class RankedLeaderboardRow(
    val entry: LeaderboardEntry,
    val rank: Int
)

object LeaderboardCalculator {
    fun filterAndRank(
        entries: List<LeaderboardEntry>,
        userProfile: UserProfile?,
        userRole: UserRole,
        scope: LeaderboardScope,
        staffDepartmentId: String? = null,
        staffAcademicYear: String? = null
    ): List<RankedLeaderboardRow> {
        val studentEntries = entries.filter {
            it.role.equals(UserRole.STUDENT.name, ignoreCase = true) && it.displayName.isNotBlank()
        }

        val targetDeptId = if (userRole == UserRole.STUDENT) userProfile?.departmentId else staffDepartmentId ?: userProfile?.departmentId
        val targetDeptName = if (userRole == UserRole.STUDENT) userProfile?.departmentName else null
        val targetYear = if (userRole == UserRole.STUDENT) userProfile?.academicYear else staffAcademicYear ?: userProfile?.academicYear
        val targetSection = userProfile?.sectionName

        val filtered = studentEntries.filter { entry ->
            when (scope) {
                LeaderboardScope.ALL -> {
                    val deptOk = targetDeptId.isNullOrBlank() || targetDeptId == "ALL" ||
                        entry.departmentId.equals(targetDeptId, ignoreCase = true)
                    val yearOk = targetYear.isNullOrBlank() || targetYear == "ALL" ||
                        entry.academicYear.equals(targetYear, ignoreCase = true)
                    if (userRole == UserRole.STUDENT) {
                        val myDeptOk = (userProfile?.departmentId.isNullOrBlank() && userProfile?.departmentName.isNullOrBlank()) ||
                            (!userProfile?.departmentId.isNullOrBlank() && entry.departmentId == userProfile?.departmentId) ||
                            (!userProfile?.departmentName.isNullOrBlank() && entry.departmentName.equals(userProfile?.departmentName, ignoreCase = true))
                        val myYearOk = userProfile?.academicYear.isNullOrBlank() ||
                            entry.academicYear.equals(userProfile?.academicYear, ignoreCase = true)
                        myDeptOk && myYearOk
                    } else {
                        deptOk && yearOk
                    }
                }
                LeaderboardScope.YEAR -> {
                    val deptOk = (targetDeptId.isNullOrBlank() && targetDeptName.isNullOrBlank()) ||
                        (!targetDeptId.isNullOrBlank() && entry.departmentId == targetDeptId) ||
                        (!targetDeptName.isNullOrBlank() && entry.departmentName.equals(targetDeptName, ignoreCase = true))
                    val yearOk = targetYear.isNullOrBlank() || targetYear == "ALL" ||
                        entry.academicYear.equals(targetYear, ignoreCase = true)
                    deptOk && yearOk
                }
                LeaderboardScope.SECTION -> {
                    val deptOk = (targetDeptId.isNullOrBlank() && targetDeptName.isNullOrBlank()) ||
                        (!targetDeptId.isNullOrBlank() && entry.departmentId == targetDeptId) ||
                        (!targetDeptName.isNullOrBlank() && entry.departmentName.equals(targetDeptName, ignoreCase = true))
                    val yearOk = targetYear.isNullOrBlank() || targetYear == "ALL" ||
                        entry.academicYear.equals(targetYear, ignoreCase = true)
                    val secOk = targetSection.isNullOrBlank() ||
                        com.example.util.ArabicNormalizer.sectionsMatch(targetSection, entry.sectionName ?: entry.sectionKey)
                    deptOk && yearOk && secOk
                }
            }
        }

        val sorted = filtered.sortedWith(
            compareByDescending<LeaderboardEntry> { it.totalXp }
                .thenByDescending { it.streakCount }
                .thenByDescending { it.roundsCompleted }
                .thenBy { it.updatedAtMillis }
                .thenBy { it.displayName.lowercase(Locale.ROOT) }
        )

        return sorted.mapIndexed { index, entry ->
            RankedLeaderboardRow(entry = entry, rank = index + 1)
        }
    }
}

