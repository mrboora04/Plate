package com.mrboora.plate

import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.BodyCheck
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.data.DaySummary
import com.mrboora.plate.data.Forecast
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Your log vs your scale": real burn from the person's own log and scale. */
class BodyCheckTest {
    private val p = Profile(
        name = "A", sex = Sex.MALE, age = 30, heightCm = 178f, weightKg = 85f, goalWeightKg = 78f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f,
    )
    private val today = 20_000L

    private fun day(d: Long, kcal: Float) = DaySummary(d, kcal, 0f, 0f, 0f, 0, null, emptyList(), DayStatus.ON_TARGET)

    /** 9 weeks eating [kcal] a day, weighing in once a week, losing [kgPerWeek]. */
    private fun weeks(kcal: Float, kgPerWeek: Float, skipEvery: Int = 0): Pair<List<DaySummary>, List<WeightEntry>> {
        val days = (1..63).map { today - it }.filter { skipEvery == 0 || (today - it) % skipEvery != 0L }.map { day(it, kcal) }
        val weights = (0..63 step 7).map { back -> WeightEntry(today - back, 85f + kgPerWeek * (63 - back) / 7f) }
        return days to weights
    }

    @Test fun formulaFitsWhenScaleMatchesTheLog() {
        val life = Forecast.dailyLife(p, 84f)
        // Eating 550 under the formula's burn and losing exactly what that predicts.
        val (days, w) = weeks(life - 550f, -550f * 7f / Forecast.KCAL_PER_KG)
        val r = BodyCheck.check(p, days, w, emptyMap(), today)
        assertEquals(BodyCheck.Outcome.WITHIN_ERROR, r.outcome)
        assertEquals(1f, r.usable, 0f)
        assertEquals(null, BodyCheck.suggestion(p, 84f, r))
    }

    @Test fun burnsLessThanTheFormula() {
        val life = Forecast.dailyLife(p, 84f)
        // Logs 550 under the formula but loses only 0.2 kg a week instead of 0.5.
        val (days, w) = weeks(life - 550f, -0.2f)
        val r = BodyCheck.check(p, days, w, emptyMap(), today)
        assertEquals(BodyCheck.Outcome.DIFFERS, r.outcome)
        // Real burn = intake + 0.2 × 7700 / 7 = intake + 220, about 15% under the formula.
        assertEquals(life - 550f + 220f, r.realBurn!!, 15f)
        assertTrue("factor ${r.factor}", r.factor in 0.83f..0.87f)
        assertEquals(r.factor, r.usable, 0f)
        assertTrue(r.percent < 0)
        assertEquals(Forecast.dailyLife(p, 84f) * r.factor, BodyCheck.dailyLife(p, 84f, r), 0.5f)
        // Offered as a suggestion only.
        assertEquals(r.factor, BodyCheck.suggestion(p, 84f, r)!!.factor, 0f)
    }

    @Test fun workoutsAreKeptOutOfTheFactor() {
        val life = Forecast.dailyLife(p, 84f)
        // 300 kcal of logged workouts every day, scale matches log + workouts: formula fits.
        val (days, w) = weeks(life + 300f - 550f, -550f * 7f / Forecast.KCAL_PER_KG)
        val workouts = days.associate { it.day to 300 }
        assertEquals(BodyCheck.Outcome.WITHIN_ERROR, BodyCheck.check(p, days, w, workouts, today).outcome)
    }

    @Test fun impossibleGapIsALoggingGapNotABody() {
        val life = Forecast.dailyLife(p, 84f)
        // Logs 1,000 under the formula but gains weight: food is missing from the log.
        val (days, w) = weeks(life - 1000f, 0.2f)
        val r = BodyCheck.check(p, days, w, emptyMap(), today)
        assertEquals(BodyCheck.Outcome.LOG_GAP, r.outcome)
        assertEquals(1f, r.usable, 0f)
    }

    @Test fun waitsForEnoughData() {
        val life = Forecast.dailyLife(p, 84f)
        // Only 10 days logged and 2 weigh-ins.
        val r = BodyCheck.check(
            p, (1..10).map { day(today - it, life) }, listOf(WeightEntry(today - 10, 85f), WeightEntry(today, 84.8f)), emptyMap(), today,
        )
        assertEquals(BodyCheck.Outcome.NOT_YET, r.outcome)
        assertEquals(listOf("7 more weeks of logs", "2 more weigh-ins, at least 6 days apart (2 of 4)"), r.needs)
        assertEquals(7, r.weeksNeeded)
        assertEquals(today + 49, r.earliest)
        // Half-logged days (a banana) don't count.
        val (days, w) = weeks(life - 550f, -0.5f)
        val halfLogged = days.map { if (it.day % 2 == 0L) it.copy(kcal = 150f) else it }
        assertEquals(BodyCheck.Outcome.NOT_YET, BodyCheck.check(p, halfLogged, w, emptyMap(), today).outcome)
    }

    @Test fun smallGapsAreWithinTheMethodsError() {
        val life = Forecast.dailyLife(p, 84f)
        // Loses 0.35 kg a week instead of 0.5: 165 kcal a day off, under the 300 kcal error.
        val (days, w) = weeks(life - 550f, -0.35f)
        assertEquals(BodyCheck.Outcome.WITHIN_ERROR, BodyCheck.check(p, days, w, emptyMap(), today).outcome)
    }

    @Test fun weighInsCountOnlyAWeekApartAndEstimatesNeverCount() {
        val life = Forecast.dailyLife(p, 84f)
        val (days, _) = weeks(life - 550f, -0.2f)
        // The log predicts and the scale shows a change over the same weeks.
        val r0 = BodyCheck.check(p, days, weeks(life - 550f, -0.2f).second, emptyMap(), today)
        assertEquals(9, r0.weeks)
        assertEquals(-0.2f * 9f, r0.scaleKg!!, 0.05f)
        assertTrue(r0.expectedKg!! < r0.scaleKg!!)
        // Twice a week for two weeks: 5 weigh-ins, but only 3 a week or more apart.
        val twiceAWeek = listOf(14L, 11L, 7L, 4L, 0L).map { WeightEntry(today - it, 85f) }
        assertEquals(3, BodyCheck.spaced(twiceAWeek).size)
        assertEquals(BodyCheck.Outcome.NOT_YET, BodyCheck.check(p, days, twiceAWeek, emptyMap(), today).outcome)
        // Every 2 weeks over 6 weeks is enough weigh-ins.
        val fortnightly = listOf(42L, 28L, 14L, 0L).map { WeightEntry(today - it, 85f) }
        assertEquals(4, BodyCheck.spaced(fortnightly).size)
        // Estimated days are left out of the check entirely.
        val estimated = days.map { it.copy(estimated = true) }
        val r = BodyCheck.check(p, estimated, weeks(life - 550f, -0.2f).second, emptyMap(), today)
        assertEquals(BodyCheck.Outcome.NOT_YET, r.outcome)
        assertEquals(0, r.loggedDays)
    }

    @Test fun mostDaysMustBeLogged() {
        val life = Forecast.dailyLife(p, 84f)
        // Only every other day logged over 9 weeks: not "most days".
        val (days, w) = weeks(life - 550f, -0.5f, skipEvery = 2)
        val r = BodyCheck.check(p, days, w, emptyMap(), today)
        assertEquals(BodyCheck.Outcome.NOT_YET, r.outcome)
        assertEquals(listOf("most days fully logged"), r.needs)
    }

    /** Against the level the aim uses, activity isn't counted a second time (nutrition, Dec 28). */
    @Test fun measuredAgainstTheLevelBehindTheAim() {
        val resting = Forecast.dailyLife(p, 84f) / Forecast.DAILY_LIFE
        // Burns exactly resting x 1.42: eats 550 under it and loses what that predicts.
        val (days, w) = weeks(resting * 1.42f - 550f, -550f * 7f / Forecast.KCAL_PER_KG)
        assertEquals(BodyCheck.Outcome.DIFFERS, BodyCheck.check(p, days, w, emptyMap(), today).outcome)
        val r = BodyCheck.check(p, days, w, emptyMap(), today, aimOf = { 1.42f to 0f })
        assertEquals(BodyCheck.Outcome.WITHIN_ERROR, r.outcome)
        assertEquals(1f, r.factor, 0.02f)
    }
}
