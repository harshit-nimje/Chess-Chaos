package com.pixelchess

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp

/** A pawn's road to promotion, one painting per step. */
private class Chapter(val art: Int, val title: String, val line: String)

private val CHAPTERS = listOf(
    Chapter(R.drawable.chapter_first_move, "I. THE FIRST MOVE", "Small piece. Long road."),
    Chapter(R.drawable.chapter_crossing, "II. THE CROSSING", "No one gets across alone."),
    Chapter(R.drawable.chapter_stall, "III. THE STALL", "Wait too long and even kings go soft."),
    Chapter(R.drawable.chapter_night_before, "IV. THE NIGHT BEFORE", "Look at what you could become."),
    Chapter(R.drawable.chapter_last_rank, "V. THE LAST RANK", "One square at a time."),
)

@Composable
fun ChapterBanners() {
    val pager = rememberPagerState { CHAPTERS.size }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, pageSpacing = 12.dp) { page ->
            val c = CHAPTERS[page]
            Column(Modifier.fillMaxWidth().pixelBox(Steel).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Image(ImageBitmap.imageResource(c.art), c.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Box(Modifier.padding(top = 8.dp).pixelBox(Wood).padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Label(c.title, 18, Gold)
                }
                Label(c.line, 14)
            }
        }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            repeat(CHAPTERS.size) {
                Box(Modifier.size(8.dp).background(if (it == pager.currentPage) Gold else Color(0x66FFFFFF)))
            }
        }
    }
}
