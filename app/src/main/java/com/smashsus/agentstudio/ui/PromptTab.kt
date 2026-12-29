package com.smashsus.agentstudio.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smashsus.agentstudio.agent.AgentPrompt
import kotlinx.coroutines.delay

@Composable
fun PromptTab() {
    val context = LocalContext.current
    val accent = LocalAccent.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(14.dp))
        PageHeader(overline = "SYSTEM PROMPT", title = "Instructions") {
            StatusCapsule(text = "READ ONLY", color = Muted)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "This is the exact system message Agent Studio sends before every step. Screen snapshots and your commands arrive as separate user messages.",
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoChip(text = "${AgentPrompt.MAX_STEPS} STEPS", modifier = Modifier.weight(1f))
            InfoChip(text = "${AgentPrompt.MAX_HISTORY_MESSAGES} MSGS", modifier = Modifier.weight(1f))
            InfoChip(text = "JSON ONLY", modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("SYSTEM MESSAGE")
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth()) {
            SelectionContainer {
                Text(
                    text = AgentPrompt.SYSTEM,
                    color = InkText,
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassButton(
            text = if (copied) "Copied to clipboard" else "Copy prompt",
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Agent Studio system prompt", AgentPrompt.SYSTEM))
                copied = true
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(24.dp))
        SectionLabel("THE LOOP")
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth()) {
            LoopRow(
                number = "01",
                title = "Snapshot",
                body = "The accessibility service renders visible controls as numbered nodes with bounds, state and supported actions."
            )
            GlassDivider()
            LoopRow(
                number = "02",
                title = "Plan",
                body = "The model replies with one JSON object: a short thought, a list of actions, and whether the task is done."
            )
            GlassDivider()
            LoopRow(
                number = "03",
                title = "Act",
                body = "The local executor taps, types, scrolls or navigates. Screen-changing actions end the batch so the next plan uses fresh node IDs."
            )
            GlassDivider()
            LoopRow(
                number = "04",
                title = "Recheck",
                body = "A fresh snapshot goes back to the model. One invalid reply is retried, and the run stops at ${AgentPrompt.MAX_STEPS} steps or when the model marks it done. With an embedding model configured, near-identical screens trigger a nudge and three in a row stop the run."
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("LIMITS & PRIVACY")
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth()) {
            BulletRow("Password-marked fields are skipped. The agent reads the accessibility tree, not pixels, and does not read notifications.")
            Spacer(Modifier.height(10.dp))
            BulletRow("Snapshots and commands go only to the active provider you configure. The API key is never placed in prompts. If an embedding model is set, the command and screen labels are also sent to its endpoint for loop detection and routine recall; leave it blank to turn both off.")
            Spacer(Modifier.height(10.dp))
            BulletRow("Saved routines stay on this device: each one holds a command, the action trace that completed it and its embedding vector. Delete them from the Agent tab.")
            Spacer(Modifier.height(10.dp))
            BulletRow("Prompt guardrails are not a hard technical lock. The agent can misread a screen; watch what it does and stop it at any time.")
            Spacer(Modifier.height(10.dp))
            BulletRow("This build is text-command screen control only. There is no voice input, vision or background autonomy.")
        }

        Spacer(Modifier.height(118.dp))
    }
}

@Composable
private fun LoopRow(number: String, title: String, body: String) {
    val accent = LocalAccent.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = number,
            color = accent,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 3.dp).width(28.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = body,
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun BulletRow(text: String) {
    val accent = LocalAccent.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 7.dp)
                .width(6.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(2.dp))
                 .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
