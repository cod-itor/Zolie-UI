package com.zolie.app.feature.notifications

import androidx.annotation.StringRes
import com.zolie.app.R
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationTargetValues
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.push.notificationRoute
import com.zolie.app.feature.home.RelativeTimeFormatter
import java.util.Calendar
import java.util.TimeZone

private const val GROUP_WINDOW_MS = 86_400_000L
private const val MAX_GROUP_ACTORS = 3
private const val DAYS_BEFORE_TODAY_IN_WEEK = 6

private val GROUPED_TYPES = setOf(
    NotificationTypeValues.POST_LIKE,
    NotificationTypeValues.REEL_LIKE,
    NotificationTypeValues.COMMENT,
    NotificationTypeValues.COMMENT_LIKE
)

enum class NotificationSection { TODAY, THIS_WEEK, EARLIER }

sealed interface NotificationWho {
    data object Someone : NotificationWho
    data class One(val name: String) : NotificationWho
    data class Two(val first: String, val second: String) : NotificationWho
    data class Many(val first: String, val others: Int) : NotificationWho
}

data class NotificationSentence(@param:StringRes val textRes: Int, val namesActor: Boolean = true)

fun NotificationDto.createdAtMillis(): Long? = RelativeTimeFormatter.parseIsoMillis(createdAt)

fun NotificationDto.route(): ZolieRoute = notificationRoute(
    type = type,
    targetType = targetType,
    targetId = targetId,
    actorId = actor?.id,
    actorUsername = actor?.username,
    postId = postId,
    reelId = reelId,
    storyId = storyId
)

fun NotificationDto.people(): List<UserSummaryDto> =
    actors.ifEmpty { listOfNotNull(actor) }.distinctBy { it.id }.take(MAX_GROUP_ACTORS)

private fun NotificationDto.peopleCount(): Long = maxOf(actorCount ?: 0L, people().size.toLong())

private fun UserSummaryDto.label(): String = displayName.trim().ifEmpty { username }

fun notificationWho(notification: NotificationDto): NotificationWho {
    val people = notification.people()
    val first = people.firstOrNull()?.label() ?: return NotificationWho.Someone
    val count = notification.peopleCount()
    return when {
        count <= 1L -> NotificationWho.One(first)
        count == 2L && people.size == 2 -> NotificationWho.Two(first, people[1].label())
        else -> NotificationWho.Many(first, (count - 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }
}

fun notificationSentence(type: String, targetType: String?): NotificationSentence = when (type) {
    NotificationTypeValues.FOLLOW -> NotificationSentence(R.string.notif_follow)
    NotificationTypeValues.FOLLOW_REQUEST -> NotificationSentence(R.string.notif_follow_request)
    NotificationTypeValues.FOLLOW_ACCEPTED -> NotificationSentence(R.string.notif_follow_accepted)
    NotificationTypeValues.POST_LIKE -> NotificationSentence(R.string.notif_post_like)
    NotificationTypeValues.REEL_LIKE -> NotificationSentence(R.string.notif_reel_like)
    NotificationTypeValues.COMMENT -> NotificationSentence(
        when (targetType) {
            NotificationTargetValues.POST -> R.string.notif_comment_post
            NotificationTargetValues.REEL -> R.string.notif_comment_reel
            else -> R.string.notif_comment
        }
    )
    NotificationTypeValues.COMMENT_LIKE -> NotificationSentence(R.string.notif_comment_like)
    NotificationTypeValues.MENTION -> NotificationSentence(
        when (targetType) {
            NotificationTargetValues.POST -> R.string.notif_mention_post
            NotificationTargetValues.REEL -> R.string.notif_mention_reel
            NotificationTargetValues.COMMENT -> R.string.notif_mention_comment
            NotificationTargetValues.STORY -> R.string.notif_mention_story
            else -> R.string.notif_mention
        }
    )
    NotificationTypeValues.MATCH -> NotificationSentence(R.string.notif_match)
    NotificationTypeValues.DATING_INTRO -> NotificationSentence(R.string.notif_dating_intro)
    NotificationTypeValues.MESSAGE -> NotificationSentence(R.string.notif_message)
    NotificationTypeValues.STORY_REPLY -> NotificationSentence(R.string.notif_story_reply)
    NotificationTypeValues.STICKER_RESPONSE -> NotificationSentence(R.string.notif_sticker_response)
    NotificationTypeValues.COUNTDOWN_ENDED -> NotificationSentence(R.string.notif_countdown_ended, namesActor = false)
    NotificationTypeValues.EVENT_REMINDER -> NotificationSentence(R.string.notif_event_reminder, namesActor = false)
    NotificationTypeValues.REPORT_RESOLVED -> NotificationSentence(R.string.notif_report_resolved, namesActor = false)
    NotificationTypeValues.MODERATION_NOTICE -> NotificationSentence(R.string.notif_moderation_notice, namesActor = false)
    NotificationTypeValues.LOGIN_ALERT -> NotificationSentence(R.string.notif_login_alert, namesActor = false)
    NotificationTypeValues.DATA_EXPORT_READY -> NotificationSentence(R.string.notif_data_export_ready, namesActor = false)
    NotificationTypeValues.ACCOUNT_VERIFIED -> NotificationSentence(R.string.notif_account_verified, namesActor = false)
    NotificationTypeValues.ACCOUNT_RESTORED -> NotificationSentence(R.string.notif_account_restored, namesActor = false)
    else -> NotificationSentence(R.string.notif_generic, namesActor = false)
}

fun notificationSection(
    createdAtMillis: Long?,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): NotificationSection {
    if (createdAtMillis == null) return NotificationSection.EARLIER
    val calendar = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (createdAtMillis >= calendar.timeInMillis) return NotificationSection.TODAY
    calendar.add(Calendar.DAY_OF_YEAR, -DAYS_BEFORE_TODAY_IN_WEEK)
    return if (createdAtMillis >= calendar.timeInMillis) NotificationSection.THIS_WEEK else NotificationSection.EARLIER
}

fun mergeLiveNotification(items: List<NotificationDto>, incoming: NotificationDto): List<NotificationDto> {
    if (items.any { it.id == incoming.id }) return items
    val single = incoming.copy(
        actors = incoming.people(),
        actorCount = incoming.peopleCount()
    )
    val group = items.firstOrNull { it.groupsWith(incoming) } ?: return listOf(single) + items
    val groupTime = group.createdAtMillis()
    val incomingTime = incoming.createdAtMillis()
    if (groupTime != null && incomingTime != null && groupTime > incomingTime) return items
    val newcomers = single.actors.filter { person -> group.people().none { it.id == person.id } }
    val merged = single.copy(
        actor = incoming.actor ?: group.actor,
        actors = (single.actors + group.people()).distinctBy { it.id }.take(MAX_GROUP_ACTORS),
        actorCount = group.peopleCount() + newcomers.size
    )
    return listOf(merged) + items.filterNot { it.id == group.id }
}

private fun NotificationDto.groupsWith(incoming: NotificationDto): Boolean {
    if (type !in GROUPED_TYPES || type != incoming.type) return false
    if (targetId == null || targetId != incoming.targetId) return false
    val mine = createdAtMillis() ?: return false
    val theirs = incoming.createdAtMillis() ?: return false
    return theirs - mine < GROUP_WINDOW_MS
}
