package com.zolie.app.feature.bubbles

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.MainActivity
import com.zolie.app.R
import com.zolie.app.ZolieApp
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.feature.chat.ChatThreadScreen
import com.zolie.app.feature.chat.ChatThreadViewModel
import com.zolie.app.feature.chat.RealtimeChatBridge
import com.zolie.app.feature.chat.chatRepository

/** The compact chat shown inside an Android chat bubble. */
class BubbleActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ZolieApp).container
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        setContent {
            val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            ZolieTheme(themeMode = themeMode) {
                if (conversationId == BubbleRules.PREVIEW_CONVERSATION || conversationId.isBlank()) {
                    PreviewChat(title)
                } else {
                    val session by container.sessionManager.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) {
                        if (container.sessionManager.state.value is SessionState.Loading) container.sessionManager.bootstrap()
                    }
                    when (val state = session) {
                        is SessionState.Authenticated -> {
                            val context = LocalContext.current
                            val repository = remember { chatRepository(container, context.applicationContext.contentResolver) }
                            val vm: ChatThreadViewModel = viewModel {
                                ChatThreadViewModel(conversationId, repository, RealtimeChatBridge(container.realtime), state.me.id)
                            }
                            ChatThreadScreen(
                                viewModel = vm,
                                onBack = ::finish,
                                onOpenGroupInfo = ::openInApp,
                                onOpenRoute = { openInApp() },
                                onShowMessage = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
                            )
                        }
                        SessionState.Loading -> Box(Modifier.fillMaxSize().background(ZolieTheme.colors.surfaceBackground), Alignment.Center) {
                            CircularProgressIndicator(color = ZolieTheme.colors.brandPrimary)
                        }
                        else -> LaunchedEffect(state) { openInApp() }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as ZolieApp).container.realtime.setForeground(true)
    }

    private fun openInApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_CONVERSATION = "com.zolie.app.bubble.conversation"
        const val EXTRA_TITLE = "com.zolie.app.bubble.title"

        fun intent(context: Context, conversationId: String, title: String): Intent =
            Intent(context, BubbleActivity::class.java)
                .setData(Uri.parse("zolie://chat/$conversationId"))
                .putExtra(EXTRA_CONVERSATION, conversationId)
                .putExtra(EXTRA_TITLE, title)
    }
}

@Composable
private fun PreviewChat(title: String) {
    val colors = ZolieTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .padding(ZolieSpacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatarCircle(avatarUrl = null, displayName = title.ifBlank { "Z" }, size = 40.dp)
            Spacer(Modifier.padding(start = ZolieSpacing.sm))
            Column {
                Text(title.ifBlank { stringResource(R.string.bubbles_preview_name) }, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(stringResource(R.string.bubbles_preview_badge), style = MaterialTheme.typography.labelSmall, color = colors.brandPrimary)
            }
        }
        Spacer(Modifier.height(ZolieSpacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm, Alignment.Bottom)) {
            PreviewBubble(stringResource(R.string.bubbles_preview_message), mine = false)
            PreviewBubble(stringResource(R.string.bubbles_preview_reply), mine = true)
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        Text(
            stringResource(R.string.bubbles_preview_footer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PreviewBubble(text: String, mine: Boolean) {
    val colors = ZolieTheme.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text,
            color = if (mine) colors.brandOnPrimary else colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .background(
                    if (mine) Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))
                    else androidx.compose.ui.graphics.SolidColor(colors.surfaceContainer),
                    RoundedCornerShape(20.dp)
                )
                .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
        )
    }
}
