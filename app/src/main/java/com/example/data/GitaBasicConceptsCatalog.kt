package com.example.data

/**
 * Bundled 100% offline foundational Bhagavad Gita concepts (मूलभूत गीता तत्त्वे).
 * Loads in 0ms with zero network dependency and links directly to bundled offline shlokas.
 */
data class GitaBasicConcept(
    val id: String,
    val titleMarathi: String,
    val subtitleEnglish: String,
    val sanskritMotto: String,
    val shortSummaryMarathi: String,
    val detailedExplanationMarathi: String,
    val dailyPracticeMarathi: String,
    val linkedChapter: Int,
    val linkedVerse: Int
)

object GitaBasicConceptsCatalog {

    val all: List<GitaBasicConcept> = listOf(
        GitaBasicConcept(
            id = "nishkama_karma",
            titleMarathi = "निष्काम कर्मयोग",
            subtitleEnglish = "Selfless Action",
            sanskritMotto = "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।",
            shortSummaryMarathi = "फळाची चिंता न करता प्रामाणिकपणे आपले कर्तव्य पूर्ण करणे.",
            detailedExplanationMarathi = "भगवान श्रीकृष्ण सांगतात की आपले नियंत्रण केवळ आपल्या प्रयत्नांवर असते, परिणामावर नाही. जेव्हा आपण फळाच्या ताणाशिवाय पूर्ण एकाग्रतेने काम करतो, तेव्हा कामाचा दर्जा सर्वोच्च होतो आणि मन शांत राहते.",
            dailyPracticeMarathi = "आजचे कोणतेही एक महत्त्वाचे काम 'कौतुक किंवा निकालाची अपेक्षा न ठेवता' पूर्ण निष्ठेने करा.",
            linkedChapter = 2,
            linkedVerse = 47
        ),
        GitaBasicConcept(
            id = "samatva_sthitaprajna",
            titleMarathi = "समत्व व सहनशीलता",
            subtitleEnglish = "Inner Equanimity",
            sanskritMotto = "समत्वं योग उच्यते।",
            shortSummaryMarathi = "सुख-दुःख, यश-अपयशात मनाचा समतोल ढळू न देणे.",
            detailedExplanationMarathi = "जीवनातील सुख आणि दुःख हे उन्हाळा-पावसाळ्यासारखे येणारे आणि जाणारे ऋतू आहेत. स्थितप्रज्ञ व्यक्ती यशाने अहंकारी होत नाही आणि संकटाने खचून जात नाही — हीच खरी आध्यात्मिक स्थिरता आहे.",
            dailyPracticeMarathi = "आज एखादी गोष्ट मनाविरुद्ध घडली तर लगेच प्रतिक्रिया न देता १० सेकंद शांत श्वास घ्या.",
            linkedChapter = 2,
            linkedVerse = 14
        ),
        GitaBasicConcept(
            id = "atmoddhar_mind",
            titleMarathi = "आत्मोद्धार व मनःसंयम",
            subtitleEnglish = "Mastering the Mind",
            sanskritMotto = "आत्मैव ह्यात्मनो बन्धुरात्मैव रिपुरात्मनः।",
            shortSummaryMarathi = "जिंकलेले मन आपला सर्वोत्तम मित्र, तर अनियंत्रित मन शत्रू बनते.",
            detailedExplanationMarathi = "मनुष्याची प्रगती किंवा अधोगती बाहेरच्या परिस्थितीपेक्षा त्याच्या स्वतःच्या विचारांवर अवलंबून असते. छोट्या सकारात्मक सवयी, ध्यान आणि शिस्तीने मनाला योग्य दिशा दिल्यास आपण स्वतःचा उद्धार करू शकतो.",
            dailyPracticeMarathi = "दिवसाची सुरुवात फक्त ५ मिनिटे शांत ध्यान किंवा दीर्घ श्वसनाने करा.",
            linkedChapter = 6,
            linkedVerse = 5
        ),
        GitaBasicConcept(
            id = "swadharma_seva",
            titleMarathi = "स्वधर्म व सेवाभाव",
            subtitleEnglish = "Duty as Worship",
            sanskritMotto = "तस्मादसक्तः सततं कार्यं कर्म समाचर।",
            shortSummaryMarathi = "आपले रोजचे कर्तव्य सेवाभावनेने सातत्याने पार पाडणे.",
            detailedExplanationMarathi = "कोणतेही काम लहान किंवा मोठे नसते. अभ्यास, नोकरी, व्यवसाय किंवा घरकाम — जेव्हा ते प्रामाणिकपणाने आणि इतरांच्या हितासाठी केले जाते, तेव्हा तेच कर्म ईश्वराची पूजा बनते.",
            dailyPracticeMarathi = "आज तुमच्या नेहमीच्या कामाकडे ओझे म्हणून न पाहता 'सुंदर सेवा' म्हणून पाहा.",
            linkedChapter = 3,
            linkedVerse = 19
        ),
        GitaBasicConcept(
            id = "padmapatra_detachment",
            titleMarathi = "कमळपत्रासारखी अलिप्तता",
            subtitleEnglish = "Graceful Detachment",
            sanskritMotto = "लिप्यते न स पापेन पद्मपत्रमिवाम्भसा।",
            shortSummaryMarathi = "जगात राहूनही ताण, अहंकार व नकारात्मकतेपासून मुक्त राहणे.",
            detailedExplanationMarathi = "कमळाचे पान पाण्यात राहूनही ओले होत नाही. तसेच आपण कुटुंब, काम आणि जबाबदाऱ्या निभावताना टीका, तुलना किंवा अनावश्यक काळजी मनावर चिटकू देऊ नये.",
            dailyPracticeMarathi = "दिवसाअखेरीस कोणत्याही कटू आठवणी किंवा ताण मनातून हलकेच सोडून द्या.",
            linkedChapter = 5,
            linkedVerse = 10
        ),
        GitaBasicConcept(
            id = "maitri_karuna",
            titleMarathi = "मैत्री, करुणा व क्षमा",
            subtitleEnglish = "Compassion & Devotion",
            sanskritMotto = "अद्वेष्टा सर्वभूतानां मैत्रः करुण एव च।",
            shortSummaryMarathi = "द्वेषरहित हृदय, सर्वांशी प्रेमभाव आणि क्षमाशील स्वभाव.",
            detailedExplanationMarathi = "भगवंताला सर्वात प्रिय भक्त तोच आहे जो कोणाचाही द्वेष करत नाही, अहंकार सोडतो, आणि सर्वांशी करुणा व मैत्रीने वागतो. क्षमा केल्याने समोरच्यापेक्षा आपले स्वतःचे मन अधिक हलके होते.",
            dailyPracticeMarathi = "आज किमान एका व्यक्तीशी विशेष नम्रतेने आणि कृतज्ञतेने संवाद साधा.",
            linkedChapter = 12,
            linkedVerse = 13
        ),
        GitaBasicConcept(
            id = "dharma_hope",
            titleMarathi = "धर्मरक्षण व आशावाद",
            subtitleEnglish = "Triumph of Dharma",
            sanskritMotto = "यदा यदा हि धर्मस्य ग्लानिर्भवति भारत।",
            shortSummaryMarathi = "कठीण काळातही सत्य, न्याय आणि नैतिकतेवर ठाम राहणे.",
            detailedExplanationMarathi = "अन्याय किंवा अंधार कितीही मोठा वाटला तरी सत्याचा प्रकाश नेहमी जिंकतो. प्रत्येक छोट्या निर्णयात प्रामाणिकपणा निवडणे हेच धर्मरक्षण आहे.",
            dailyPracticeMarathi = "आज एखाद्या कठीण प्रसंगी सोप्या चुकीच्या मार्गाऐवजी योग्य व प्रामाणिक मार्ग निवडा.",
            linkedChapter = 4,
            linkedVerse = 7
        ),
        GitaBasicConcept(
            id = "sharanagati_fearlessness",
            titleMarathi = "श्रद्धा व निर्भयता",
            subtitleEnglish = "Surrender & Peace",
            sanskritMotto = "अहं त्वां सर्वपापेभ्यो मोक्षयिष्यामि मा शुचः।",
            shortSummaryMarathi = "आपले सर्वोत्तम प्रयत्न करून उरलेली चिंता श्रद्धेने सोपवणे.",
            detailedExplanationMarathi = "'मा शुचः' (शोक व भीती बाळगू नकोस) हे श्रीकृष्णाचे सर्वात प्रेमळ आश्वासन आहे. आपले प्रामाणिक कर्म केल्यानंतर भविष्याचे ओझे ईश्वरावर सोपवले की मनाला असीम निर्भयता लाभते.",
            dailyPracticeMarathi = "झोपण्यापूर्वी दिवसातील सर्व चिंता कृतज्ञतेने ईश्वराच्या चरणी अर्पण करा.",
            linkedChapter = 18,
            linkedVerse = 66
        )
    )
}
