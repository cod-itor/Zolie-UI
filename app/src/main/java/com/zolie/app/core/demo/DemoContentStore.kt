package com.zolie.app.core.demo

import androidx.annotation.DrawableRes
import com.zolie.app.R
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.MediaItemDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollOptionDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class HomeFeedFilter { FOR_YOU, FRIENDS, NEARBY }

data class DemoStory(
    val id: String,
    val author: UserSummaryDto,
    @param:DrawableRes val imageRes: Int,
    val caption: String,
    val placeLabel: String,
    val timeAgo: String,
    val seen: Boolean = false
)

data class DemoClip(
    val id: String,
    val author: UserSummaryDto,
    @param:DrawableRes val imageRes: Int,
    val caption: String,
    val soundTitle: String,
    val placeLabel: String,
    val likeCount: Int,
    val commentCount: Int,
    val shareCount: Int,
    val likedByMe: Boolean = false,
    val myReaction: String? = null,
    val topReactions: List<String> = listOf("🙏", "💜"),
    val savedByMe: Boolean = false,
    val isFollowingAuthor: Boolean = false
)

data class DemoEvent(
    val id: String,
    val title: String,
    val placeLabel: String,
    val goingLabel: String,
    @param:DrawableRes val imageRes: Int,
    val interested: Boolean = false
)

data class DemoSnehProfile(
    val id: String,
    val name: String,
    val age: Int,
    val city: String,
    val distanceKm: Int,
    val occupation: String,
    val bio: String,
    val promptQuestion: String,
    val promptAnswer: String,
    val interests: List<String>,
    @param:DrawableRes val photoRes: Int,
    val likesYouBack: Boolean,
    val verified: Boolean = true,
    val sparkIdeas: List<String> = listOf("Ask about this", "Share yours", "Say hi 👋")
)

data class DemoSnehIncoming(
    val id: String,
    val profile: DemoSnehProfile,
    val introMessage: String? = null,
    val timeAgo: String
)

data class DemoChatMessage(
    val id: String,
    val text: String,
    val fromMe: Boolean,
    val timeLabel: String
)

data class DemoConversation(
    val id: String,
    val peerName: String,
    val peerUsername: String,
    @param:DrawableRes val avatarRes: Int? = null,
    val isSneh: Boolean,
    val unreadCount: Int = 0,
    val messages: List<DemoChatMessage>
)

data class DemoNotification(
    val id: String,
    val title: String,
    val body: String,
    val timeAgo: String,
    val isSneh: Boolean = false,
    val unread: Boolean = true
)

data class DemoState(
    val posts: List<PostDto>,
    val commentsByTarget: Map<String, List<CommentDto>>,
    val stories: List<DemoStory>,
    val events: List<DemoEvent>,
    val clips: List<DemoClip>,
    val snehProfiles: List<DemoSnehProfile>,
    val snehIncoming: List<DemoSnehIncoming>,
    val snehMatches: List<DemoSnehProfile>,
    val conversations: List<DemoConversation>,
    val notifications: List<DemoNotification>,
    val followedUsernames: Set<String>
)

class DemoContentStore(private val packageName: String = "com.zolie.app") {

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<DemoState> = _state.asStateFlow()

    fun isDemoId(id: String): Boolean = id.startsWith(DEMO_PREFIX)

    fun drawableUri(@DrawableRes resId: Int): String =
        "android.resource://$packageName/$resId"

    fun toggleDemoPostLike(postId: String) {
        _state.update { current ->
            current.copy(
                posts = current.posts.map { post ->
                    if (post.id != postId) post else {
                        val nextLiked = !post.likedByMe
                        post.copy(
                            likedByMe = nextLiked,
                            myReaction = if (nextLiked) (post.myReaction ?: "💜") else null,
                            likeCount = (post.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
                        )
                    }
                }
            )
        }
    }

    fun reactToDemoPost(postId: String, emoji: String) {
        _state.update { current ->
            current.copy(
                posts = current.posts.map { post ->
                    if (post.id != postId) post else {
                        if (post.likedByMe && post.myReaction == emoji) {
                            post.copy(
                                likedByMe = false,
                                myReaction = null,
                                likeCount = (post.likeCount - 1).coerceAtLeast(0)
                            )
                        } else {
                            val delta = if (post.likedByMe) 0 else 1
                            val updatedTop = (listOf(emoji) + post.topReactions).distinct().take(3)
                            post.copy(
                                likedByMe = true,
                                myReaction = emoji,
                                topReactions = updatedTop,
                                likeCount = (post.likeCount + delta).coerceAtLeast(0)
                            )
                        }
                    }
                }
            )
        }
    }

    fun toggleEventInterested(eventId: String) {
        _state.update { current ->
            current.copy(
                events = current.events.map {
                    if (it.id == eventId) it.copy(interested = !it.interested) else it
                }
            )
        }
    }

    fun toggleDemoPostSave(postId: String) {
        _state.update { current ->
            current.copy(
                posts = current.posts.map { post ->
                    if (post.id != postId) post else post.copy(savedByMe = !post.savedByMe)
                }
            )
        }
    }

    fun voteDemoPoll(postId: String, optionId: String) {
        _state.update { current ->
            current.copy(
                posts = current.posts.map { post ->
                    val poll = post.poll
                    if (post.id != postId || poll == null || optionId in poll.votedOptionIds) {
                        post
                    } else {
                        val previousVote = poll.votedOptionIds.firstOrNull()
                        val updatedRaw = poll.options.map { opt ->
                            val delta = when (opt.id) {
                                optionId -> 1
                                previousVote -> -1
                                else -> 0
                            }
                            opt.copy(voteCount = (opt.voteCount + delta).coerceAtLeast(0))
                        }
                        val total = updatedRaw.sumOf { it.voteCount }.coerceAtLeast(1)
                        val updatedOptions = updatedRaw.map { opt ->
                            opt.copy(percent = ((opt.voteCount * 100.0) / total).toInt())
                        }
                        post.copy(
                            poll = poll.copy(
                                options = updatedOptions,
                                totalVotes = updatedRaw.sumOf { it.voteCount },
                                votedOptionIds = listOf(optionId)
                            )
                        )
                    }
                }
            )
        }
    }

    fun addDemoComment(targetId: String, me: MeDto, text: String): CommentDto {
        val newComment = CommentDto(
            id = "${DEMO_PREFIX}c_${UUID.randomUUID()}",
            author = UserSummaryDto(
                id = me.id,
                username = me.username,
                displayName = me.displayName,
                avatarUrl = me.avatarUrl
            ),
            text = text.trim(),
            isMine = true,
            createdAt = nowIso()
        )
        _state.update { current ->
            val updatedList = current.commentsByTarget[targetId].orEmpty() + newComment
            current.copy(
                commentsByTarget = current.commentsByTarget + (targetId to updatedList),
                posts = current.posts.map { if (it.id == targetId) it.copy(commentCount = it.commentCount + 1) else it },
                clips = current.clips.map { if (it.id == targetId) it.copy(commentCount = it.commentCount + 1) else it }
            )
        }
        return newComment
    }

    fun markStorySeen(storyId: String) {
        _state.update { current ->
            current.copy(
                stories = current.stories.map { if (it.id == storyId) it.copy(seen = true) else it }
            )
        }
    }

    fun toggleClipLike(clipId: String) {
        _state.update { current ->
            current.copy(
                clips = current.clips.map { clip ->
                    if (clip.id != clipId) clip else {
                        val next = !clip.likedByMe
                        clip.copy(
                            likedByMe = next,
                            myReaction = if (next) (clip.myReaction ?: "🙏") else null,
                            likeCount = (clip.likeCount + if (next) 1 else -1).coerceAtLeast(0)
                        )
                    }
                }
            )
        }
    }

    fun reactToDemoClip(clipId: String, emoji: String) {
        _state.update { current ->
            current.copy(
                clips = current.clips.map { clip ->
                    if (clip.id != clipId) clip else {
                        if (clip.likedByMe && clip.myReaction == emoji) {
                            clip.copy(
                                likedByMe = false,
                                myReaction = null,
                                likeCount = (clip.likeCount - 1).coerceAtLeast(0)
                            )
                        } else {
                            val delta = if (clip.likedByMe) 0 else 1
                            val updatedTop = (listOf(emoji) + clip.topReactions).distinct().take(3)
                            clip.copy(
                                likedByMe = true,
                                myReaction = emoji,
                                topReactions = updatedTop,
                                likeCount = (clip.likeCount + delta).coerceAtLeast(0)
                            )
                        }
                    }
                }
            )
        }
    }

    fun toggleClipSave(clipId: String) {
        _state.update { current ->
            current.copy(
                clips = current.clips.map { clip ->
                    if (clip.id != clipId) clip else clip.copy(savedByMe = !clip.savedByMe)
                }
            )
        }
    }

    fun toggleFollow(username: String) {
        _state.update { current ->
            val nextFollowed = if (username in current.followedUsernames) {
                current.followedUsernames - username
            } else {
                current.followedUsernames + username
            }
            current.copy(
                followedUsernames = nextFollowed,
                clips = current.clips.map { clip ->
                    if (clip.author.username == username) {
                        clip.copy(isFollowingAuthor = username in nextFollowed)
                    } else {
                        clip
                    }
                }
            )
        }
    }

    fun passSnehProfile(profileId: String) {
        _state.update { current ->
            current.copy(snehProfiles = current.snehProfiles.filterNot { it.id == profileId })
        }
    }

    fun resetSnehDeck() {
        val fresh = buildInitialState().snehProfiles
        _state.update { current ->
            val matchedIds = current.snehMatches.map { it.id }.toSet()
            current.copy(snehProfiles = fresh.filterNot { it.id in matchedIds })
        }
    }

    /** Returns the matched profile if mutual match occurred, or null otherwise. */
    fun likeSnehProfile(profileId: String, introMessage: String? = null): DemoSnehProfile? {
        val target = _state.value.snehProfiles.firstOrNull { it.id == profileId } ?: return null
        val isMatch = target.likesYouBack
        _state.update { current ->
            val remaining = current.snehProfiles.filterNot { it.id == profileId }
            if (!isMatch) {
                current.copy(snehProfiles = remaining)
            } else {
                val convId = "sneh_chat_${target.id}"
                val initialMessages = buildList {
                    if (!introMessage.isNullOrBlank()) {
                        add(DemoChatMessage("m_intro_${target.id}", introMessage.trim(), fromMe = true, timeLabel = "now"))
                    }
                    add(
                        DemoChatMessage(
                            "m_hi_${target.id}",
                            "Hey! So glad we matched on Sneh 👋",
                            fromMe = false,
                            timeLabel = "now"
                        )
                    )
                }
                val newConversation = DemoConversation(
                    id = convId,
                    peerName = target.name,
                    peerUsername = target.name.lowercase(Locale.US).replace(" ", "."),
                    avatarRes = target.photoRes,
                    isSneh = true,
                    unreadCount = 1,
                    messages = initialMessages
                )
                val newNotif = DemoNotification(
                    id = "n_match_${target.id}",
                    title = "New Sneh Match 💜",
                    body = "You and ${target.name} liked each other!",
                    timeAgo = "now",
                    isSneh = true,
                    unread = true
                )
                current.copy(
                    snehProfiles = remaining,
                    snehMatches = listOf(target) + current.snehMatches.filterNot { it.id == target.id },
                    conversations = listOf(newConversation) + current.conversations.filterNot { it.id == convId },
                    notifications = listOf(newNotif) + current.notifications
                )
            }
        }
        return if (isMatch) target else null
    }

    fun acceptSnehIncoming(incomingId: String): DemoSnehProfile? {
        val item = _state.value.snehIncoming.firstOrNull { it.id == incomingId } ?: return null
        val target = item.profile
        _state.update { current ->
            val convId = "sneh_chat_${target.id}"
            val initialMsgs = buildList {
                if (!item.introMessage.isNullOrBlank()) {
                    add(DemoChatMessage("m_in_${target.id}", item.introMessage, fromMe = false, timeLabel = item.timeAgo))
                } else {
                    add(DemoChatMessage("m_in_${target.id}", "Hi! Loved your Zolie profile ✨", fromMe = false, timeLabel = item.timeAgo))
                }
            }
            val newConv = DemoConversation(
                id = convId,
                peerName = target.name,
                peerUsername = target.name.lowercase(Locale.US).replace(" ", "."),
                avatarRes = target.photoRes,
                isSneh = true,
                unreadCount = 1,
                messages = initialMsgs
            )
            current.copy(
                snehIncoming = current.snehIncoming.filterNot { it.id == incomingId },
                snehMatches = listOf(target) + current.snehMatches.filterNot { it.id == target.id },
                conversations = listOf(newConv) + current.conversations.filterNot { it.id == convId }
            )
        }
        return target
    }

    fun passSnehIncoming(incomingId: String) {
        _state.update { current ->
            current.copy(snehIncoming = current.snehIncoming.filterNot { it.id == incomingId })
        }
    }

    fun sendChatMessage(conversationId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            current.copy(
                conversations = current.conversations.map { conv ->
                    if (conv.id != conversationId) conv else {
                        conv.copy(
                            unreadCount = 0,
                            messages = conv.messages + DemoChatMessage(
                                id = "msg_${UUID.randomUUID()}",
                                text = clean,
                                fromMe = true,
                                timeLabel = "now"
                            )
                        )
                    }
                }
            )
        }
    }

    fun markConversationRead(conversationId: String) {
        _state.update { current ->
            current.copy(
                conversations = current.conversations.map {
                    if (it.id == conversationId) it.copy(unreadCount = 0) else it
                }
            )
        }
    }

    fun markAllNotificationsRead() {
        _state.update { current ->
            current.copy(notifications = current.notifications.map { it.copy(unread = false) })
        }
    }

    fun getOrCreateConversationForSnehMatch(profile: DemoSnehProfile): String {
        val convId = "sneh_chat_${profile.id}"
        val existing = _state.value.conversations.firstOrNull { it.id == convId }
        if (existing != null) return existing.id
        _state.update { current ->
            val created = DemoConversation(
                id = convId,
                peerName = profile.name,
                peerUsername = profile.name.lowercase(Locale.US).replace(" ", "."),
                avatarRes = profile.photoRes,
                isSneh = true,
                messages = listOf(
                    DemoChatMessage("m_init_${profile.id}", "Hey! Nice to match with you on Sneh 💜", fromMe = false, timeLabel = "1h")
                )
            )
            current.copy(conversations = listOf(created) + current.conversations)
        }
        return convId
    }

    fun buildInitialState(): DemoState {
        val sreypich = UserSummaryDto("demo_u_1", "sreypich.k", "Sreypich Kim")
        val vannak = UserSummaryDto("demo_u_2", "vannak.pp", "Vannak Sok")
        val dara = UserSummaryDto("demo_u_3", "dara.eats", "Dara Meas")
        val bopha = UserSummaryDto("demo_u_4", "bopha.travels", "Bopha Chann")
        val piseth = UserSummaryDto("demo_u_5", "piseth.art", "Piseth Chhim")

        val now = System.currentTimeMillis()
        fun isoMinutesAgo(mins: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return sdf.format(Date(now - mins * 60_000L))
        }

        val posts = listOf(
            PostDto(
                id = "${DEMO_PREFIX}post_1",
                type = "photo",
                caption = "Golden hour reflection at Angkor Wat never gets old ✨ Woke up at 4:45 AM for this view!",
                visibility = "public",
                author = sreypich,
                media = listOf(MediaItemDto("demo_m_1", "image", drawableUri(R.drawable.welcome_temple))),
                place = PlaceDto("demo_p_sr", "landmark", "Angkor Wat", "អង្គរវត្ត"),
                likeCount = 184,
                topReactions = listOf("🙏", "💜"),
                commentCount = 2,
                shareCount = 19,
                createdAt = isoMinutesAgo(35)
            ),
            PostDto(
                id = "${DEMO_PREFIX}post_2",
                type = "poll",
                caption = "Planning a 3-day road trip with the squad next Friday 🚗 Where should we head?",
                visibility = "public",
                author = vannak,
                place = PlaceDto("demo_p_pp", "city", "Phnom Penh", "ភ្នំពេញ"),
                poll = PollDto(
                    options = listOf(
                        PollOptionDto("opt_1", "Kampot & Kep seafood", voteCount = 42, percent = 46),
                        PollOptionDto("opt_2", "Koh Rong Samloem", voteCount = 31, percent = 34),
                        PollOptionDto("opt_3", "Siem Reap cafe crawl", voteCount = 18, percent = 20)
                    ),
                    totalVotes = 91
                ),
                likeCount = 63,
                topReactions = listOf("🔥", "😂"),
                commentCount = 2,
                shareCount = 7,
                createdAt = isoMinutesAgo(130)
            ),
            PostDto(
                id = "${DEMO_PREFIX}post_3",
                type = "photo",
                caption = "Morning Nom Banh Chok with fresh herbs from Orussey Market 🍜 Nothing beats this at 7 AM.",
                visibility = "public",
                author = dara,
                media = listOf(MediaItemDto("demo_m_3", "image", drawableUri(R.drawable.welcome_food))),
                place = PlaceDto("demo_p_pp2", "city", "Phnom Penh", "ភ្នំពេញ"),
                likeCount = 247,
                topReactions = listOf("😍", "🙏"),
                commentCount = 2,
                shareCount = 31,
                createdAt = isoMinutesAgo(290)
            ),
            PostDto(
                id = "${DEMO_PREFIX}post_4",
                type = "photo",
                caption = "Clear turquoise water and zero emails until Monday 🌴",
                visibility = "public",
                author = bopha,
                media = listOf(MediaItemDto("demo_m_4", "image", drawableUri(R.drawable.welcome_beach))),
                place = PlaceDto("demo_p_kr", "island", "Koh Rong", "កោះរ៉ុង"),
                likeCount = 312,
                topReactions = listOf("💜", "🔥"),
                commentCount = 1,
                shareCount = 24,
                createdAt = isoMinutesAgo(640)
            )
        )

        val comments = mapOf(
            "${DEMO_PREFIX}post_1" to listOf(
                CommentDto("${DEMO_PREFIX}c1", vannak, "That mirror reflection is unreal 🔥", createdAt = isoMinutesAgo(24)),
                CommentDto("${DEMO_PREFIX}c2", bopha, "Worth the 4 AM alarm every single time!", createdAt = isoMinutesAgo(12))
            ),
            "${DEMO_PREFIX}post_2" to listOf(
                CommentDto("${DEMO_PREFIX}c3", dara, "Kampot pepper crab + sunset boat, easy choice!", createdAt = isoMinutesAgo(95)),
                CommentDto("${DEMO_PREFIX}c4", sreypich, "If you go to Siem Reap I'll show you the new coffee spots ☕", createdAt = isoMinutesAgo(60))
            ),
            "${DEMO_PREFIX}post_3" to listOf(
                CommentDto("${DEMO_PREFIX}c5", piseth, "Drop the stall location please 🙏", createdAt = isoMinutesAgo(200)),
                CommentDto("${DEMO_PREFIX}c6", vannak, "Now I'm hungry at my desk 😂", createdAt = isoMinutesAgo(140))
            ),
            "${DEMO_PREFIX}post_4" to listOf(
                CommentDto("${DEMO_PREFIX}c7", sreypich, "Save me a hammock!", createdAt = isoMinutesAgo(400))
            ),
            "${DEMO_PREFIX}clip_1" to listOf(
                CommentDto("${DEMO_PREFIX}c8", dara, "The sunset colors in Kampot hit different 🌅", createdAt = isoMinutesAgo(50))
            ),
            "${DEMO_PREFIX}clip_2" to listOf(
                CommentDto("${DEMO_PREFIX}c9", bopha, "So proud of Khmer classical arts 💜", createdAt = isoMinutesAgo(90))
            )
        )

        val stories = listOf(
            DemoStory("demo_st_1", sreypich, R.drawable.welcome_temple, "Sunrise coffee right outside Angkor", "Siem Reap", "18m"),
            DemoStory("demo_st_2", dara, R.drawable.welcome_food, "Breakfast bowl of the week 🍜", "Phnom Penh", "42m"),
            DemoStory("demo_st_3", bopha, R.drawable.welcome_beach, "Boat just docked at Koh Rong!", "Koh Rong", "1h"),
            DemoStory("demo_st_4", piseth, R.drawable.welcome_dance, "Rehearsal night at the Royal Pavilion", "Phnom Penh", "3h"),
            DemoStory("demo_st_5", vannak, R.drawable.welcome_sunset, "Chasing Mekong sunset skies", "Kampot", "5h")
        )

        val clips = listOf(
            DemoClip(
                id = "${DEMO_PREFIX}clip_1",
                author = vannak,
                imageRes = R.drawable.welcome_sunset,
                caption = "60 seconds of pure Mekong sunset calm 🌅 Who else needs a weekend by the river?",
                soundTitle = "Original Sound · Vannak Lo-Fi",
                placeLabel = "Kampot River",
                likeCount = 1420,
                commentCount = 1,
                shareCount = 185,
                isFollowingAuthor = true
            ),
            DemoClip(
                id = "${DEMO_PREFIX}clip_2",
                author = piseth,
                imageRes = R.drawable.welcome_dance,
                caption = "Behind the scenes before our Khmer classical performance tonight ✨",
                soundTitle = "Pinpeat Modern Remix · Phnom Penh",
                placeLabel = "Phnom Penh",
                likeCount = 3890,
                commentCount = 1,
                shareCount = 412
            ),
            DemoClip(
                id = "${DEMO_PREFIX}clip_3",
                author = dara,
                imageRes = R.drawable.welcome_food,
                caption = "Ranking the top 3 Nom Banh Chok spots before 8 AM 🍜 Save this for Sunday!",
                soundTitle = "Morning Market Vibes · Dara",
                placeLabel = "Orussey Market",
                likeCount = 2640,
                commentCount = 0,
                shareCount = 530,
                isFollowingAuthor = true
            ),
            DemoClip(
                id = "${DEMO_PREFIX}clip_4",
                author = bopha,
                imageRes = R.drawable.welcome_beach,
                caption = "POV: You took Friday off and caught the first ferry to Koh Rong 🏝️",
                soundTitle = "Island Breeze · Khmer Indie",
                placeLabel = "Koh Rong",
                likeCount = 5110,
                commentCount = 0,
                shareCount = 670
            )
        )

        val events = listOf(
            DemoEvent(
                id = "demo_ev_1",
                title = "Boat Racing on the Riverside",
                placeLabel = "Sisowath Quay",
                goingLabel = "2.1K going",
                imageRes = R.drawable.welcome_sunset
            ),
            DemoEvent(
                id = "demo_ev_2",
                title = "Live Music at Bassac Lane",
                placeLabel = "Street 308, BKK1",
                goingLabel = "340 going",
                imageRes = R.drawable.welcome_dance
            )
        )

        val snehProfiles = listOf(
            DemoSnehProfile(
                id = "sneh_1",
                name = "Kanya",
                age = 23,
                city = "Phnom Penh",
                distanceKm = 3,
                occupation = "UI Designer",
                bio = "Iced latte enthusiast, weekend cyclist around Koh Pich, and always hunting for cozy hidden bookstores.",
                promptQuestion = "MY PERFECT SUNDAY",
                promptAnswer = "Iced coffee near Toul Tom Poung, then catching sunset along the riverside 🌇",
                interests = listOf("☕ Iced coffee", "🏝️ Koh Rong", "🛕 Temples", "📚 Books", "🎸 Live music"),
                photoRes = R.drawable.welcome_sunset,
                likesYouBack = true,
                sparkIdeas = listOf("Ask about her café", "Share yours", "Say hi 👋")
            ),
            DemoSnehProfile(
                id = "sneh_2",
                name = "Rithy",
                age = 25,
                city = "Siem Reap",
                distanceKm = 8,
                occupation = "Film Photographer",
                bio = "Shooting 35mm film across Cambodia. Tell me your favorite noodle spot and we'll get along immediately.",
                promptQuestion = "BEST STREET FOOD IN TOWN",
                promptAnswer = "Num Pang Pate from the blue cart near Orussey Market. Not even up for debate 🥖",
                interests = listOf("📷 Film photos", "🛵 Night rides", "🍜 Kuy teav", "☕ Iced coffee", "🎸 Live music"),
                photoRes = R.drawable.welcome_temple,
                likesYouBack = false,
                sparkIdeas = listOf("Ask which cart", "Share your spot", "Say hi 👋")
            ),
            DemoSnehProfile(
                id = "sneh_3",
                name = "Chanthou",
                age = 24,
                city = "Phnom Penh",
                distanceKm = 5,
                occupation = "Architect",
                bio = "Loves coastal road trips to Kampot, indie Khmer playlists, and trying new recipes every Sunday.",
                promptQuestion = "TWO TRUTHS AND A LIE",
                promptAnswer = "I've kayaked in Kampot, I speak 3 languages, and I hate iced coffee.",
                interests = listOf("🍳 Cooking", "🎵 Music", "🌿 Nature", "☕ Coffee"),
                photoRes = R.drawable.welcome_beach,
                likesYouBack = true,
                sparkIdeas = listOf("Guess the lie", "Ask about Kampot", "Say hi 👋")
            ),
            DemoSnehProfile(
                id = "sneh_6",
                name = "Sophea",
                age = 23,
                city = "Phnom Penh",
                distanceKm = 2,
                occupation = "Art Curator",
                bio = "Weekend gallery hopper, night market foodie, and always up for live acoustic sets.",
                promptQuestion = "I GET WAY TOO EXCITED ABOUT",
                promptAnswer = "Night markets & street skewers 🍢 Counting down to Friday night.",
                interests = listOf("🎨 Art", "🍜 Street food", "🎶 Acoustic", "📷 Film"),
                photoRes = R.drawable.welcome_dance,
                likesYouBack = true,
                sparkIdeas = listOf("Ask her favorite stall", "Share yours", "Say hi 👋")
            ),
            DemoSnehProfile(
                id = "sneh_7",
                name = "Vireak",
                age = 26,
                city = "Kampot",
                distanceKm = 9,
                occupation = "Coffee Roaster",
                bio = "Roasting Mondulkiri beans by day and cruising down to Kep for sunset seafood.",
                promptQuestion = "WAY TO MY HEART",
                promptAnswer = "Good pour-over coffee and spontaneous weekend road trips 🚗",
                interests = listOf("☕ Coffee", "🌊 Beach", "🍜 Food", "✈️ Travel"),
                photoRes = R.drawable.welcome_food,
                likesYouBack = false,
                sparkIdeas = listOf("Ask about beans", "Suggest a trip", "Say hi 👋")
            )
        )

        val snehIncoming = listOf(
            DemoSnehIncoming(
                id = "inc_1",
                profile = DemoSnehProfile(
                    id = "sneh_4",
                    name = "Malis",
                    age = 22,
                    city = "Phnom Penh",
                    distanceKm = 4,
                    occupation = "Music Producer",
                    bio = "Making lo-fi beats and exploring Phnom Penh's live music scene.",
                    promptQuestion = "Song on repeat",
                    promptAnswer = "Anything acoustic on a rainy evening.",
                    interests = listOf("🎵 Music", "☕ Coffee", "💃 Dancing"),
                    photoRes = R.drawable.welcome_dance,
                    likesYouBack = true
                ),
                introMessage = "Saw you love Cambodia travel spots — have you been to Kampot this season?",
                timeAgo = "20m"
            ),
            DemoSnehIncoming(
                id = "inc_2",
                profile = DemoSnehProfile(
                    id = "sneh_5",
                    name = "Sokha",
                    age = 26,
                    city = "Phnom Penh",
                    distanceKm = 6,
                    occupation = "Chef",
                    bio = "Modern Khmer cuisine & specialty coffee nerd.",
                    promptQuestion = "Way to my heart",
                    promptAnswer = "Share a plate of spicy mango salad.",
                    interests = listOf("🍜 Food", "🍳 Cooking", "✈️ Travel"),
                    photoRes = R.drawable.welcome_food,
                    likesYouBack = true
                ),
                introMessage = null,
                timeAgo = "2h"
            )
        )

        val conversations = listOf(
            DemoConversation(
                id = "chat_reg_1",
                peerName = "Sreypich Kim",
                peerUsername = "sreypich.k",
                avatarRes = R.drawable.welcome_temple,
                isSneh = false,
                unreadCount = 1,
                messages = listOf(
                    DemoChatMessage("m1", "Hey! Welcome to Zolie 💜", fromMe = false, timeLabel = "10:12"),
                    DemoChatMessage("m2", "Are you going to the night market meetup this weekend?", fromMe = false, timeLabel = "10:13")
                )
            ),
            DemoConversation(
                id = "chat_reg_2",
                peerName = "Vannak Sok",
                peerUsername = "vannak.pp",
                avatarRes = R.drawable.welcome_sunset,
                isSneh = false,
                unreadCount = 0,
                messages = listOf(
                    DemoChatMessage("m3", "Did you vote on the Kampot road trip poll?", fromMe = false, timeLabel = "Yesterday"),
                    DemoChatMessage("m4", "Just voted! Kampot sounds awesome.", fromMe = true, timeLabel = "Yesterday")
                )
            )
        )

        val notifications = listOf(
            DemoNotification("n1", "Sreypich Kim", "liked your photo", "12m", unread = true),
            DemoNotification("n2", "Vannak Sok", "started following you", "1h", unread = true),
            DemoNotification("n3", "Sneh", "Malis sent you an intro message ✨", "20m", isSneh = true, unread = true),
            DemoNotification("n4", "Dara Meas", "commented: \"Drop the location!\"", "3h", unread = false)
        )

        return DemoState(
            posts = posts,
            commentsByTarget = comments,
            stories = stories,
            events = events,
            clips = clips,
            snehProfiles = snehProfiles,
            snehIncoming = snehIncoming,
            snehMatches = emptyList(),
            conversations = conversations,
            notifications = notifications,
            followedUsernames = setOf("sreypich.k", "vannak.pp", "dara.eats")
        )
    }

    private fun nowIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date())
    }

    companion object {
        const val DEMO_PREFIX = "demo_"
    }
}