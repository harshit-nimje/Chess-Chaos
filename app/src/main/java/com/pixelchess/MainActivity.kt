package com.pixelchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.time.LocalDate

val Navy = Color(0xFF14213D)
val Blue = Color(0xFF274C8F)
val Gold = Color(0xFFFFC93C)
val Green = Color(0xFF4CAF50)
val Grey = Color(0xFF6B7280)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("wallet", MODE_PRIVATE)
        val s = prefs.getString("w", null)?.split(",")?.map { it.toLong() }
        val start = if (s == null) Wallet() else
            Wallet(s[0].toInt(), s[1], s[2].toInt(), s.subList(3, 8).map { it.toInt() },
                s.getOrNull(8)?.toInt() ?: 1000, s.getOrNull(9) ?: 0, s.getOrNull(10)?.toInt() ?: 0)
        setContent {
            var wallet by remember { mutableStateOf(start) }
            App(wallet) { w ->
                wallet = w
                prefs.edit().putString("w", (listOf(w.coins, w.lastDay, w.streak) + w.cards + listOf(w.elo, w.stakeDay, w.stakes)).joinToString(",")).apply()
            }
        }
    }
}

@Composable
fun Label(text: String, size: Int = 16, color: Color = Color.White) =
    Text(text, color = color, fontSize = size.sp, fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Black, textAlign = TextAlign.Center)

@Composable
fun Sprite(piece: Piece, size: Dp, color: Color = Color.White) = PixelArt(piece.art, size, color)

@Composable
fun Figure(v: Int, size: Dp, modifier: Modifier = Modifier) =
    PixelArt(if (type(v) == KING) KING_ART else Piece.entries[type(v) - 1].art, size, if (v > 0) Ally else Enemy, modifier)

@Composable
fun PixelArt(art: List<String>, size: Dp, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val px = this.size.width / 8
    fun layer(c: Color, dx: Float, dy: Float) = art.forEachIndexed { y, row ->
        row.forEachIndexed { x, ch ->
            if (ch == '#') drawRect(c, Offset(x * px + dx, y * px + dy), Size(px + 1, px + 1))
        }
    }
    val o = px / 2
    listOf(-o to 0f, o to 0f, 0f to -o, 0f to o * 2).forEach { (dx, dy) -> layer(Color.Black, dx, dy) }
    layer(color, 0f, 0f)
}

@Composable
fun PixelButton(text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    Box(
        modifier.offset(y = if (down) 4.dp else 0.dp).background(Color.Black)
            .padding(start = 3.dp, top = 3.dp, end = 3.dp, bottom = if (down) 3.dp else 7.dp)
            .background(if (enabled) color else Grey)
            .clickable(source, null, enabled = enabled, onClick = onClick).padding(14.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, 18, if (color == Gold && enabled) Navy else Color.White) }
}

@Composable
fun App(w: Wallet, save: (Wallet) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var match by remember { mutableStateOf<Boolean?>(null) } // null = menu, true = ranked
    val ranked = match
    if (ranked != null) {
        Box(Modifier.fillMaxSize().background(Navy).safeDrawingPadding()) { Battle(w, ranked, save) { match = null } }
        return
    }
    Column(Modifier.fillMaxSize().background(Navy).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("STREAK ${w.streak}")
            Label("ELO ${w.elo}")
            Label("${w.coins} COINS", color = Gold)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab == 0) Home(w, save) { match = it } else Slots(w, save)
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("BATTLE", "SLOTS").forEachIndexed { i, name ->
                PixelButton(name, if (tab == i) Blue else Navy, Modifier.weight(1f)) { tab = i }
            }
        }
    }
}

@Composable
fun Home(w: Wallet, save: (Wallet) -> Unit, battle: (Boolean) -> Unit) {
    val today = LocalDate.now().toEpochDay()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Label("PIXEL CHESS", 30, Gold)
        Column(
            Modifier.fillMaxWidth().background(Blue).border(4.dp, Color.Black).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Sprite(Piece.QUEEN, 140.dp, Gold)
            Label("ARENA 1")
        }
        val used = if (w.stakeDay == today) w.stakes else 0
        val ranked = used < 3 && w.coins >= STAKE // caps how many coins the bot can be farmed for
        PixelButton(if (ranked) "BATTLE - $STAKE COINS (${3 - used} LEFT)" else "PRACTICE (FREE)", Gold, Modifier.fillMaxWidth()) {
            if (ranked) save(w.copy(coins = w.coins - STAKE, stakeDay = today, stakes = used + 1))
            battle(ranked)
        }
        val ready = today > w.lastDay
        PixelButton(if (ready) "OPEN DAILY CHEST" else "CHEST: BACK TOMORROW", Green, Modifier.fillMaxWidth(), ready) {
            save(claim(w, today))
        }
        Label("YOUR DECK")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Piece.entries.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Sprite(it, 40.dp)
                    Label("x${w.cards[it.ordinal]}")
                }
            }
        }
    }
}

@Composable
fun Slots(w: Wallet, save: (Wallet) -> Unit) {
    var drops by remember { mutableStateOf<List<Drop>>(emptyList()) }
    var stopped by remember { mutableIntStateOf(3) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(drops) {
        if (drops.isEmpty()) return@LaunchedEffect
        for (i in 1..30) {
            delay(70)
            tick = i
            if (i % 10 == 0) stopped = i / 10
        }
    }
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Label("PIECE SLOTS", 28, Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { i ->
                val done = i < stopped && drops.isNotEmpty()
                Column(
                    Modifier.weight(1f).background(Blue).border(4.dp, if (done) Gold else Color.Black).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Sprite(if (done) drops[i].piece else Piece.entries[(tick + i * 2) % 5], 64.dp)
                    Label(if (done) "x${drops[i].count}" else "?", 22)
                }
            }
        }
        PixelButton("SPIN - $SPIN_COST", Gold, Modifier.fillMaxWidth(), w.coins >= SPIN_COST && stopped == 3) {
            spin(w)?.let { (next, result) ->
                save(next) // saved before the animation, so killing the app can't reroll
                stopped = 0
                drops = result
            }
        }
        // odds shown openly: must match spin()
        Label("COPIES: 1 (60%)  2 (30%)  3 (10%)\nSLOT 2: KNIGHT/BISHOP 50/50\nSLOT 3: ROOK 80%  QUEEN 20% (x1)", 12)
    }
}
