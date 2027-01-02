package com.mrboora.plate.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlateDao {
    @Query("SELECT * FROM profile WHERE id = 0")
    fun profile(): Flow<Profile?>

    @Upsert
    suspend fun saveProfile(profile: Profile)

    /** Logging real food for a day replaces its estimate ([MissedDays]). */
    @Query("DELETE FROM food_entry WHERE day = :day AND unit = 'estimate' AND kind != 'usual_meal'")
    suspend fun deleteEstimates(day: Long)

    /** Real food for a meal replaces its "Usual dinner" ([UsualMeal]). */
    @Query("DELETE FROM food_entry WHERE day = :day AND meal = :meal AND unit = 'estimate' AND kind = 'usual_meal'")
    suspend fun deleteUsualMeal(day: Long, meal: Meal)

    @Query("SELECT * FROM food_entry WHERE day = :day ORDER BY createdAt")
    fun entries(day: Long): Flow<List<FoodEntry>>

    @Insert
    suspend fun addEntry(entry: FoodEntry): Long

    @Delete
    suspend fun deleteEntry(entry: FoodEntry)

    @androidx.room.Update
    suspend fun updateEntry(entry: FoodEntry)

    @Query("SELECT day, SUM(kcal) AS kcal FROM food_entry WHERE day BETWEEN :from AND :to GROUP BY day")
    fun dailyTotals(from: Long, to: Long): Flow<List<DayTotal>>

    @Query(
        "SELECT * FROM saved_food WHERE name LIKE '%' || :q || '%' OR brand LIKE '%' || :q || '%' " +
            "ORDER BY custom DESC, lastUsed DESC LIMIT 30"
    )
    suspend fun searchSaved(q: String): List<SavedFood>

    @Query("SELECT * FROM saved_food")
    suspend fun allSaved(): List<SavedFood>

    @Query("SELECT * FROM saved_food")
    fun savedFoods(): Flow<List<SavedFood>>

    /** How many times each food (by brand and name) was logged, for "most used first". */
    @Query("SELECT LOWER(TRIM(brand)) || '|' || LOWER(TRIM(name)) AS name, COUNT(*) AS n FROM food_entry GROUP BY 1")
    fun timesLogged(): Flow<List<NameCount>>

    @Query("SELECT * FROM saved_food ORDER BY lastUsed DESC LIMIT 20")
    fun recentFoods(): Flow<List<SavedFood>>

    @Query("SELECT * FROM saved_food WHERE `key` = :key")
    suspend fun savedFood(key: String): SavedFood?

    @Upsert
    suspend fun saveFood(food: SavedFood)

    @Query("DELETE FROM saved_food WHERE `key` = :key")
    suspend fun deleteFood(key: String)

    /** The last time this food was logged (not a missed-day estimate). */
    @Query("SELECT * FROM food_entry WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) AND LOWER(TRIM(brand)) = LOWER(TRIM(:brand)) AND unit != 'estimate' ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastOf(name: String, brand: String): FoodEntry?

    @Query("SELECT * FROM food_entry WHERE day BETWEEN :from AND :to")
    suspend fun entriesIn(from: Long, to: Long): List<FoodEntry>

    @Query("SELECT * FROM food_entry WHERE day BETWEEN :from AND :to ORDER BY day, createdAt")
    fun entriesBetween(from: Long, to: Long): Flow<List<FoodEntry>>

    @Query("SELECT * FROM water WHERE day BETWEEN :from AND :to")
    fun waterBetween(from: Long, to: Long): Flow<List<Water>>

    @Query("SELECT * FROM weight ORDER BY day")
    fun weights(): Flow<List<WeightEntry>>

    @Upsert
    suspend fun saveWeight(entry: WeightEntry)

    @Delete
    suspend fun deleteWeight(entry: WeightEntry)

    @Query("SELECT * FROM water WHERE day = :day")
    fun water(day: Long): Flow<Water?>

    @Query("SELECT * FROM workout WHERE day = :day ORDER BY id")
    fun workouts(day: Long): Flow<List<Workout>>

    @Query("SELECT * FROM workout WHERE day BETWEEN :from AND :to")
    fun workoutsBetween(from: Long, to: Long): Flow<List<Workout>>

    @Insert
    suspend fun addWorkout(workout: Workout)

    @Delete
    suspend fun deleteWorkout(workout: Workout)

    @Query("SELECT * FROM water WHERE day = :day")
    suspend fun waterNow(day: Long): Water?

    @Upsert
    suspend fun saveWater(water: Water)
}
