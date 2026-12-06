export const ROUND_PERIOD_MILLIS = 43_200_000; // 12 hours UTC
const FUN_STATE_STORAGE_KEY = 'unicore_fun_state_v1';

export const TRIVIA_BANK = [
  { id: 'q01', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'أي قانون يربط بين الجهد (V) والتيار (I) والمقاومة (R)؟', qEn: 'Which law relates Voltage (V), Current (I), and Resistance (R)?', optionsAr: ['قانون أوم (V = I×R)', 'قانون بويل', 'قانون كبلر'], optionsEn: ["Ohm's Law (V = I×R)", "Boyle's Law", "Kepler's Law"], correctIdx: 0 },
  { id: 'q02', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'ما الظاهرة الفيزيائية المسؤولة عن توليد الكهرباء في الخلايا الشمسية؟', qEn: 'Which physical effect generates electricity in solar PV cells?', optionsAr: ['التأثير الكهروضوئي', 'الاحتكاك المغناطيسي', 'التوصيل الحراري'], optionsEn: ['Photovoltaic effect', 'Magnetic friction', 'Thermal conduction'], correctIdx: 0 },
  { id: 'q03', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'أي وحدة تُقاس بها القدرة الكهربائية الفعّالة؟', qEn: 'Which unit measures active electrical power?', optionsAr: ['الأوم (Ω)', 'الواط (Watt)', 'الكولوم (C)'], optionsEn: ['Ohm (Ω)', 'Watt (W)', 'Coulomb (C)'], correctIdx: 1 },
  { id: 'q04', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'ما الجهاز الذي يحوّل التيار المستمر (DC) من الألواح الشمسية إلى تيار متردد (AC)؟', qEn: 'Which device converts DC from solar panels into AC power?', optionsAr: ['العاكس (Inverter)', 'المقوّم (Rectifier)', 'المكثف (Capacitor)'], optionsEn: ['Inverter', 'Rectifier', 'Capacitor'], correctIdx: 0 },
  { id: 'q05', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'تتناسب طاقة الرياح المتاحة في التوربين طردياً مع:', qEn: 'Available wind power in a turbine is proportional to:', optionsAr: ['مكعب سرعة الرياح (v³)', 'سرعة الرياح خطياً (v)', 'جذر سرعة الرياح'], optionsEn: ['Cube of wind speed (v³)', 'Linear wind speed (v)', 'Square root of speed'], correctIdx: 0 },
  { id: 'q06', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'ما الحد الأقصى النظري لكفاءة توربين الرياح المعروف بحد بيتز (Betz Limit)؟', qEn: 'What is the theoretical maximum efficiency of a wind turbine (Betz Limit)?', optionsAr: ['59.3%', '100%', '25%'], optionsEn: ['59.3%', '100%', '25%'], correctIdx: 0 },
  { id: 'q07', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'أي معدن يُستخدم بكثرة في صناعة بطاريات السيارات الكهربائية؟', qEn: 'Which metal is key in modern EV batteries?', optionsAr: ['الليثيوم', 'الزئبق', 'الرصاص النقي'], optionsEn: ['Lithium', 'Mercury', 'Pure Lead'], correctIdx: 0 },
  { id: 'q08', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'ما العنصر الأساسي في تصنيع معظم الخلايا الشمسية التجارية؟', qEn: 'What semiconductor material dominates commercial solar cells?', optionsAr: ['السيليكون', 'النحاس', 'الألومنيوم'], optionsEn: ['Silicon', 'Copper', 'Aluminum'], correctIdx: 0 },
  { id: 'q09', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'ما تردد الشبكة الكهربائية القياسي في مصر والشرق الأوسط؟', qEn: 'What is the standard grid AC frequency in Egypt and Europe?', optionsAr: ['50 هرتز', '60 هرتز', '100 هرتز'], optionsEn: ['50 Hz', '60 Hz', '100 Hz'], correctIdx: 0 },
  { id: 'q10', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'إذا زادت مقاومة دائرة إلى الضعف مع ثبوت الجهد، فإن التيار:', qEn: 'If resistance doubles while voltage stays constant, current:', optionsAr: ['يقل إلى النصف', 'يتضاعف', 'لا يتغير'], optionsEn: ['Halves', 'Doubles', 'Stays constant'], correctIdx: 0 },
  { id: 'q11', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'ما وحدة قياس السعة الكهربائية للمكثف؟', qEn: 'What is the SI unit of electrical capacitance?', optionsAr: ['الفاراد (F)', 'الهنري (H)', 'التسلا (T)'], optionsEn: ['Farad (F)', 'Henry (H)', 'Tesla (T)'], correctIdx: 0 },
  { id: 'q12', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'أي قانون ينص على أن مجموع التيارات الداخلة لعقدة يساوي مجموع الخارجة منها؟', qEn: 'Which law states sum of currents entering a node equals sum leaving?', optionsAr: ['قانون كيرشوف للتيار (KCL)', 'قانون فاراداي', 'قانون سنيل'], optionsEn: ["Kirchhoff's Current Law (KCL)", "Faraday's Law", "Snell's Law"], correctIdx: 0 },
  { id: 'q13', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'ما التعقيد الزمني لخوارزمية البحث الثنائي (Binary Search)؟', qEn: 'What is the time complexity of Binary Search?', optionsAr: ['O(log n)', 'O(n²)', 'O(n!)'], optionsEn: ['O(log n)', 'O(n²)', 'O(n!)'], correctIdx: 0 },
  { id: 'q14', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'أي هيكل بيانات يتبع مبدأ LIFO (الأخير دخولاً أول خروجاً)؟', qEn: 'Which data structure follows LIFO (Last In, First Out)?', optionsAr: ['المكدس (Stack)', 'الطابور (Queue)', 'الشجرة الثنائية'], optionsEn: ['Stack', 'Queue', 'Binary Tree'], correctIdx: 0 },
  { id: 'q15', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'ما البروتوكول الآمن لتشفير تصفح المواقع عبر الشبكة؟', qEn: 'Which protocol provides encrypted web communication?', optionsAr: ['HTTPS / TLS', 'HTTP Plain', 'Telnet'], optionsEn: ['HTTPS / TLS', 'HTTP Plain', 'Telnet'], correctIdx: 0 },
  { id: 'q16', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'كم عدد البتات (Bits) في البايت الواحد (Byte)؟', qEn: 'How many bits make one Byte?', optionsAr: ['8 بت', '16 بت', '4 بت'], optionsEn: ['8 bits', '16 bits', '4 bits'], correctIdx: 0 },
  { id: 'q17', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'ما القيمة العشرية للرقم الثنائي 1010؟', qEn: 'What is the decimal value of binary 1010?', optionsAr: ['10', '8', '12'], optionsEn: ['10', '8', '12'], correctIdx: 0 },
  { id: 'q18', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'أي لغة برمجة رسمية يُبنى بها أندرويد الحديث مع Jetpack Compose؟', qEn: 'Which official language powers modern Android with Jetpack Compose?', optionsAr: ['Kotlin', 'Pascal', 'COBOL'], optionsEn: ['Kotlin', 'Pascal', 'COBOL'], correctIdx: 0 },
  { id: 'q19', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'ما العدد الأولي التالي بعد الرقم 13؟', qEn: 'What is the next prime number after 13?', optionsAr: ['17', '15', '19'], optionsEn: ['17', '15', '19'], correctIdx: 0 },
  { id: 'q20', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'إذا كان 3x + 6 = 21، فما قيمة x؟', qEn: 'If 3x + 6 = 21, what is x?', optionsAr: ['5', '7', '3'], optionsEn: ['5', '7', '3'], correctIdx: 0 },
  { id: 'q21', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'ما مجموع زوايا المثلث الداخلية بالدرجات؟', qEn: 'What is the sum of interior angles in any triangle?', optionsAr: ['180°', '360°', '90°'], optionsEn: ['180°', '360°', '90°'], correctIdx: 0 },
  { id: 'q22', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'في المتسلسلة: 2، 6، 12، 20، 30 ... ما الرقم التالي؟', qEn: 'In the sequence 2, 6, 12, 20, 30... what comes next?', optionsAr: ['42', '38', '40'], optionsEn: ['42', '38', '40'], correctIdx: 0 },
  { id: 'q23', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'ما قيمة sin(90°) في حساب المثلثات؟', qEn: 'What is the value of sin(90°)?', optionsAr: ['1', '0', '0.5'], optionsEn: ['1', '0', '0.5'], correctIdx: 0 },
  { id: 'q24', categoryAr: 'مهارات الدراسة', categoryEn: 'Study Skills', qAr: 'كم دقيقة تستمر جلسة التركيز الكلاسيكية في تقنية بومودورو؟', qEn: 'How long is one classic Pomodoro focus interval?', optionsAr: ['25 دقيقة', '75 دقيقة', '5 دقائق'], optionsEn: ['25 minutes', '75 minutes', '5 minutes'], correctIdx: 0 },
  { id: 'q25', categoryAr: 'مهارات الدراسة', categoryEn: 'Study Skills', qAr: 'أي أسلوب علمي أثبت كفاءته في تثبيت الحفظ طويل المدى؟', qEn: 'Which technique is proven for long-term memory retention?', optionsAr: ['التكرار المتباعد (Spaced Repetition)', 'القراءة السريعة لمرة واحدة', 'السهر المتواصل قبل الامتحان'], optionsEn: ['Spaced Repetition', 'Single-pass skimming', 'All-night cramming'], correctIdx: 0 },
  { id: 'q26', categoryAr: 'علوم وبيئة', categoryEn: 'Science & Env.', qAr: 'أي غاز يشكل النسبة الأكبر من الغلاف الجوي للأرض (~78%)؟', qEn: "Which gas makes up ~78% of Earth's atmosphere?", optionsAr: ['النيتروجين', 'الأكسجين', 'ثاني أكسيد الكربون'], optionsEn: ['Nitrogen', 'Oxygen', 'Carbon Dioxide'], correctIdx: 0 },
  { id: 'q27', categoryAr: 'علوم وبيئة', categoryEn: 'Science & Env.', qAr: 'ما اسم الطاقة المستخلصة من حرارة باطن الأرض؟', qEn: "What is energy harnessed from Earth's internal heat called?", optionsAr: ['الطاقة الحرارية الأرضية (Geothermal)', 'طاقة المد والجزر', 'طاقة الكتلة الحيوية'], optionsEn: ['Geothermal Energy', 'Tidal Energy', 'Biomass Energy'], correctIdx: 0 },
  { id: 'q28', categoryAr: 'علوم وبيئة', categoryEn: 'Science & Env.', qAr: 'ما المقصود بالهيدروجين الأخضر (Green Hydrogen)؟', qEn: 'How is Green Hydrogen produced?', optionsAr: ['تحليل الماء كهربائياً باستخدام طاقة متجددة', 'حرق الغاز الطبيعي مباشرة', 'تكرير الفحم الحجري'], optionsEn: ['Water electrolysis powered by renewables', 'Burning natural gas', 'Coal gasification'], correctIdx: 0 },
  { id: 'q29', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'وحدة قياس شدة الإضاءة الشمسية الساقطة على المتر المربع (Irradiance) هي:', qEn: 'Solar irradiance per unit area is measured in:', optionsAr: ['W/m²', 'km/h', 'kg/m³'], optionsEn: ['W/m²', 'km/h', 'kg/m³'], correctIdx: 0 },
  { id: 'q30', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'ما زاوية الميل المثلى غالباً للألواح الشمسية الثابتة في مصر تقريباً؟', qEn: "Roughly what fixed tilt angle matches Cairo's latitude (~30°N)?", optionsAr: ['حوالي 30 درجة باتجاه الجنوب', '90 درجة عمودية باتجاه الشمال', '0 درجة مقلوبة'], optionsEn: ['Around 30° facing South', '90° facing North', '0° inverted'], correctIdx: 0 },
  { id: 'q31', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'ما وظيفة تقنية MPPT في متحكمات الشحن الشمسي؟', qEn: 'What does MPPT stand for in solar charge controllers?', optionsAr: ['تتبع نقطة القدرة القصوى', 'تبديل تردد الشبكة يدوياً', 'تبريد الألواح بالهواء'], optionsEn: ['Maximum Power Point Tracking', 'Manual Power Phase Toggle', 'Module Passive Thermal Transfer'], correctIdx: 0 },
  { id: 'q32', categoryAr: 'منطق ورياضيات', categoryEn: 'Logic & Math', qAr: 'ما الجذر التربيعي للعدد 144؟', qEn: 'What is the square root of 144?', optionsAr: ['12', '14', '11'], optionsEn: ['12', '14', '11'], correctIdx: 0 },
  { id: 'q33', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'أي محطة مصرية تُعد من أكبر مجمعات الطاقة الشمسية في العالم؟', qEn: "Which Egyptian complex is among the world's largest solar parks?", optionsAr: ['بنبان (أسوان)', 'سيوة الحرارية', 'مرسى علم النووية'], optionsEn: ['Benban Solar Park (Aswan)', 'Siwa Thermal', 'Marsa Alam Nuclear'], correctIdx: 0 },
  { id: 'q34', categoryAr: 'طاقة متجددة', categoryEn: 'Renewable Energy', qAr: 'في محطات طاقة الرياح، تقع أشهر مزارع الرياح المصرية في:', qEn: "Egypt's major wind farms are located near:", optionsAr: ['جبل الزيت والزعفرانة', 'واحة الداخلة', 'دلتا النيل فقط'], optionsEn: ['Gabal El Zeit & Zafarana', 'Dakhla Oasis', 'Nile Delta only'], correctIdx: 0 },
  { id: 'q35', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'عند توصيل مقاومتين متساويتين (10Ω) على التوازي، تكون المقاومة المكافئة:', qEn: 'Two equal 10Ω resistors connected in parallel yield:', optionsAr: ['5 أوم', '20 أوم', '10 أوم'], optionsEn: ['5 Ω', '20 Ω', '10 Ω'], correctIdx: 0 },
  { id: 'q36', categoryAr: 'فيزياء وهندسة', categoryEn: 'Physics & Eng.', qAr: 'ماذا يعني مصطلح SCADA في شبكات الطاقة الحديثة؟', qEn: 'What does SCADA manage in modern energy & utility grids?', optionsAr: ['التحكم الإشرافي واكتساب البيانات', 'تغليف الكابلات البحرية فقط', 'تكرير الوقود الحيوي'], optionsEn: ['Supervisory Control & Data Acquisition', 'Subsea cable wrapping', 'Biofuel refining'], correctIdx: 0 },
  { id: 'q37', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'في Git، أي أمر يُستخدم لرفع التعديلات المحلية إلى المستودع البعيد؟', qEn: 'Which Git command uploads local commits to a remote repository?', optionsAr: ['git push', 'git clone', 'git status'], optionsEn: ['git push', 'git clone', 'git status'], correctIdx: 0 },
  { id: 'q38', categoryAr: 'تقنية وبرمجة', categoryEn: 'Tech & CS', qAr: 'أي بوابة منطقية تعطي (1) فقط عندما يكون جميع المدخلات (1)؟', qEn: 'Which logic gate outputs 1 only when all inputs are 1?', optionsAr: ['AND', 'OR', 'XOR'], optionsEn: ['AND', 'OR', 'XOR'], correctIdx: 0 },
  { id: 'q39', categoryAr: 'علوم وبيئة', categoryEn: 'Science & Env.', qAr: 'ما وحدة قياس الطاقة الكهربائية المستهلكة في فواتير الكهرباء؟', qEn: 'Which unit measures electrical energy consumption on utility bills?', optionsAr: ['كيلوواط ساعة (kWh)', 'أمبير (A)', 'أوم (Ω)'], optionsEn: ['Kilowatt-hour (kWh)', 'Ampere (A)', 'Ohm (Ω)'], correctIdx: 0 },
  { id: 'q40', categoryAr: 'مهارات الدراسة', categoryEn: 'Study Skills', qAr: 'أفضل طريقة لمراجعة مسألة هندسية قبل الامتحان هي:', qEn: 'What is the best way to revise an engineering problem before an exam?', optionsAr: ['حل المسألة باليد بدون النظر للحل ثم التحقق', 'قراءة الحل بالعين فقط', 'حفظ الأرقام النهائية'], optionsEn: ['Solve it by hand closed-book then verify', 'Skim the answer visually', 'Memorize final numbers'], correctIdx: 0 }
];

export function currentRoundId(nowMs = Date.now()) {
  return Math.floor(nowMs / ROUND_PERIOD_MILLIS);
}

export function nextRefreshMillis(roundId) {
  return (Number(roundId) + 1) * ROUND_PERIOD_MILLIS;
}

export function targetQuestionCount(roundsCompleted = 0) {
  return Math.max(3, Math.min(10, 3 + Math.max(0, Number(roundsCompleted) || 0)));
}

export function formatCountdown(remainingMillis) {
  const totalSec = Math.max(0, Math.floor(remainingMillis / 1000));
  const h = String(Math.floor(totalSec / 3600)).padStart(2, '0');
  const m = String(Math.floor((totalSec % 3600) / 60)).padStart(2, '0');
  const s = String(totalSec % 60).padStart(2, '0');
  return `${h}:${m}:${s}`;
}

function javaHashCode(str) {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}

export function selectRoundQuestions(roundId, count, seenQuestionIds = []) {
  const safeCount = Math.max(3, Math.min(10, Number(count) || 3));
  const seenSet = new Set(Array.isArray(seenQuestionIds) ? seenQuestionIds : []);
  const unseen = TRIVIA_BANK.filter((q) => !seenSet.has(q.id));
  const resetSeen = unseen.length < safeCount;
  const pool = resetSeen ? [...TRIVIA_BANK] : [...unseen];
  const rId = BigInt(roundId);

  const seeded = pool.sort((a, b) => {
    const ha = (BigInt(javaHashCode(a.id)) * 1103515245n + rId * 12345n) & 0x7fffffffn;
    const hb = (BigInt(javaHashCode(b.id)) * 1103515245n + rId * 12345n) & 0x7fffffffn;
    if (ha < hb) return -1;
    if (ha > hb) return 1;
    return a.id.localeCompare(b.id);
  });

  return {
    questions: seeded.slice(0, safeCount),
    resetSeen
  };
}

export function findQuestionById(id) {
  return TRIVIA_BANK.find((q) => q.id === id) || null;
}

export function fromChallengeQuestion(cq) {
  if (!cq) return null;
  const cleanTitle = String(cq.courseTitle || 'Course').trim() || 'Course';
  const cleanOpts =
    Array.isArray(cq.options) && cq.options.length >= 2
      ? cq.options.map((o) => String(o || '').trim()).filter(Boolean)
      : ['True', 'False'];
  const safeIdx = Math.max(0, Math.min(Number(cq.correctIdx) || 0, cleanOpts.length - 1));
  return {
    id: `cq_${cq.id}`,
    categoryAr: cleanTitle,
    categoryEn: cleanTitle,
    qAr: String(cq.question || '').trim(),
    qEn: String(cq.question || '').trim(),
    optionsAr: cleanOpts,
    optionsEn: cleanOpts,
    correctIdx: safeIdx,
    courseId: cq.courseId || null,
    explanationAr: String(cq.explanation || '').trim(),
    explanationEn: String(cq.explanation || '').trim(),
    isCurriculumQuestion: true
  };
}

export function filterQuestionsForUser(
  challengeQuestions = [],
  courses = [],
  userProfile = null,
  userRole = 'STUDENT',
  matchesStudentScope = () => true
) {
  const visibleCourseIds = new Set(
    (Array.isArray(courses) ? courses : [])
      .filter((c) => matchesStudentScope(userProfile, userRole, c))
      .map((c) => c.id)
      .filter(Boolean)
  );

  return (Array.isArray(challengeQuestions) ? challengeQuestions : [])
    .filter((q) => q && q.published !== false && String(q.question || '').trim() && Array.isArray(q.options) && q.options.length >= 2)
    .filter((q) => {
      if (userRole !== 'STUDENT') {
        return matchesStudentScope(userProfile, userRole, q);
      }
      const scopeOk = matchesStudentScope(userProfile, userRole, q);
      return (
        scopeOk &&
        (visibleCourseIds.size === 0 ||
          visibleCourseIds.has(q.courseId) ||
          String(q.academicYear || '').toUpperCase() === 'ALL')
      );
    })
    .map((q) => fromChallengeQuestion(q))
    .filter(Boolean);
}

export function buildCourseFallbackQuestions(
  courses = [],
  userProfile = null,
  userRole = 'STUDENT',
  matchesStudentScope = () => true
) {
  const scoped = (Array.isArray(courses) ? courses : []).filter((c) =>
    matchesStudentScope(userProfile, userRole, c)
  );
  if (!scoped.length) return [];

  const list = [];
  for (const c of scoped) {
    const cleanTitle = String(c.title || '').trim();
    if (cleanTitle.length < 2) continue;
    const deptAr = String(c.departmentName || '').trim() || 'القسم العام';
    const deptEn = String(c.departmentName || '').trim() || 'General Department';
    const rawYear = String(c.academicYear || '').trim();
    const yearAr = rawYear && rawYear.toUpperCase() !== 'ALL' ? rawYear : 'كل الفرق';
    const yearEn = rawYear && rawYear.toUpperCase() !== 'ALL' ? rawYear : 'All Years';
    const desc = String(c.description || '').trim();

    if (desc.length >= 12) {
      const snippet = desc.slice(0, 120);
      list.push({
        id: `course_desc_${c.id}`,
        categoryAr: cleanTitle,
        categoryEn: cleanTitle,
        qAr: `أي وصف يطابق موضوع ومحتوى مقرر «${cleanTitle}»؟`,
        qEn: `Which description matches the scope of "${cleanTitle}"?`,
        optionsAr: [
          snippet,
          `تدريب عملي منفصل عن مقررات ${deptAr}`,
          `أنشطة إدارية عامة غير مقررة على ${yearAr}`
        ],
        optionsEn: [
          snippet,
          `Unrelated lab orientation outside ${deptEn}`,
          `General administrative guidelines not tied to ${yearEn}`
        ],
        correctIdx: 0,
        courseId: c.id,
        explanationAr: `وفق توصيف مقرر ${cleanTitle} (${yearAr}): ${snippet}`,
        explanationEn: `Per ${cleanTitle} (${yearEn}) syllabus: ${snippet}`,
        isCurriculumQuestion: true
      });
    }

    if (c.hasAttachment && String(c.attachmentName || '').trim()) {
      const attName = String(c.attachmentName || '').trim();
      list.push({
        id: `course_file_${c.id}`,
        categoryAr: cleanTitle,
        categoryEn: cleanTitle,
        qAr: `ما اسم الملف العلمي المعتمد المرفوع حالياً لمقرر «${cleanTitle}»؟`,
        qEn: `Which official study file is attached for "${cleanTitle}"?`,
        optionsAr: [attName, 'لا توجد ملفات مرفوعة للمادة', 'ملف إرشادات عامة فقط'],
        optionsEn: [attName, 'No study file uploaded', 'General campus notice only'],
        correctIdx: 0,
        courseId: c.id,
        explanationAr: `الملف المرفوع لمقرر ${cleanTitle} هو: ${attName}، ويمكنك تلخيصه في المساعد الذكي.`,
        explanationEn: `The uploaded material for ${cleanTitle} is ${attName} (ready in AI Tutor).`,
        isCurriculumQuestion: true
      });
    }
  }
  return list;
}

export function selectCurriculumRoundQuestions({
  roundId,
  count,
  seenQuestionIds = [],
  challengeQuestions = [],
  courses = [],
  userProfile = null,
  userRole = 'STUDENT',
  matchesStudentScope = () => true
}) {
  const dbPool = filterQuestionsForUser(
    challengeQuestions,
    courses,
    userProfile,
    userRole,
    matchesStudentScope
  );
  const courseFallback =
    dbPool.length === 0
      ? buildCourseFallbackQuestions(courses, userProfile, userRole, matchesStudentScope)
      : [];
  const activePool =
    dbPool.length > 0 ? dbPool : courseFallback.length > 0 ? courseFallback : TRIVIA_BANK;

  const minTarget = dbPool.length > 0 ? 1 : 3;
  const targetSize = Math.min(
    Math.max(minTarget, Math.min(10, Number(count) || 3)),
    Math.max(1, activePool.length)
  );

  const seenSet = new Set(Array.isArray(seenQuestionIds) ? seenQuestionIds : []);
  const unseen = activePool.filter((q) => !seenSet.has(q.id));
  const resetSeen = unseen.length < targetSize;
  const pool = resetSeen ? [...activePool] : [...unseen];
  const rId = BigInt(roundId);

  const seeded = pool.sort((a, b) => {
    const ha = (BigInt(javaHashCode(a.id)) * 1103515245n + rId * 12345n) & 0x7fffffffn;
    const hb = (BigInt(javaHashCode(b.id)) * 1103515245n + rId * 12345n) & 0x7fffffffn;
    if (ha < hb) return -1;
    if (ha > hb) return 1;
    return a.id.localeCompare(b.id);
  });

  return {
    questions: seeded.slice(0, targetSize),
    resetSeen,
    poolSource: dbPool.length > 0 ? 'BANK' : courseFallback.length > 0 ? 'COURSE_FALLBACK' : 'GENERAL'
  };
}

export function findCurriculumQuestionById({
  id,
  challengeQuestions = [],
  courses = [],
  userProfile = null,
  userRole = 'STUDENT',
  matchesStudentScope = () => true
}) {
  if (!id) return null;
  if (String(id).startsWith('cq_')) {
    const rawId = String(id).slice(3);
    const match = (Array.isArray(challengeQuestions) ? challengeQuestions : []).find(
      (q) => q.id === rawId
    );
    return match ? fromChallengeQuestion(match) : null;
  }
  const fallback = buildCourseFallbackQuestions(
    courses,
    userProfile,
    userRole,
    matchesStudentScope
  ).find((q) => q.id === id);
  return fallback || findQuestionById(id);
}

export function defaultExplanation(question, isArabic) {
  if (!question) return '';
  const explicit = isArabic ? question.explanationAr : question.explanationEn;
  if (String(explicit || '').trim()) return String(explicit).trim();
  const opts = isArabic ? question.optionsAr : question.optionsEn;
  const answer = Array.isArray(opts) ? opts[question.correctIdx] || '' : '';
  const courseLabel = isArabic ? question.categoryAr : question.categoryEn;
  return isArabic
    ? `الإجابة الصحيحة في ${courseLabel}: ${answer}`
    : `Correct answer in ${courseLabel}: ${answer}`;
}

export function filterAndRankLeaderboard({
  entries = [],
  userProfile = null,
  userRole = 'STUDENT',
  scope = 'SECTION',
  sectionsMatch = () => true,
  staffDepartmentId = null,
  staffAcademicYear = null
}) {
  const students = (Array.isArray(entries) ? entries : []).filter(
    (e) =>
      e &&
      String(e.role || '').toUpperCase() === 'STUDENT' &&
      String(e.displayName || '').trim().length > 0
  );

  const targetDeptId =
    userRole === 'STUDENT' ? userProfile?.departmentId : staffDepartmentId || userProfile?.departmentId;
  const targetDeptName = userRole === 'STUDENT' ? userProfile?.departmentName : null;
  const targetYear =
    userRole === 'STUDENT' ? userProfile?.academicYear : staffAcademicYear || userProfile?.academicYear;
  const targetSection = userProfile?.sectionName || userProfile?.sectionKey;

  const filtered = students.filter((entry) => {
    const eDeptId = String(entry.departmentId || '');
    const eDeptName = String(entry.departmentName || '');
    const eYear = String(entry.academicYear || '');
    const eSection = entry.sectionName || entry.sectionKey || '';

    const deptOk =
      (!targetDeptId && !targetDeptName) ||
      String(targetDeptId || '').toUpperCase() === 'ALL' ||
      (targetDeptId && eDeptId === targetDeptId) ||
      (targetDeptName && eDeptName.trim().toLowerCase() === String(targetDeptName).trim().toLowerCase());

    const yearOk =
      !targetYear ||
      String(targetYear).toUpperCase() === 'ALL' ||
      eYear.trim().toLowerCase() === String(targetYear).trim().toLowerCase();

    if (scope === 'SECTION') {
      const secOk = !targetSection || sectionsMatch(targetSection, eSection);
      return deptOk && yearOk && secOk;
    }
    if (scope === 'YEAR') {
      return deptOk && yearOk;
    }
    if (userRole === 'STUDENT') {
      const myDeptOk =
        (!userProfile?.departmentId && !userProfile?.departmentName) ||
        (userProfile?.departmentId && eDeptId === userProfile.departmentId) ||
        (userProfile?.departmentName &&
          eDeptName.trim().toLowerCase() === userProfile.departmentName.trim().toLowerCase());
      const myYearOk =
        !userProfile?.academicYear ||
        eYear.trim().toLowerCase() === userProfile.academicYear.trim().toLowerCase();
      return myDeptOk && myYearOk;
    }
    return deptOk && yearOk;
  });

  const sorted = [...filtered].sort((a, b) => {
    const xpDiff = (Number(b.totalXp) || 0) - (Number(a.totalXp) || 0);
    if (xpDiff !== 0) return xpDiff;
    const streakDiff = (Number(b.streakCount) || 0) - (Number(a.streakCount) || 0);
    if (streakDiff !== 0) return streakDiff;
    const roundDiff = (Number(b.roundsCompleted) || 0) - (Number(a.roundsCompleted) || 0);
    if (roundDiff !== 0) return roundDiff;
    const timeDiff = (Number(a.updatedAtMillis) || 0) - (Number(b.updatedAtMillis) || 0);
    if (timeDiff !== 0) return timeDiff;
    return String(a.displayName || '').localeCompare(String(b.displayName || ''));
  });

  return sorted.map((entry, idx) => ({ entry, rank: idx + 1 }));
}

export function shuffleQuestionOptions(question, seedInput = '') {
  if (!question) return null;
  const optionsAr = Array.isArray(question.optionsAr) ? question.optionsAr : [];
  const optionsEn = Array.isArray(question.optionsEn) ? question.optionsEn : [];
  const n = Math.max(optionsAr.length, optionsEn.length);
  if (n <= 1) return question;

  const indices = Array.from({ length: n }, (_, i) => i);
  let state = (javaHashCode(`${seedInput}_${question.id}`) ^ 0x9e3779b9) >>> 0;
  if (state === 0) state = 0x6d2b79f5;

  for (let i = n - 1; i > 0; i--) {
    state = (state + 0x6d2b79f5) >>> 0;
    let t = Math.imul(state ^ (state >>> 15), 1 | state);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    const rand = ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    const j = Math.floor(rand * (i + 1));
    const tmp = indices[i];
    indices[i] = indices[j];
    indices[j] = tmp;
  }

  const origCorrect = Math.max(0, Math.min(Number(question.correctIdx) || 0, n - 1));
  const remappedCorrect = Math.max(0, indices.indexOf(origCorrect));

  return {
    ...question,
    optionsAr: indices.map((idx) => optionsAr[idx] ?? optionsEn[idx] ?? ''),
    optionsEn: indices.map((idx) => optionsEn[idx] ?? optionsAr[idx] ?? ''),
    correctIdx: remappedCorrect
  };
}

const DEFAULT_FUN_STATE = {
  activeRoundId: -1,
  activeQuestionIds: [],
  activeCursor: 0,
  activeRoundCorrect: 0,
  roundsCompleted: 0,
  lastCompletedRoundId: -1,
  totalXp: 0,
  streakCount: 0,
  seenQuestionIds: []
};

export function loadFunState() {
  try {
    const raw = localStorage.getItem(FUN_STATE_STORAGE_KEY);
    if (!raw) return { ...DEFAULT_FUN_STATE };
    const p = JSON.parse(raw);
    return {
      activeRoundId: Number.isFinite(Number(p.activeRoundId)) ? Number(p.activeRoundId) : -1,
      activeQuestionIds: Array.isArray(p.activeQuestionIds) ? p.activeQuestionIds : [],
      activeCursor: Math.max(0, Number(p.activeCursor) || 0),
      activeRoundCorrect: Math.max(0, Number(p.activeRoundCorrect) || 0),
      roundsCompleted: Math.max(0, Number(p.roundsCompleted) || 0),
      lastCompletedRoundId: Number.isFinite(Number(p.lastCompletedRoundId)) ? Number(p.lastCompletedRoundId) : -1,
      totalXp: Math.max(0, Number(p.totalXp) || 0),
      streakCount: Math.max(0, Number(p.streakCount) || 0),
      seenQuestionIds: Array.isArray(p.seenQuestionIds) ? p.seenQuestionIds : []
    };
  } catch {
    return { ...DEFAULT_FUN_STATE };
  }
}

export function saveFunState(nextState) {
  try {
    localStorage.setItem(FUN_STATE_STORAGE_KEY, JSON.stringify(nextState));
  } catch {
    // non-fatal
  }
}
