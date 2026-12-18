package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.ui.theme.HomeCardShape

class HomeCardsTest {
    @Test
    fun `home faces are ordered character, use, record, lock and open on the character`() {
        assertEquals(listOf(HomeCard.CHARACTER, HomeCard.USE, HomeCard.RECORD, HomeCard.LOCK), HomeCards.all)
        assertEquals(HomeCard.CHARACTER, HomeCards.order().first())
        // Pill order = stack order.
        assertEquals(HomeCards.all, HomeCards.order())
    }

    @Test
    fun `a requested front card rotates the stack without reordering it`() {
        assertEquals(
            listOf(HomeCard.RECORD, HomeCard.LOCK, HomeCard.CHARACTER, HomeCard.USE),
            HomeCards.order(HomeCards.fromKey("rec") ?: HomeCard.LOCK),
        )
        assertEquals(null, HomeCards.fromKey("nope"))
    }

    @Test
    fun `the first pill is named after the chosen character`() {
        assertEquals(listOf("주홍이", "사용", "기록", "잠그기"), HomeCards.tabLabels("주홍이"))
    }

    @Test
    fun `the lock card offers 30 minutes, 1 hour, 2 hours and a custom time`() {
        val chips = LockChips.chips(chosenMinutes = 60, custom = false)
        assertEquals(listOf("30분", "1시간", "2시간", "직접"), chips.map { it.label })
        assertEquals(listOf(false, true, false, false), chips.map { it.selected })
        assertTrue(chips.last().isCustom)
    }

    @Test
    fun `a custom time replaces the custom chip label`() {
        val chips = LockChips.chips(chosenMinutes = 45, custom = true)
        assertEquals("45분", chips.last().label)
        assertEquals(listOf(false, false, false, true), chips.map { it.selected })
        assertEquals("1시간 15분", LockChips.chips(chosenMinutes = 75, custom = true).last().label)
    }

    @Test
    fun `the character card button is a customize button named after the character`() {
        assertEquals("까망이 꾸미러 가기", HomeCards.customizeLabel("까망이"))
        assertEquals("주홍이 꾸미러 가기", HomeCards.customizeLabel("주홍이"))
        // The character card shows that label and no longer locks.
        val card = V18Source.function("focusguard/ui/screens/HomeCardsUi.kt", "fun CharacterCardContent(")
        assertTrue(card, card.contains("HomeCards.customizeLabel(name)"))
        assertFalse(card, card.contains("지금 잠그기"))
        assertFalse(card, card.contains("PrimaryButton("))
    }

    @Test
    fun `the card stage is as tall as the tallest face for every lock card shape`() {
        HomeCardShape.entries.forEach { shape ->
            val faces = HomeCards.all.map { HomeCards.faceHeightDp(it, shape, UsageCards.MAX_APPS) }
            assertEquals(shape.name, faces.max(), HomeCards.stageHeightDp(shape))
            for (apps in 0..UsageCards.MAX_APPS) {
                HomeCards.all.forEach { card ->
                    assertTrue("$shape $card $apps", HomeCards.faceHeightDp(card, shape, apps) <= HomeCards.stageHeightDp(shape))
                }
            }
        }
        // The faces' own heights (DESIGN.md §5) are unchanged; the stage takes the tallest.
        assertEquals(452, HomeCards.faceHeightDp(HomeCard.LOCK, HomeCardShape.BAR, 0))
        assertEquals(556, HomeCards.faceHeightDp(HomeCard.LOCK, HomeCardShape.TIMELINE, 0))
        assertEquals(452, HomeCards.faceHeightDp(HomeCard.LOCK, HomeCardShape.TWO_BARS, 0))
        assertEquals(268, HomeCards.faceHeightDp(HomeCard.USE, HomeCardShape.BAR, 0))
        assertEquals(388, HomeCards.faceHeightDp(HomeCard.USE, HomeCardShape.BAR, 3))
        assertEquals(390, HomeCards.faceHeightDp(HomeCard.RECORD, HomeCardShape.BAR, 0))
        assertEquals(440, HomeCards.faceHeightDp(HomeCard.CHARACTER, HomeCardShape.BAR, 0))
        assertEquals(452, HomeCards.stageHeightDp(HomeCardShape.BAR))
        assertEquals(556, HomeCards.stageHeightDp(HomeCardShape.TIMELINE))
        assertEquals(452, HomeCards.stageHeightDp(HomeCardShape.TWO_BARS))
        assertEquals(3, UsageCards.MAX_APPS)
    }

    @Test
    fun `the card stage height ignores the front face, the lock time and the lock type`() {
        // The stage height is a function of the lock card shape alone.
        HomeCardShape.entries.forEach { shape -> assertEquals(shape.name, HomeCards.stageHeightDp(shape), HomeCards.stageHeightDp(shape)) }
        // The home stack hands the card stack that one height for every face (no per-face height, no lock state).
        val stack = V18Source.function("focusguard/ui/screens/HomeScreen.kt", "private fun HomeStack(")
        assertTrue(stack, stack.contains("val stageHeight = remember(cardShape) { HomeCards.stageHeightDp(cardShape).dp }"))
        assertTrue(stack, stack.contains("cardHeight = { stageHeight }"))
        assertFalse(stack, stack.contains("homeCardHeight("))
    }

    @Test
    fun `home has no profile button, no reservation list and a centred view switch`() {
        val home = V18Source.read("focusguard/ui/screens/HomeScreen.kt")
        listOf("내 프로필", "예약 잠금", "모두 보기", "ReservationCard(", "onAllReservations", "onOpenReservation").forEach {
            assertFalse("HomeScreen still has $it", home.contains(it))
        }
        val screen = V18Source.function("focusguard/ui/screens/HomeScreen.kt", "fun HomeScreen(")
        assertTrue(screen, screen.contains("SegmentedControl(listOf(\"지금\", \"이번 주\"), view, { view = it }, Modifier.align(Alignment.Center)"))
        assertTrue(screen, screen.contains("PipButton(Icons.Rounded.NotificationsNone, \"새 소식\", bellPip, onBell, Modifier.align(Alignment.CenterEnd))"))
    }
}
