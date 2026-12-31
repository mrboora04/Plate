package com.mrboora.plate

import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.Forecast
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.HealthSteps
import com.mrboora.plate.data.History
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeekBurn
import com.mrboora.plate.data.Workout
import com.mrboora.plate.data.Workouts
import com.mrboora.plate.data.WeekBurn.Level
import com.mrboora.plate.data.WeekBurn.Setup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Regular day / Irregular day (premium, Dec 27): one regular aim, and today's steps on top when the day is irregular. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class WeekBurnTest {
    private val date = LocalDate.of(2026, 12, 14)
    private val today = date.toEpochDay()
    private val light = Activity.LIGHT.factor
    private val me = Profile(name = "", sex = Sex.MALE, age = 28, heightCm = 180f, weightKg = 107f, goalWeightKg = 100f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 1f)
    private val on = Setup(stepsOn = true, irregular = today)
    private fun read(steps: Long, usual: Int? = 8_000) = HealthSteps.Read(today, usual, steps)
    private fun aims(p: Profile, steps: Long, s: Setup = on, usual: Int? = 8_000) = WeekBurn.aims(p, 1f, s, read(steps, usual), today)
    private fun state(p: Profile, steps: Long, s: Setup = on, usual: Int? = 8_000) = WeekBurn.DayState(s, read(steps, usual), aims(p, steps, s, usual), p, today)

    @Test fun nothingChangesUntilTheyAnswer() {
        assertEquals(light, WeekBurn.regularFactor(Setup(), light, null), 0f)
        assertEquals(light, WeekBurn.regularFactor(Setup(), light, 12_000), 0f)
        assertEquals(Nutrition.targets(me), WeekBurn.aims(me, 1f, Setup(), null, today).today)
    }

    /** Switching steps on with none found moved the goal date by eight days (2.16.16 test). */
    @Test fun stepsWithNoneFoundSayNothingNew() {
        assertFalse(WeekBurn.told(Setup(), 8_000)); assertFalse(WeekBurn.told(Setup(stepsOn = true), null))
        assertTrue(WeekBurn.told(Setup(stepsOn = true), 8_000))
    }

    @Test fun theLevelSlidesWithSteps() {
        assertEquals(1.2f, WeekBurn.factorFor(1_000), 0f); assertEquals(1.4f, WeekBurn.factorFor(6_250), 0.001f)
        assertEquals(1.5f, WeekBurn.factorFor(7_500), 0.001f); assertEquals(1.8f, WeekBurn.factorFor(20_000), 0f)
        // 100 more steps is a small step, not a jump.
        assertEquals(0.008f, WeekBurn.factorFor(7_550) - WeekBurn.factorFor(7_450), 0.001f)
        assertEquals(1.54f, WeekBurn.regularFactor(Setup(stepsOn = true), light, 8_000), 0.001f)
        // Not enough days yet: the profile counts.
        assertEquals(light, WeekBurn.regularFactor(Setup(stepsOn = true), light, null), 0f)
    }

    @Test fun oneLongWalkDoesNotMoveTheUsual() {
        val days = (1..28).associate { date.minusDays(it.toLong()) to if (it == 1) 40_000L else 7_000L }
        assertEquals(7_000, WeekBurn.usual(days, date))
    }

    /** The goal showed one number and then another while the steps were being read (audit, Dec 28). */
    @Test fun beforeStepsAreReadTheirLastLevelStands() {
        val s = Setup(stepsOn = true)
        assertEquals(Nutrition.targets(me, 1f, 1.6f), WeekBurn.aims(me, 1f, s, null, today, held = 1.6f).regular)
        assertEquals(Nutrition.targets(me, 1f, light), WeekBurn.aims(me, 1f, s, read(0, null), today, held = 1.6f).regular)
        assertEquals(Nutrition.targets(me), WeekBurn.aims(me, 1f, Setup(), null, today, held = 1.6f).regular)
    }

    /** Board StepsGoal: 100 kcal or more by itself is told; the person's own changes aren't. */
    @Test fun aGoalThatMovesByItselfIsTold() {
        val W = WeekBurn
        val kcal = { level: Float -> Nutrition.targets(me, 1f, level).kcal }
        val first = W.follow(null, 1.4f, true, today, kcal)
        assertFalse(first.fresh(today))
        // Small slides add up from the last level they saw.
        assertEquals(first, W.follow(first, 1.42f, true, today + 1, kcal))
        val moved = W.follow(first, 1.5f, true, today + 2, kcal)
        assertEquals(1.4f, moved.from!!, 0f); assertFalse(moved.looked)
        assertTrue(moved.fresh(today + 2)); assertTrue(moved.fresh(today + 4)); assertFalse(moved.fresh(today + 5))
        assertEquals(moved, W.follow(moved, 1.5f, true, today + 3, kcal))
        // Another activity in Edit profile, with steps not counting: not by itself.
        assertFalse(W.follow(WeekBurn.Seen(1.375f, false), 1.725f, false, today, kcal).fresh(today))
        // Enough days of steps at last, or the phone stopped sharing them: told.
        assertTrue(W.follow(WeekBurn.Seen(1.375f, false), 1.6f, true, today, kcal).fresh(today))
        assertTrue(W.follow(WeekBurn.Seen(1.6f, true), 1.375f, false, today, kcal).fresh(today))
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf(first, moved, null).forEach { W.saveSeen(c, it); assertEquals(it, W.seen(c)) }
    }

    @Test fun aDaysAimIsKept() {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val days = mapOf(today to WeekBurn.DayAim(2_250, 150, 250, 70, 1.6f, 120), today - 1 to WeekBurn.DayAim(1_850, 140, 180, 58, 1.4f, 0))
        WeekBurn.saveDayAims(c, days)
        assertEquals(days, WeekBurn.dayAims(c))
    }

    @Test fun usualIsEveryDayWithStepsOfTheLast28() {
        val days = (0..40).associate { date.minusDays(it.toLong()) to if (it == 0) 30_000L else if (it > 28) 50_000L else if (it % 2 == 0) 0L else 6_000L }
        assertEquals(6_000, WeekBurn.usual(days, date))
        assertNull(WeekBurn.usual((1..3).associate { date.minusDays(it.toLong()) to 6_000L }, date))
    }

    @Test fun anActiveDayIsAQuarterAndTwoThousandOver() {
        assertFalse(WeekBurn.isActive(9_999, 8_000)); assertTrue(WeekBurn.isActive(10_000, 8_000))
        assertFalse(WeekBurn.isActive(4_500, 3_000)); assertTrue(WeekBurn.isActive(5_000, 3_000))
        assertFalse(WeekBurn.isActive(14_000, 12_000)); assertTrue(WeekBurn.isActive(15_000, 12_000))
        val days = (1..28).associate { date.minusDays(it.toLong()) to if (it == 3 || it == 20) 17_400L else 8_000L } + (date to 30_000L)
        assertEquals(WeekBurn.Active(today - 3, 17_400), WeekBurn.lastActive(days, date))
        assertNull(WeekBurn.lastActive(days.mapValues { 8_000L }, date))
        assertEquals(HealthSteps.Read(today, WeekBurn.usual(days, date), 30_000L, WeekBurn.Active(today - 3, 17_400)), HealthSteps.Read.of(days, date))
    }

    @Test fun extraFollowsTheGoalAndItsCaps() {
        // 9,400 steps over × 0.0004 × 107 kg = 402 kcal: half when losing, all when keeping or gaining.
        assertEquals(201, WeekBurn.extra(Goal.LOSE, 107f, 17_400, 8_000, 1_900))
        assertEquals(402, WeekBurn.extra(Goal.MAINTAIN, 107f, 17_400, 8_000, 2_900))
        assertEquals(300, WeekBurn.extra(Goal.LOSE, 107f, 60_000, 8_000, 1_900))
        assertEquals(600, WeekBurn.extra(Goal.GAIN, 107f, 60_000, 8_000, 3_000))
        assertEquals(500, WeekBurn.extra(Goal.GAIN, 107f, 60_000, 8_000, 2_000)) // a quarter of the aim
        assertEquals(0, WeekBurn.extra(Goal.LOSE, 107f, 3_000, 8_000, 1_900))
    }

    @Test fun onlyAnIrregularDayMovesTheAim() {
        val a = aims(me, 17_400)
        assertEquals(201, a.extra); assertEquals(200, a.today.kcal - a.regular.kcal)
        assertEquals(a.regular.proteinG, a.today.proteinG)
        assertTrue(a.today.carbsG > a.regular.carbsG && a.today.fatG > a.regular.fatG)
        assertEquals(a.regular, aims(me, 17_400, Setup(stepsOn = true)).today)
        assertEquals(a.regular, aims(me, 17_400, on.copy(irregular = today - 1)).today) // off again at midnight
        assertEquals(a.regular, aims(me, 2_000).today)
        assertEquals(0, aims(me, 17_400, usual = null).extra)
        assertEquals(0, aims(me, 17_400, on.copy(stepsOn = false)).extra)
        // Steps not read yet: what was worked out last. Yesterday's reading is never today's.
        assertEquals(180, WeekBurn.aims(me, 1f, on, null, today, 180).extra)
        assertEquals(0, WeekBurn.aims(me, 1f, on, read(17_400).copy(day = today - 1), today).extra)
        assertEquals(0, WeekBurn.aims(me, 1f, on, HealthSteps.Read(today, allowed = false), today, 180).extra)
    }

    @Test fun theLowestAimSaysWhenItGrows() {
        val p = Profile(name = "", sex = Sex.FEMALE, age = 50, heightCm = 160f, weightKg = 80f, goalWeightKg = 65f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 1f)
        val s = state(p, 9_000)
        assertEquals(1_200, s.aims.today.kcal)
        val at = Regex("about ([\\d,]+) steps").find(s.line)!!.groupValues[1].replace(",", "").toLong()
        assertEquals(1_200, aims(p, at - 400).today.kcal)
        assertTrue(aims(p, at + 400).today.kcal > 1_200)
        // Too far under for the cap: never promises a step count.
        val far = state(p.copy(paceKgPerWeek = 1.5f), 9_000)
        assertEquals("Your aim is 1,200, the lowest Plate goes. Today\u2019s steps can\u2019t raise it.", far.line)
        assertEquals(1_200, aims(p.copy(paceKgPerWeek = 1.5f), 90_000).today.kcal)
    }

    private fun did(kind: String, minutes: Int, kg: Float = 107f) = Workout(day = today, kind = kind, minutes = minutes, kcal = Workouts.kcal(Workouts.kinds.first { it.name == kind }, minutes, kg))
    private fun moved(p: Profile, steps: Long, vararg w: Workout, s: Setup = on) = WeekBurn.aims(p, 1f, s, if (s.stepsOn) read(steps) else null, today, workouts = w.toList())

    /** Nutrition's rules (Dec 29): half when losing, one cap with the steps, and a run isn't counted twice. */
    @Test fun aWorkoutCountsOnAnIrregularDay() {
        val gym = did("Gym / weights", 45); val run = did("Run", 30)
        assertEquals(321, gym.kcal); assertEquals(471, run.kcal)
        assertEquals(161, moved(me, 5_000, gym).extra) // half of 321, no extra steps
        assertEquals(204, moved(me, 10_000, gym).extra) // with half of the 86 from 2,000 more steps
        assertEquals(235, moved(me, 10_000, run).extra) // the run is larger than its steps
        assertEquals(moved(me, 20_000).extra, moved(me, 20_000, did("Walk", 20)).extra) // the steps are larger than the walk
        assertEquals(300, moved(me, 17_400, gym, run).extra) // one cap for all of it
        assertEquals(321, moved(me.copy(goal = Goal.MAINTAIN), 5_000, gym).extra) // all of it when not losing
        val off = Setup(irregular = today)
        assertEquals(161, moved(me, 0, gym, s = off).extra)
        assertEquals(0, moved(me, 0, s = off).extra)
        assertEquals(0, moved(me, 5_000, gym, s = Setup(stepsOn = true)).extra) // a regular day already holds it
        assertEquals(0, moved(me, 5_000, gym, s = on.copy(irregular = today - 1)).extra)
        // Steps not read yet: what was saved, which has the workout in it already.
        assertEquals(204, WeekBurn.aims(me, 1f, on, null, today, 204, workouts = listOf(gym)).extra)
        assertEquals(161, WeekBurn.aims(me, 1f, on, null, today, 0, workouts = listOf(gym)).extra)
        assertEquals(161, WeekBurn.aims(me, 1f, on, HealthSteps.Read(today, allowed = false), today, 0, workouts = listOf(gym)).extra)
        val a = moved(me, 10_000, gym)
        assertEquals(a.regular.proteinG, a.today.proteinG); assertTrue(a.today.kcal > a.regular.kcal)
    }

    @Test fun whatTheWorkoutLineSays() {
        fun says(steps: Long, vararg w: Workout, p: Profile = me, s: Setup = on) =
            WeekBurn.DayState(s, if (s.stepsOn) read(steps) else null, moved(p, steps, *w, s = s), p, today, workouts = w.toList())
        val gym = did("Gym / weights", 45); val run = did("Run", 30); val off = Setup(irregular = today)
        assertEquals("Your goal already includes both (estimate).", says(14_000, gym).line)
        assertEquals("Your goal already includes the larger of the two (estimate).", says(14_000, run).line)
        assertEquals("Your goal already includes it (estimate).", says(5_000, gym).line)
        assertEquals("Your goal already includes it (estimate).", says(0, gym, s = off).line)
        assertEquals("Turn on steps, or add a workout, and your goal follows until midnight.", says(0, s = off).line)
        assertNull(says(14_000, gym).small); assertNotNull(says(14_000).small)
        assertEquals("Irregular day", says(0, gym).chip); assertEquals("Irregular day", says(0, gym, s = off).chip)
        val low = me.copy(age = 60, heightCm = 165f, weightKg = 85f, goalWeightKg = 75f)
        assertTrue(says(0, did("Yoga", 5, 85f), p = low, s = off).line.contains("the lowest Plate goes"))
    }

    @Test fun whatTheChipSays() {
        val off = Setup(stepsOn = true)
        assertEquals("Regular day", state(me, 9_000, off).chip)
        assertEquals("Irregular day?", state(me, 14_200, off).chip)
        assertEquals("Irregular day", state(me, 1_200).chip)
        assertEquals("Irregular, no steps", state(me, 0).chip)
        assertEquals("Irregular, no steps", state(me, 5_000, on.copy(stepsOn = false)).chip)
        assertFalse(state(me, 9_000, off).showsCount); assertTrue(state(me, 14_200, off).showsCount); assertTrue(state(me, 1_200).showsCount)
        assertTrue(state(me, 9_000, usual = null).line.startsWith("Plate needs 4 days of steps"))
    }

    @Test fun aPastDayIsJudgedByTheAimItHad() {
        val e = com.mrboora.plate.data.FoodEntry(1, today - 1, com.mrboora.plate.data.Meal.LUNCH, "Dal", "", 100f, 2_150f, 1f, 1f, 1f)
        assertEquals(com.mrboora.plate.data.DayStatus.OVER, History.summarise(listOf(e), emptyList(), emptyList(), 1_900).single().status)
        assertEquals(com.mrboora.plate.data.DayStatus.ON_TARGET, History.summarise(listOf(e), emptyList(), emptyList(), 1_900) { if (it == today - 1) 2_100 else 1_900 }.single().status)
    }

    @Test fun forecastUsesTheRegularLevelAndNoWorkouts() {
        val p = me.copy(weightKg = 80f, goalWeightKg = 75f, heightCm = 175f, paceKgPerWeek = 0.5f)
        val week = Forecast.week(p, 80f, 2200f, today) { 1.4f }
        assertEquals(Nutrition.bmr(p.sex, 80f, p.heightCm, p.age) * 1.4f, week.burn, 0.5f)
        assertTrue(week.in12Weeks < Forecast.today(p, 80f, 2200f, 0f, today).in12Weeks)
        assertEquals(Forecast.settlingKgAt(p, 2200f, 1.4f), week.settlesKg, 0.01f)
        // Nutrition's example (Dec 28): eating the aim moves toward the goal, at about the pace asked for.
        val man = Profile(name = "", sex = Sex.MALE, age = 30, heightCm = 175f, weightKg = 80f, goalWeightKg = 75f, activity = Activity.MODERATE, goal = Goal.LOSE, paceKgPerWeek = 0.5f)
        val aim = Nutrition.targets(man).kcal
        assertEquals(-0.5f, Forecast.week(man, 80f, aim.toFloat(), today) { man.activity.factor }.kgPerWeek, 0.05f)
    }
}
