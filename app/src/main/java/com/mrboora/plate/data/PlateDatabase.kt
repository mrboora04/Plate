package com.mrboora.plate.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Profile::class, FoodEntry::class, SavedFood::class, WeightEntry::class, Water::class, Workout::class],
    version = 11,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8)],
)
abstract class PlateDatabase : RoomDatabase() {
    abstract fun dao(): PlateDao

    companion object {
        /** 2.16.5: food_entry.kind, for the Add food tab's picture. Old rows stay blank and don't count. */
        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entry ADD COLUMN kind TEXT NOT NULL DEFAULT ''")
            }
        }

        /** 2.16.15: saved_food.recipe, so a homemade dish can be shared. Dishes made before have none. */
        val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_food ADD COLUMN recipe TEXT NOT NULL DEFAULT ''")
            }
        }

        /** 2.16.19: which of protein, carbs and fat a food never had, so it says "–" and not 0. Old rows stay as they were. */
        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entry ADD COLUMN unknown TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saved_food ADD COLUMN unknown TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saved_food ADD COLUMN quality INTEGER NOT NULL DEFAULT -1")
            }
        }

        @Volatile private var instance: PlateDatabase? = null

        fun get(context: Context): PlateDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PlateDatabase::class.java, "plate.db")
                .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                .build().also { instance = it }
        }

        /**
         * Tests only: Robolectric closes SQLite connections after each test, so the kept database
         * would hand the next test a dead connection ("Illegal connection pointer").
         */
        @androidx.annotation.VisibleForTesting
        fun resetForTests() = synchronized(this) { instance?.close(); instance = null }
    }
}
