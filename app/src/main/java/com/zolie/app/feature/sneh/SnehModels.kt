package com.zolie.app.feature.sneh

import android.content.Context
import androidx.annotation.StringRes
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.DatingCardDto
import com.zolie.app.core.network.dto.DatingEligibilityReasonValues
import com.zolie.app.core.network.dto.DatingGenderValues
import com.zolie.app.core.network.dto.DatingLookingForValues
import com.zolie.app.core.network.dto.DatingProfileDto
import com.zolie.app.core.network.dto.DatingPromptDto
import com.zolie.app.core.network.dto.DatingStatusValues
import com.zolie.app.core.network.dto.DiscoveryDto
import com.zolie.app.core.network.dto.DiscoveryReasonValues
import com.zolie.app.core.network.dto.EligibilityDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.PromptAnswerDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.feature.home.RelativeTimeFormatter

object SnehLimits {
    const val DAILY_PICKS = 5
    const val PHOTOS = 6
    const val PROMPTS = 3
    const val PROMPT_ANSWER = 300
    const val INTRO = 500
    const val BIO = 500
    const val WORK = 100
    const val CITY = 80
    const val INTERESTS = 30
    const val MIN_AGE = 18
    const val MAX_AGE = 99
    const val MIN_DISTANCE_KM = 1
    const val MAX_DISTANCE_KM = 200
}

object SnehErrorCode {
    const val DATING_PROFILE_REQUIRED = "DATING_PROFILE_REQUIRED"
    const val ALREADY_ACTED = "ALREADY_ACTED"
    const val INTRO_ALREADY_SENT = "INTRO_ALREADY_SENT"
    const val DAILY_PICKS_USED = "DAILY_PICKS_USED"
}

val AppError.apiCode: String? get() = (this as? AppError.Api)?.code

fun AppError.snehMessage(context: Context): String = when (apiCode) {
    SnehErrorCode.DAILY_PICKS_USED -> context.getString(R.string.sneh_error_daily_picks)
    SnehErrorCode.ALREADY_ACTED -> context.getString(R.string.sneh_error_already_decided)
    SnehErrorCode.INTRO_ALREADY_SENT -> context.getString(R.string.sneh_error_intro_sent)
    SnehErrorCode.DATING_PROFILE_REQUIRED -> context.getString(R.string.sneh_error_profile_required)
    ApiErrorCode.UNDER_18 -> context.getString(R.string.sneh_error_under_18)
    ApiErrorCode.RULE_VIOLATION, ApiErrorCode.VALIDATION_FAILED -> context.getString(R.string.sneh_error_check_input)
    else -> resolveMessage(context)
}

sealed interface SnehNotice {
    data class Text(@param:StringRes val resId: Int, val args: List<Any> = emptyList()) : SnehNotice
    data class Failure(val error: AppError) : SnehNotice
}

fun SnehNotice.resolve(context: Context): String = when (this) {
    is SnehNotice.Text -> context.getString(resId, *args.toTypedArray())
    is SnehNotice.Failure -> error.snehMessage(context)
}

enum class SnehGate {
    ACTIVE,
    PAUSED,
    OFF,
    NO_PROFILE,
    UNDER_18,
    UNAVAILABLE
}

fun EligibilityDto.toGate(): SnehGate = when {
    eligible -> SnehGate.ACTIVE
    reason == DatingEligibilityReasonValues.UNDER_18 -> SnehGate.UNDER_18
    reason == DatingEligibilityReasonValues.NO_PROFILE -> SnehGate.NO_PROFILE
    reason == DatingEligibilityReasonValues.PAUSED -> SnehGate.PAUSED
    reason == DatingEligibilityReasonValues.OFF -> SnehGate.OFF
    else -> SnehGate.UNAVAILABLE
}

enum class SnehStatus(val requestValue: String, val profileValue: String) {
    ON(DatingStatusValues.ON, "active"),
    PAUSED(DatingStatusValues.PAUSED, DatingStatusValues.PAUSED),
    OFF(DatingStatusValues.OFF, DatingStatusValues.OFF);

    companion object {
        fun fromProfile(value: String): SnehStatus? = entries.firstOrNull { it.profileValue == value || it.requestValue == value }
    }
}

enum class SnehDeckStage {
    CARDS,
    LOCATION_REQUIRED,
    NO_ONE_NEARBY,
    DAILY_LIMIT
}

data class SnehDeck(
    val cards: List<DatingCardDto>,
    val stage: SnehDeckStage,
    val picksLeft: Int,
    val nextPicksAtMillis: Long?,
    val restoredCount: Int = 0
)

fun DiscoveryDto.toDeck(hiddenIds: Set<String>, inFlightIds: Set<String>): SnehDeck {
    val cards = items.filterNot { it.userId in hiddenIds }
    val left = (picksLeft - items.count { it.userId in inFlightIds }).coerceAtLeast(0)
    val stage = when {
        reason == DiscoveryReasonValues.LOCATION_REQUIRED -> SnehDeckStage.LOCATION_REQUIRED
        reason == DiscoveryReasonValues.DAILY_LIMIT_REACHED -> SnehDeckStage.DAILY_LIMIT
        reason == DiscoveryReasonValues.NO_MATCHES_IN_RANGE -> SnehDeckStage.NO_ONE_NEARBY
        cards.isNotEmpty() || inFlightIds.isNotEmpty() -> SnehDeckStage.CARDS
        left == 0 -> SnehDeckStage.DAILY_LIMIT
        else -> SnehDeckStage.NO_ONE_NEARBY
    }
    return SnehDeck(
        cards = cards,
        stage = stage,
        picksLeft = left,
        nextPicksAtMillis = nextPicksAt?.let(RelativeTimeFormatter::parseIsoMillis)
    )
}

data class SnehCelebration(val card: DatingCardDto, val conversationId: String?)

data class SnehIntroTarget(val card: DatingCardDto, val promptAnswerId: String?)

fun DatingCardDto.nameAndAge(): String = age?.let { "$displayName, $it" } ?: displayName

fun DatingProfileDto.toPreviewCard(): DatingCardDto = DatingCardDto(
    userId = userId,
    displayName = displayName,
    age = age.takeIf { showAge },
    bio = bio,
    gender = gender,
    lookingFor = lookingFor,
    education = education.takeIf { showEducation },
    occupation = occupation.takeIf { showOccupation },
    city = city.takeIf { showCity },
    interests = interests,
    photos = photos,
    promptAnswers = promptAnswers
)

private val DISTANCE_REGEX = Regex("""\d+""")

fun distanceBandKm(band: String?): Int? = band?.let { DISTANCE_REGEX.find(it)?.value?.toIntOrNull() }

fun InterestDto.label(isKhmer: Boolean): String = if (isKhmer && nameKm.isNotBlank()) nameKm else nameEn

fun DatingPromptDto.label(isKhmer: Boolean): String = if (isKhmer && textKm.isNotBlank()) textKm else textEn

fun PromptAnswerDto.promptLabel(isKhmer: Boolean): String = if (isKhmer && promptKm.isNotBlank()) promptKm else promptEn

data class SnehOption(val value: String, @param:StringRes val labelRes: Int)

val SnehGenderOptions = listOf(
    SnehOption(DatingGenderValues.WOMAN, R.string.sneh_gender_woman),
    SnehOption(DatingGenderValues.MAN, R.string.sneh_gender_man),
    SnehOption(DatingGenderValues.NONBINARY, R.string.sneh_gender_nonbinary),
    SnehOption(DatingGenderValues.OTHER, R.string.sneh_gender_other)
)

val SnehGenderGroupOptions = listOf(
    SnehOption(DatingGenderValues.WOMAN, R.string.sneh_gender_group_women),
    SnehOption(DatingGenderValues.MAN, R.string.sneh_gender_group_men),
    SnehOption(DatingGenderValues.NONBINARY, R.string.sneh_gender_group_nonbinary),
    SnehOption(DatingGenderValues.OTHER, R.string.sneh_gender_group_other)
)

val SnehGoalOptions = listOf(
    SnehOption(DatingLookingForValues.RELATIONSHIP, R.string.sneh_goal_relationship),
    SnehOption(DatingLookingForValues.CASUAL, R.string.sneh_goal_casual),
    SnehOption(DatingLookingForValues.FRIENDS, R.string.sneh_goal_friends),
    SnehOption(DatingLookingForValues.NOT_SURE, R.string.sneh_goal_not_sure)
)

@StringRes
fun goalLabelRes(value: String?): Int? = SnehGoalOptions.firstOrNull { it.value == value }?.labelRes
