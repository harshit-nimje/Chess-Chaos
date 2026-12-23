package com.pixelchess

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 4 win-chest slots. Each entry is tier to unlockAt (0 = not started). One unlocks at a time. */
object Chests {
    private val MINUTES = intArrayOf(15, 60, 180, 480)
    private val COINS = intArrayOf(40, 90, 200, 450)
    private var prefs: SharedPreferences? = null
    private var wins = 0
    var slots by mutableStateOf(List<Pair<Int, Long>?>(4) { null })
        private set

    fun load(c: Context) {
        val p = c.getSharedPreferences("chests", Context.MODE_PRIVATE)
        prefs = p
        wins = p.getInt("wins", 0)
        slots = List(4) { i -> p.getString("s$i", null)?.split(":")?.let { it[0].toInt() to it[1].toLong() } }
    }

    private fun store(next: List<Pair<Int, Long>?>) {
        slots = next
        prefs?.edit()?.apply {
            putInt("wins", wins)
            next.forEachIndexed { i, s -> putString("s$i", s?.let { "${it.first}:${it.second}" }) }
        }?.apply()
    }

    // tiers climb with each win, then loop; full slots = no chest
    fun award() {
        val i = slots.indexOf(null)
        if (i < 0) return
        val tier = wins++ % 4
        store(slots.toMutableList().also { it[i] = tier to 0L })
    }

    /** starts a locked chest, or opens a ready one and returns its coins */
    fun tap(i: Int, now: Long): Int {
        val (tier, at) = slots[i] ?: return 0
        val next = slots.toMutableList()
        if (at == 0L) {
            if (slots.any { it != null && it.second > now }) return 0
            next[i] = tier to now + MINUTES[tier] * 60_000L
            store(next)
        } else if (now >= at) {
            next[i] = null
            store(next)
            return COINS[tier]
        }
        return 0
    }

    fun label(i: Int, now: Long): String {
        val (tier, at) = slots[i] ?: return "EMPTY"
        if (at == 0L) return MINUTES[tier].let { if (it < 60) "${it}M" else "${it / 60}H" } + "\nSTART"
        val s = (at - now + 999) / 1000
        return if (s <= 0) "OPEN!" else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    }
}

@Composable
fun ChestSlots(reward: (Int) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    var won by remember { mutableIntStateOf(0) }
    if (won > 0) Reward(won, 0) { won = 0 }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        repeat(4) { i ->
            Box(Modifier.weight(1f).height(84.dp).press {
                val t = System.currentTimeMillis()
                val n = Chests.tap(i, t)
                now = t
                if (n > 0) { reward(n); won = n } // banked at once, then celebrated
            }.pixelBox(if (Chests.slots[i] == null) Steel else Wood), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (Chests.slots[i] != null) Image(ImageBitmap.imageResource(R.drawable.chest), null, Modifier.size(36.dp, 30.dp), filterQuality = FilterQuality.None)
                    Label(Chests.label(i, now).replace("\n", " "), 11, Gold)
                }
            }
        }
    }
}
