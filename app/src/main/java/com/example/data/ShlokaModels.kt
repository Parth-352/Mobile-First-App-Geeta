package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class WordMeaning(
    val sanskritWord: String,
    val marathiGloss: String
)

data class SeekhStory(
    val title: String,
    val setup: String,
    val turningPoint: String,
    val moralLesson: String
)

data class RealLifeExample(
    val domainLabel: String, // e.g., "विद्यार्थी जीवन", "नोकरी व व्यवसाय", "कुटुंब आणि नातेसंबंध"
    val title: String,
    val situation: String,
    val gitaApplication: String,
    val outcome: String
)

data class ShlokaContent(
    val id: String,
    val chapter: Int,
    val verse: Int,
    val chapterNameMarathi: String,
    val themeTagMarathi: String,
    val sanskritDevanagari: String,
    val transliteration: String,
    val wordMeanings: List<WordMeaning>,
    val marathiMeaning: String,
    val keyTeachings: List<String>,
    val seekhStory: SeekhStory,
    val realLifeExamples: List<RealLifeExample>,
    val generatedByAi: Boolean = false
)

data class ChapterInfo(
    val number: Int,
    val nameMarathi: String,
    val nameEnglish: String,
    val totalVerses: Int,
    val essenceMarathi: String
)

enum class NarrationStage(val stepIndex: Int, val labelMarathi: String, val labelEnglish: String) {
    IDLE(0, "तयार", "Ready"),
    SANSKRIT(1, "१. संस्कृत श्लोक", "Sanskrit Shloka"),
    MARATHI_MEANING(2, "२. मराठी अर्थ", "Marathi Meaning"),
    SEEKH_AND_EXAMPLES(3, "३. बोधकथा व उदाहरणे", "Seekh & Examples")
}

enum class VoicePlaybackStatus {
    STOPPED,
    PREPARING,
    PLAYING,
    PAUSED,
    ERROR
}

enum class GitaVoicePersona(
    val apiVoiceName: String,
    val labelMarathi: String,
    val subtitle: String
) {
    VINDEMIATRIX("Vindemiatrix", "मीरा (अतिशय मृदू)", "Soothing & gentle female"),
    AOEDE("Aoede", "काव्या (गोड कथाकथन)", "Warm expressive storyteller"),
    ACHERNAR("Achernar", "संध्या (शांत व भावपूर्ण)", "Soft poetic devotional voice");

    companion object {
        fun fromNameSafe(raw: String?): GitaVoicePersona =
            entries.firstOrNull { it.name == raw } ?: VINDEMIATRIX
    }
}

enum class AmbientMusicStyle(val labelMarathi: String, val labelEnglish: String) {
    FLUTE_AND_SITAR("बासरी आणि सितार", "Flute & Sitar Blend"),
    BANSURI_FLUTE("केवळ बासरी", "Soft Bansuri Flute"),
    SITAR_TANPURA("सितार व तानपुरा", "Sitar & Tanpura Drone");

    companion object {
        fun fromNameSafe(raw: String?): AmbientMusicStyle =
            entries.firstOrNull { it.name == raw } ?: FLUTE_AND_SITAR
    }
}

// --- Firestore Models (@Keep, @IgnoreExtraProperties, defaults, no `is`-prefixed Booleans) ---

@Keep
@IgnoreExtraProperties
data class UserBookmark(
    @DocumentId val id: String = "",
    val chapter: Int = 1,
    val verse: Int = 1,
    val sanskritPreview: String = "",
    val marathiSummary: String = "",
    val completed: Boolean = false,
    val personalNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GitaQuestionRecord(
    @DocumentId val id: String = "",
    val questionText: String = "",
    val shlokaRef: String = "",
    val sanskritVerse: String = "",
    val marathiAnswer: String = "",
    val seekhSummary: String = "",
    val actionSteps: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class PartnerCategory(val labelMarathi: String, val labelEnglish: String) {
    GRANTH_BOOKS("ग्रंथ व साहित्य", "Spiritual Books"),
    YOGA_MEDITATION("योग व ध्यान", "Yoga & Meditation"),
    SATSANG_EVENTS("सत्संग व प्रवचन", "Satsang & Events"),
    COMMUNITY_SEVA("समाजसेवा व ट्रस्ट", "Community Seva"),
    AYURVEDA_WELLNESS("आयुर्वेद व आरोग्य", "Sattvic Wellness");

    companion object {
        fun fromNameSafe(raw: String?): PartnerCategory =
            entries.firstOrNull { it.name == raw } ?: GRANTH_BOOKS
    }
}

enum class PartnerPlacementType(val labelMarathi: String, val labelEnglish: String) {
    COMMUNITY_FEED("सेवा व समुदाय फीड", "Community Seva Feed"),
    CHAPTER_PATRON("अध्याय प्रायोजक कार्ड", "Post-Shloka Patron Card"),
    SPONSORED_QUESTION("प्रायोजित गीता प्रश्न", "Sponsored Gita Question");

    companion object {
        fun fromNameSafe(raw: String?): PartnerPlacementType =
            entries.firstOrNull { it.name == raw } ?: COMMUNITY_FEED
    }
}

enum class PartnerStatus(val labelMarathi: String) {
    PENDING_REVIEW("तपासणी सुरू"),
    APPROVED("मंजूर व सक्रिय"),
    REJECTED("सुधारणा आवश्यक");

    companion object {
        fun fromNameSafe(raw: String?): PartnerStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_REVIEW
    }
}

@Keep
@IgnoreExtraProperties
data class PartnerRequest(
    @DocumentId val id: String = "",
    val submitterUid: String = "",
    val organizationName: String = "",
    val category: String = PartnerCategory.GRANTH_BOOKS.name,
    val headlineMarathi: String = "",
    val descriptionMarathi: String = "",
    val placementType: String = PartnerPlacementType.COMMUNITY_FEED.name,
    val destinationUrl: String = "",
    val aiAlignmentScore: Int = 0,
    val aiReviewSummary: String = "",
    val status: String = PartnerStatus.PENDING_REVIEW.name,
    val reviewerNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PartnerAiCheckResult(
    val aligned: Boolean,
    val score: Int,
    val summaryMarathi: String,
    val suggestionMarathi: String
)

data class AskGitaAiAnswer(
    val isDharmaRelated: Boolean = true,
    val refusalMessageMarathi: String = "",
    val shlokaRef: String = "",
    val sanskritVerse: String = "",
    val marathiAnswer: String = "",
    val seekhSummary: String = "",
    val actionSteps: List<String> = emptyList()
)
