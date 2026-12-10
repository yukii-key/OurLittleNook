package com.codetrio.spatialflow.nook

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The "Fun" tab: a heartbeat you can send, a daily question you both answer, a love jar of little
 * notes, and a date-idea dice. Everything syncs through the same room as the chat.
 */
@Composable
internal fun FunTab(
    vm: NookViewModel,
    people: Map<String, NookPerson>,
    myId: String,
    daily: List<NookDaily>,
    jar: List<NookJarNote>,
    bottomPad: Dp
) {
    val p = LocalNook.current
    val todayId = remember { NookQuestions.todayId() }
    val past = daily.filter { it.id != todayId && it.answers.size >= 2 }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { HeartbeatCard(vm, people.values.firstOrNull { it.id != myId }) }
        item { DailyQuestionCard(vm, people, myId, daily) }
        item { LoveJarCard(vm, myId, jar) }
        item { DateIdeaCard() }
        if (past.isNotEmpty()) {
            item {
                Text("Our past answers 📖", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            items(past, key = { it.id }) { d -> PastAnswerCard(d, people, myId) }
        }
    }
}

@Composable
private fun FunCard(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.card)
            .border(2.dp, p.line, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

// ---------------------------------------------------------------------------
// Heartbeat
// ---------------------------------------------------------------------------

@Composable
private fun HeartbeatCard(vm: NookViewModel, other: NookPerson?) {
    val p = LocalNook.current
    val t = rememberInfiniteTransition(label = "beat")
    val s by t.animateFloat(1f, 1.22f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "s")
    val name = other?.name?.ifBlank { "your love" } ?: "your love"
    FunCard {
        Text("Thinking of you 💓", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            "Tap the heart to send $name a heartbeat. Their phone buzzes like a tiny heart (works while the app is running).",
            color = p.soft, fontSize = 12.sp
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                "💗",
                fontSize = 64.sp,
                modifier = Modifier
                    .graphicsLayer { scaleX = s; scaleY = s }
                    .clip(CircleShape)
                    .clickable { vm.sendPulse() }
                    .padding(8.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Daily question
// ---------------------------------------------------------------------------

@Composable
private fun DailyQuestionCard(
    vm: NookViewModel,
    people: Map<String, NookPerson>,
    myId: String,
    daily: List<NookDaily>
) {
    val p = LocalNook.current
    val todayId = remember { NookQuestions.todayId() }
    val today = daily.firstOrNull { it.id == todayId }
    val mine = today?.answers?.get(myId).orEmpty()
    val theirs = today?.answers?.entries?.firstOrNull { it.key != myId }?.value.orEmpty()
    val other = people.values.firstOrNull { it.id != myId }
    val otherName = other?.name?.ifBlank { "your love" } ?: "your love"
    var text by rememberSaveable { mutableStateOf("") }
    val bothAnswered = mine.isNotEmpty() && theirs.isNotEmpty()

    LaunchedEffect(bothAnswered) { if (bothAnswered) vm.celebrate() }

    FunCard {
        Text("Today’s question 💭", color = p.soft, fontSize = 12.sp)
        Text(NookQuestions.forToday(), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)

        if (mine.isEmpty()) {
            if (theirs.isNotEmpty()) {
                Text("💌 $otherName already answered! Answer to see theirs.", color = p.pink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            NookField(
                text, { text = it }, "Your answer (hidden until you both answer)",
                minLines = 2, maxLines = 5, maxLength = 400
            )
            NookButton("Lock in my answer 🔒") {
                if (text.isBlank()) vm.toast("Write something first 💭") else { vm.answerDaily(text); text = "" }
            }
        } else if (theirs.isEmpty()) {
            Text("Your answer is sealed 💌", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Waiting for $otherName to answer…", color = p.soft, fontSize = 13.sp)
        } else {
            val visible = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(
                visibleState = visible,
                enter = fadeIn(tween(600)) + scaleIn(tween(600), initialScale = 0.85f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnswerBubble("You", mine, mineSide = true)
                    AnswerBubble(otherName, theirs, mineSide = false)
                }
            }
        }
    }
}

@Composable
private fun AnswerBubble(who: String, answer: String, mineSide: Boolean) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (mineSide) p.mine else p.theirs)
            .border(2.dp, p.line, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(who, color = p.soft, fontSize = 11.sp)
        Text(answer, color = p.ink, fontSize = 15.sp)
    }
}

@Composable
private fun PastAnswerCard(d: NookDaily, people: Map<String, NookPerson>, myId: String) {
    val p = LocalNook.current
    FunCard {
        Text(d.id, color = p.soft, fontSize = 11.sp)
        Text(NookQuestions.forIndex(d.q), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        d.answers.forEach { (id, answer) ->
            val who = if (id == myId) "You" else people[id]?.name?.ifBlank { "Your love" } ?: "Your love"
            AnswerBubble(who, answer, mineSide = id == myId)
        }
    }
}

// ---------------------------------------------------------------------------
// Love jar
// ---------------------------------------------------------------------------

@Composable
private fun LoveJarCard(vm: NookViewModel, myId: String, jar: List<NookJarNote>) {
    val p = LocalNook.current
    var text by rememberSaveable { mutableStateOf("") }
    var shown by remember { mutableStateOf<NookJarNote?>(null) }
    val waiting = jar.filter { it.by != myId && it.openedTs == 0L }
    val mineCount = jar.count { it.by == myId }
    val t = rememberInfiniteTransition(label = "jar")
    val wobble by t.animateFloat(-7f, 7f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "wobble")

    FunCard {
        Text("Love jar 🫙", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "🫙", fontSize = 52.sp,
                modifier = Modifier.graphicsLayer { rotationZ = if (waiting.isNotEmpty()) wobble else 0f }
            )
            Column {
                Text(
                    when (waiting.size) {
                        0 -> "No new notes waiting for you"
                        1 -> "1 sweet note is waiting for you 💌"
                        else -> "${waiting.size} sweet notes are waiting for you 💌"
                    },
                    color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Text("You have put in $mineCount", color = p.soft, fontSize = 12.sp)
            }
        }
        if (waiting.isNotEmpty()) {
            NookButton("Pull out a note 🎀") {
                val n = waiting.random()
                shown = n
                vm.openJarNote(n)
            }
        }
        NookField(text, { text = it }, "Write a little note for your love…", minLines = 2, maxLines = 4, maxLength = 300)
        NookButton("Drop it in the jar 💌") {
            if (text.isBlank()) vm.toast("Write a note first 💭") else { vm.addJarNote(text); text = "" }
        }
    }

    shown?.let { n ->
        AlertDialog(
            onDismissRequest = { shown = null },
            confirmButton = { TextButton(onClick = { shown = null }) { Text("💗") } },
            title = { Text("A note for you 🎀") },
            text = { Text(n.text) }
        )
    }
}

// ---------------------------------------------------------------------------
// Date idea dice
// ---------------------------------------------------------------------------

private val DateIdeas = listOf(
    "Cook a new recipe together", "Watch the sunset somewhere new", "Build a blanket fort and watch a movie",
    "Make a playlist for each other", "Go for a late-night snack run", "Take silly photos with a filter",
    "Write each other a letter", "Try a food neither of you has had", "Stargaze and name constellations",
    "Have a video call picnic", "Learn a few words in a new language", "Plan a dream holiday together",
    "Bake something and rate it", "Play a game and loser makes tea", "Do a 20 minute dance party",
    "Draw each other and compare", "Look through old photos together", "Have a breakfast date",
    "Go for a walk and share one gratitude each", "Pick a show and watch an episode at the same time",
    "Make a bucket list for the year", "Try a new cafe", "Do a quiz about each other", "Make cards for each other"
)

@Composable
private fun DateIdeaCard() {
    val p = LocalNook.current
    var idea by rememberSaveable { mutableStateOf("") }
    var spins by remember { mutableIntStateOf(0) }
    val rot by animateFloatAsState(targetValue = spins * 360f, animationSpec = tween(700), label = "dice")
    FunCard {
        Text("Date idea roulette 🎲", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "🎲", fontSize = 44.sp,
                modifier = Modifier
                    .graphicsLayer { rotationZ = rot }
                    .clip(CircleShape)
                    .clickable { spins++; idea = DateIdeas.random() }
                    .padding(6.dp)
            )
            Text(
                if (idea.isEmpty()) "Tap the dice for a surprise idea" else idea,
                color = if (idea.isEmpty()) p.soft else p.ink,
                fontSize = 15.sp,
                fontWeight = if (idea.isEmpty()) FontWeight.Normal else FontWeight.Bold
            )
        }
    }
}
