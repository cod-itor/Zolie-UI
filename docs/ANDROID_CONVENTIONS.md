# Android conventions (Zolie-UI)

Short rules for the area agents (Feed+Stories+Events, People+Clips+Explore, Chat+Notifications+Sneh) so parallel work merges cleanly.

## Areas and ownership

| Area | Owns |
|---|---|
| Feed+Stories+Events | Home feed, post actions, comments, stories/highlights, events, places, hashtags |
| People+Clips+Explore | Profiles, follows/requests/blocks/mute/restrict/close friends, Clips/Reels, sounds, explore, search, collections |
| Chat+Notifications+Sneh | Conversations/messages/groups, notes, notifications + preferences, Dating/Sneh |

## File layout per area

```
core/network/api/<Area>Api.kt        Retrofit interface (already written, registered)
core/network/dto/<Area>Dtos.kt       DTOs (already written)
feature/<area>/<Area>Repository.kt   repository: wraps the API with safeApiCall/safeEmptyApiCall
feature/<area>/<Screen>ViewModel.kt  state + actions
feature/<area>/<Screen>Screen.kt     UI
res/values/strings_<area>.xml        English strings for the area
res/values-km/strings_<area>.xml     Khmer strings, same keys
```

- Don't register anything in AppContainer. Build your repository where the ViewModel is created: `viewModel { XViewModel(XRepository(container.xApi, container.json), container.realtime) }`. Keep repositories stateless, so creating one per screen is cheap.
- DTO fixes in your own `<Area>Dtos.kt`: add fields with defaults only; never rename or remove.

## Do not touch (shared, owned by groundwork)

- `core/di/AppContainer.kt` (every API and the realtime client are already registered)
- `ZolieRoot.kt`, `MainActivity.kt`, `core/designsystem/theme/*`, `core/network/*` outside your area's files
- `core/realtime/*`, `core/ui/*` (shared helpers), `res/values/strings.xml` / `values-km/strings.xml`
- Other areas' feature folders

If you need a change in one of these, put it in your report and don't make it yourself.

## Strings

Every user-visible string goes into `values/strings_<area>.xml` and `values-km/strings_<area>.xml`, with the same keys, prefixed with the area (`feed_`, `people_`, `chat_`, ...). No hard-coded text and no raw server messages. Errors go through `AppError.resolveMessage(context)`.

## Screen state: `core/ui/UiState.kt`

```kotlin
sealed interface UiState<T> { Loading; Content(data); Empty; Error(error) }  // Error.isOffline == AppError.Network
ZolieStateContent(state, onRetry, empty = EmptySpec(...), loading = { Skeleton() }) { data -> ... }
```

- Loading shows a skeleton, not a spinner, for lists.
- Empty always has a friendly title and, where it makes sense, an action.
- Error shows `ZolieErrorState` with retry. Offline (no connection) and server errors look different; the helper handles that.

## Lists: `core/ui/CursorPager.kt`

```kotlin
val pager = CursorPager(viewModelScope, key = { it.id }) { cursor -> repo.list(cursor) }
pager.refresh(); pager.loadMore()        // dedupe by id, end-of-list, load-more errors in pager.loadMoreError
pager.replace(id) { it.copy(...) }       // local updates (optimistic, realtime)
```

Every server list is `CursorPageDto<T>` (`items`, `nextCursor`). Show `pager.loadMoreError` once, as a snackbar, then call `consumeLoadMoreError()`.

## Optimistic actions: `core/ui/OptimisticToggles.kt`

Use it for like, save, follow, interested, mute and the like: update the UI at once, roll back and show the error on failure, and ignore double taps while a request is in flight.

```kotlin
toggles.toggle(post.id, current = post.liked, optimistic = !post.liked,
    apply = { liked -> pager.replace(post.id) { it.copy(liked = liked) } },
    request = { repo.setLiked(post.id, !post.liked) },
    onError = { showMessage(it) })
```

## Errors (hard rule)

- **No silent failures.** Never write `is ApiResult.Failure -> {}`, and never turn a failure into an empty list. Show it: a screen error state, an inline error, or a snackbar.
- Use `safeApiCall` / `safeEmptyApiCall`. 204 endpoints return `Response<Unit>`.
- Auth expiry and suspension are already handled globally (SessionManager). Don't sign the user out yourself.

## Realtime: `container.realtime`

- `container.realtime.events: SharedFlow<RealtimeEvent>`. The client connects only while signed in and in the foreground, reconnects with backoff, and subscribes to every user queue.
- Collect in a ViewModel and filter by type:
  `realtime.events.filterIsInstance<RealtimeEvent.NewMessage>().collect { ... }`
- Events: NewMessage / MessageUpdated / MessageRemoved / MessageAck, ReadReceipt / DeliveryReceipt, MessageReaction, ConversationChanged, Typing, Notification(+unreadCount), NewPost / PostRemoved, NewStory / StoryRemoved, Stats / NewComment / PollUpdated (only for watched ids), ReelStatus, Presence, ServerError.
- Send: `sendMessage(conversationId, SendMessageRequestDto)` (the ack arrives as MessageAck with your clientMessageId), `sendTyping`, `markRead`, `markDelivered`, `watch(postIds, reelIds)` for the posts/reels on screen. These return `false` when offline; fall back to REST.

## Demo content

`DemoContentStore` is being removed. The Home feed already shows real data only. Each remaining use is marked `// DEMO: replaced by <area>`: replace it with real data and delete the marker. The last area to finish deletes `core/demo/DemoContentStore.kt`, its AppContainer line and the MainShell wiring.

## Testing

- Unit-test repositories and ViewModel logic you add (fakes in `app/src/test/.../TestFakes.kt`; extend them, don't fork them).
- `./gradlew :app:testDebugUnitTest :app:assembleDebug` must pass before you report.
