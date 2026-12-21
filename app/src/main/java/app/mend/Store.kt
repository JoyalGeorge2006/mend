package app.mend

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.LocalDateTime

class Store private constructor(context: Context) : SQLiteOpenHelper(context, "mend.db", null, 1) {

    val appContext: Context = context.applicationContext

    companion object {
        @Volatile private var instance: Store? = null
        fun of(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE meds(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, food TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, position INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE med_times(id INTEGER PRIMARY KEY AUTOINCREMENT, med_id INTEGER NOT NULL, minutes INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE doses(id INTEGER PRIMARY KEY AUTOINCREMENT, med_id INTEGER NOT NULL, date TEXT NOT NULL, minutes INTEGER NOT NULL, status TEXT NOT NULL, at TEXT, snoozed_until TEXT, UNIQUE(med_id, date, minutes))")
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun seed(db: SQLiteDatabase) {
        val seeds = listOf(
            Triple("Taxim", Food.AFTER, listOf(480, 1260)),
            Triple("Colospa 135", Food.BEFORE, listOf(480, 1260)),
            Triple("Kabvie 20", Food.BEFORE, listOf(480))
        )
        seeds.forEachIndexed { index, (name, food, times) ->
            val values = ContentValues().apply {
                put("name", name)
                put("food", food.name)
                put("active", 1)
                put("position", index)
            }
            val id = db.insert("meds", null, values)
            times.forEach { minute ->
                db.insert("med_times", null, ContentValues().apply {
                    put("med_id", id)
                    put("minutes", minute)
                })
            }
        }
    }

    // ---------- medicines ----------

    fun meds(includeStopped: Boolean = false): List<Med> {
        val out = mutableListOf<Med>()
        val where = if (includeStopped) null else "active = 1"
        readableDatabase.query("meds", null, where, null, null, null, "position ASC, id ASC").use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(c.getColumnIndexOrThrow("id"))
                val name = c.getString(c.getColumnIndexOrThrow("name"))
                val food = Food.valueOf(c.getString(c.getColumnIndexOrThrow("food")))
                val active = c.getInt(c.getColumnIndexOrThrow("active")) == 1
                out.add(Med(id, name, food, timesFor(id), active))
            }
        }
        return out
    }

    fun med(id: Long): Med? = meds(includeStopped = true).firstOrNull { it.id == id }

    fun timesFor(medId: Long): List<MedTime> {
        val out = mutableListOf<MedTime>()
        readableDatabase.query("med_times", null, "med_id = ?", arrayOf(medId.toString()), null, null, "minutes ASC").use { c ->
            while (c.moveToNext()) {
                val minutes = c.getInt(c.getColumnIndexOrThrow("minutes"))
                out.add(MedTime(minutes / 60, minutes % 60))
            }
        }
        return out
    }

    fun addMed(name: String, food: Food, minutes: List<Int>): Long {
        val position = meds(includeStopped = true).size
        val id = writableDatabase.insert("meds", null, ContentValues().apply {
            put("name", name)
            put("food", food.name)
            put("active", 1)
            put("position", position)
        })
        setTimes(id, minutes)
        return id
    }

    fun updateMed(id: Long, name: String, food: Food, minutes: List<Int>) {
        writableDatabase.update("meds", ContentValues().apply {
            put("name", name)
            put("food", food.name)
        }, "id = ?", arrayOf(id.toString()))
        setTimes(id, minutes)
        // Drop today's future doses that no longer exist, so the checklist follows the edit.
        val keep = minutes.toSet()
        readableDatabase.query("doses", null, "med_id = ? AND date = ?", arrayOf(id.toString(), LocalDate.now().toString()), null, null, null).use { c ->
            val drop = mutableListOf<Long>()
            while (c.moveToNext()) {
                val doseId = c.getLong(c.getColumnIndexOrThrow("id"))
                val doseMinute = c.getInt(c.getColumnIndexOrThrow("minutes"))
                val status = c.getString(c.getColumnIndexOrThrow("status"))
                if (doseMinute !in keep && status == DoseStatus.PENDING.name) drop.add(doseId)
            }
            drop.forEach { doseId ->
                Alarms.cancel(appContext, doseId)
                writableDatabase.delete("doses", "id = ?", arrayOf(doseId.toString()))
            }
        }
    }

    private fun setTimes(medId: Long, minutes: List<Int>) {
        writableDatabase.delete("med_times", "med_id = ?", arrayOf(medId.toString()))
        minutes.distinct().sorted().forEach { minute ->
            writableDatabase.insert("med_times", null, ContentValues().apply {
                put("med_id", medId)
                put("minutes", minute)
            })
        }
    }

    /** Stop a medicine: it leaves Today and every future alarm is cancelled. History stays. */
    fun stopMed(id: Long) {
        writableDatabase.update("meds", ContentValues().apply { put("active", 0) }, "id = ?", arrayOf(id.toString()))
        readableDatabase.query("doses", null, "med_id = ? AND status = ?", arrayOf(id.toString(), DoseStatus.PENDING.name), null, null, null).use { c ->
            val ids = mutableListOf<Long>()
            while (c.moveToNext()) ids.add(c.getLong(c.getColumnIndexOrThrow("id")))
            ids.forEach { doseId ->
                writableDatabase.delete("doses", "id = ?", arrayOf(doseId.toString()))
                Alarms.cancel(appContext, doseId)
                Notifier.clear(appContext, doseId)
            }
        }
    }

    fun resumeMed(id: Long) {
        writableDatabase.update("meds", ContentValues().apply { put("active", 1) }, "id = ?", arrayOf(id.toString()))
    }

    // ---------- reconcile ----------

    /**
     * Brings the database up to date for `now`: yesterday's unticked doses become missed and
     * today's checklist is created. Safe to call on every entry point (app open, boot, alarm).
     */
    fun reconcile(now: LocalDateTime = LocalDateTime.now()) {
        val today = now.toLocalDate()
        val plan = Logic.planReconcile(today, meds(), pendingDoses(), dosesOn(today))
        plan.markMissed.forEach { id -> setStatus(id, DoseStatus.MISSED, null) }
        plan.insert.forEach { (medId, minute) -> insertDose(medId, today, minute) }
        lastReconciled = today
    }

    fun effective(dose: Dose, now: LocalDateTime = LocalDateTime.now()): DoseStatus = Logic.statusAt(dose, now)

    // ---------- doses ----------

    fun dosesOn(date: LocalDate): List<Dose> {
        val out = mutableListOf<Dose>()
        readableDatabase.query("doses", null, "date = ?", arrayOf(date.toString()), null, null, "minutes ASC, med_id ASC").use { c ->
            while (c.moveToNext()) out.add(readDose(c))
        }
        return out
    }

    fun dosesBetween(from: LocalDate, to: LocalDate): List<Dose> {
        val out = mutableListOf<Dose>()
        readableDatabase.query("doses", null, "date >= ? AND date <= ?", arrayOf(from.toString(), to.toString()), null, null, "date DESC, minutes ASC").use { c ->
            while (c.moveToNext()) out.add(readDose(c))
        }
        return out
    }

    fun dose(id: Long): Dose? {
        readableDatabase.query("doses", null, "id = ?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) return readDose(c)
        }
        return null
    }

    private fun readDose(c: android.database.Cursor): Dose {
        val atText = c.getString(c.getColumnIndexOrThrow("at"))
        val snoozeText = c.getString(c.getColumnIndexOrThrow("snoozed_until"))
        return Dose(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            medId = c.getLong(c.getColumnIndexOrThrow("med_id")),
            date = LocalDate.parse(c.getString(c.getColumnIndexOrThrow("date"))),
            minutes = c.getInt(c.getColumnIndexOrThrow("minutes")),
            status = DoseStatus.valueOf(c.getString(c.getColumnIndexOrThrow("status"))),
            at = atText?.let { LocalDateTime.parse(it) },
            snoozedUntil = snoozeText?.let { LocalDateTime.parse(it) }
        )
    }

    fun insertDose(medId: Long, date: LocalDate, minutes: Int): Long =
        writableDatabase.insertWithOnConflict("doses", null, ContentValues().apply {
            put("med_id", medId)
            put("date", date.toString())
            put("minutes", minutes)
            put("status", DoseStatus.PENDING.name)
        }, SQLiteDatabase.CONFLICT_IGNORE)

    fun setStatus(doseId: Long, status: DoseStatus, at: LocalDateTime?) {
        writableDatabase.update("doses", ContentValues().apply {
            put("status", status.name)
            put("at", at?.toString())
            put("snoozed_until", null as String?)
        }, "id = ?", arrayOf(doseId.toString()))
    }

    fun setSnooze(doseId: Long, until: LocalDateTime) {
        writableDatabase.update("doses", ContentValues().apply {
            put("snoozed_until", until.toString())
        }, "id = ?", arrayOf(doseId.toString()))
    }

    fun pendingDoses(): List<Dose> {
        val out = mutableListOf<Dose>()
        readableDatabase.query("doses", null, "status = ?", arrayOf(DoseStatus.PENDING.name), null, null, "date ASC, minutes ASC").use { c ->
            while (c.moveToNext()) out.add(readDose(c))
        }
        return out
    }

    // ---------- settings ----------

    fun setting(key: String): String? {
        readableDatabase.query("settings", null, "key = ?", arrayOf(key), null, null, null).use { c ->
            if (c.moveToFirst()) return c.getString(c.getColumnIndexOrThrow("value"))
        }
        return null
    }

    fun putSetting(key: String, value: String) {
        writableDatabase.insertWithOnConflict("settings", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    var snoozeMinutes: Int
        get() = setting("snooze_minutes")?.toIntOrNull() ?: 10
        set(value) = putSetting("snooze_minutes", value.toString())

    var lastReconciled: LocalDate?
        get() = setting("last_reconciled")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(value) {
            if (value != null) putSetting("last_reconciled", value.toString())
        }

    var setupDone: Boolean
        get() = setting("setup_done") == "1"
        set(value) = putSetting("setup_done", if (value) "1" else "0")

    var notificationsAsked: Boolean
        get() = setting("notif_asked") == "1"
        set(value) = putSetting("notif_asked", if (value) "1" else "0")
}
