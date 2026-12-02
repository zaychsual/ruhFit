package com.ruhraga.tracker.data

import android.content.Context
import com.ruhraga.tracker.ui.state.BackdateActivityDraft
import com.ruhraga.tracker.ui.state.CardioMode
import com.ruhraga.tracker.ui.state.CustomWorkoutItem
import com.ruhraga.tracker.ui.state.DailyActivityResume
import com.ruhraga.tracker.ui.state.DailyMetricsCalculator
import com.ruhraga.tracker.ui.state.DayMatrixStatus
import com.ruhraga.tracker.ui.state.ExerciseCategory
import com.ruhraga.tracker.ui.state.MatrixDayCell
import com.ruhraga.tracker.ui.state.PrayerItem
import com.ruhraga.tracker.ui.state.RuhRagaUiState
import com.ruhraga.tracker.ui.state.SunnahItem
import com.ruhraga.tracker.ui.state.TasbihState
import com.ruhraga.tracker.ui.state.TilawahState
import com.ruhraga.tracker.ui.state.WorkoutSetItem
import java.time.LocalDate
import java.time.YearMonth
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistence for daily activity logs and monthly discipline matrix
 * using SharedPreferences + org.json so history survives app restarts and day rollovers.
 */
class RuhRagaStorage(context: Context) {

    private val prefs = context.getSharedPreferences("ruh_raga_activity_prefs", Context.MODE_PRIVATE)

    fun saveState(state: RuhRagaUiState, date: LocalDate = LocalDate.now()) {
        val monthKey = "matrix_${YearMonth.from(date)}"
        val dayKey = "daily_log_$date"

        val matrixArray = serializeMatrixArray(state.matrixDays)
        val dailyJson = serializeDailyJson(state)

        val globalPlanArray = JSONArray()
        state.workoutPlan.filter { it.isMaster }.forEach { item ->
            globalPlanArray.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("sets", item.sets)
                    put("repsPerSet", item.repsPerSet)
                }
            )
        }

        val editor = prefs.edit()
            .putString(monthKey, matrixArray.toString())
            .putString(dayKey, dailyJson.toString())
            .putString("workout_plan_list", globalPlanArray.toString())
            .putBoolean("workout_plan_configured", state.isWorkoutPlanConfigured)
            .putInt("mushaf_bookmark_page", state.tilawah.bookmarkedPage ?: 0)
        if (state.tilawah.currentPage > 0) {
            editor.putInt("mushaf_last_page", state.tilawah.currentPage)
                .putString("mushaf_last_surah", state.tilawah.surahTitle)
                .putString("mushaf_last_juz", state.tilawah.juzLabel)
                .putString("mushaf_last_ayat_range", state.tilawah.ayatRange)
        }
        editor.apply()
    }

    fun loadBackdateDraft(
        date: LocalDate,
        liveState: RuhRagaUiState,
        today: LocalDate = LocalDate.now()
    ): BackdateActivityDraft? {
        if (date.isAfter(today)) return null
        val sourceState = if (date == today) {
            liveState
        } else {
            val cleanTemplate = RuhRagaUiState(
                workoutPlan = liveState.workoutPlan.map { it.copy(isCompletedToday = false) },
                isWorkoutPlanConfigured = liveState.isWorkoutPlanConfigured,
                selectedExercise = liveState.selectedExercise,
                cardioMode = liveState.cardioMode
            )
            restoreDailyLog(cleanTemplate, date)
        }

        return BackdateActivityDraft(
            date = date,
            prayers = sourceState.prayers,
            sunnahItems = sourceState.sunnahItems,
            tilawahCompleted = sourceState.tilawah.isCompletedToday,
            workoutPlan = sourceState.workoutPlan,
            selectedExercise = sourceState.selectedExercise,
            currentExerciseReps = sourceState.currentExerciseReps,
            cardioMode = sourceState.cardioMode,
            cardioDurationMin = sourceState.cardioDurationMin,
            cardioDistanceKm = sourceState.cardioDistanceKm
        )
    }

    fun saveBackdateActivity(
        draft: BackdateActivityDraft,
        liveState: RuhRagaUiState,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (draft.date.isAfter(today)) return false
        val safeReps = draft.currentExerciseReps.coerceAtLeast(0)
        val safeDuration = draft.cardioDurationMin.coerceAtLeast(0)
        val safeDistance = draft.cardioDistanceKm.coerceAtLeast(0f)

        val cleanTemplate = RuhRagaUiState(
            workoutPlan = liveState.workoutPlan.map { it.copy(isCompletedToday = false) },
            isWorkoutPlanConfigured = liveState.isWorkoutPlanConfigured,
            selectedExercise = draft.selectedExercise,
            cardioMode = draft.cardioMode
        )
        val existingDayState = restoreDailyLog(cleanTemplate, draft.date)
        val planCompletedReps = draft.workoutPlan.filter { it.isCompletedToday }.sumOf { it.totalReps }
        val effectiveTotalReps = maxOf(planCompletedReps, safeReps, existingDayState.totalSessionReps)

        val updatedDayState = existingDayState.copy(
            prayers = draft.prayers,
            sunnahItems = draft.sunnahItems,
            tilawah = existingDayState.tilawah.copy(
                isCompletedToday = draft.tilawahCompleted,
                progressPercent = if (draft.tilawahCompleted) 100 else 0
            ),
            workoutPlan = draft.workoutPlan,
            selectedExercise = draft.selectedExercise,
            currentExerciseReps = safeReps,
            totalSessionReps = effectiveTotalReps,
            cardioMode = draft.cardioMode,
            cardioDurationMin = safeDuration,
            cardioDistanceKm = safeDistance
        )

        val targetMonth = YearMonth.from(draft.date)
        val newCell = DailyMetricsCalculator.computeDayCell(
            day = draft.date.dayOfMonth,
            prayers = updatedDayState.prayers,
            sunnahItems = updatedDayState.sunnahItems,
            tilawahCompleted = updatedDayState.tilawah.isCompletedToday,
            workoutPlan = updatedDayState.workoutPlan,
            selectedExercise = updatedDayState.selectedExercise,
            currentExerciseReps = updatedDayState.currentExerciseReps,
            totalSessionReps = updatedDayState.totalSessionReps,
            cardioDurationMin = updatedDayState.cardioDurationMin
        )

        val updatedMonthCells = loadMatrixForMonth(targetMonth).map { cell ->
            if (cell.day == draft.date.dayOfMonth) newCell else cell
        }

        prefs.edit()
            .putString("matrix_$targetMonth", serializeMatrixArray(updatedMonthCells).toString())
            .putString("daily_log_${draft.date}", serializeDailyJson(updatedDayState).toString())
            .apply()
        return true
    }

    fun loadHistorySlices(today: LocalDate = LocalDate.now()): Pair<List<MatrixDayCell>, List<MatrixDayCell>> {
        val currentMonth = YearMonth.from(today)
        return loadPreviousMonthsCells(currentMonth) to loadPreviousMonthTailCells(today)
    }

    private fun serializeMatrixArray(cells: List<MatrixDayCell>): JSONArray {
        val matrixArray = JSONArray()
        cells.forEach { cell ->
            matrixArray.put(
                JSONObject().apply {
                    put("day", cell.day)
                    put("status", cell.status.name)
                    put("ruhPercent", cell.ruhPercent)
                    put("ragaPercent", cell.ragaPercent)
                    put("completionPercent", cell.completionPercent)
                    put("summary", cell.summary)
                }
            )
        }
        return matrixArray
    }

    private fun serializeDailyJson(state: RuhRagaUiState): JSONObject {
        return JSONObject().apply {
            val prayersArray = JSONArray()
            state.prayers.forEach { p ->
                prayersArray.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("isCompleted", p.isCompleted)
                        put("isJamaah", p.isJamaah)
                        put("completedAt", p.completedAt ?: "")
                    }
                )
            }
            put("prayers", prayersArray)

            val sunnahArray = JSONArray()
            state.sunnahItems.forEach { s ->
                sunnahArray.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("isCompleted", s.isCompleted)
                    }
                )
            }
            put("sunnah", sunnahArray)

            put(
                "tilawah",
                JSONObject().apply {
                    put("isCompletedToday", state.tilawah.isCompletedToday)
                    put("progressPercent", state.tilawah.progressPercent)
                    put("currentPage", state.tilawah.currentPage)
                    put("surahTitle", state.tilawah.surahTitle)
                    put("juzLabel", state.tilawah.juzLabel)
                    put("ayatRange", state.tilawah.ayatRange)
                }
            )

            put(
                "tasbih",
                JSONObject().apply {
                    put("subhanallah", state.tasbih.subhanallah)
                    put("alhamdulillah", state.tasbih.alhamdulillah)
                    put("allahuAkbar", state.tasbih.allahuAkbar)
                }
            )

            put("selectedExercise", state.selectedExercise.name)
            put("currentExerciseReps", state.currentExerciseReps)
            put("totalSessionReps", state.totalSessionReps)
            put("currentSetNumber", state.currentSetNumber)
            put("activeTimerReps", state.activeTimerReps)

            val setsArray = JSONArray()
            state.completedSets.forEach { set ->
                setsArray.put(
                    JSONObject().apply {
                        put("setNumber", set.setNumber)
                        put("reps", set.reps)
                        put("restFormatted", set.restFormatted)
                        put("isDone", set.isDone)
                    }
                )
            }
            put("completedSets", setsArray)

            put("cardioMode", state.cardioMode.name)
            put("cardioDistanceKm", state.cardioDistanceKm.toDouble())
            put("cardioDurationMin", state.cardioDurationMin)
            put("cardioCalories", state.cardioCalories)

            val planStatusArray = JSONArray()
            state.workoutPlan.forEach { item ->
                planStatusArray.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("name", item.name)
                        put("sets", item.sets)
                        put("repsPerSet", item.repsPerSet)
                        put("isCompletedToday", item.isCompletedToday)
                        put("isMaster", item.isMaster)
                    }
                )
            }
            put("workoutPlanDaily", planStatusArray)
        }
    }

    fun restoreInto(baseState: RuhRagaUiState, date: LocalDate = LocalDate.now()): RuhRagaUiState {
        val currentMonth = YearMonth.from(date)
        var result = restoreWorkoutPlan(baseState)
        result = restoreMushafGlobals(result)
        result = restoreMatrix(result, currentMonth)
        result = restoreDailyLog(result, date)
        return result.copy(
            displayedMatrixDays = result.matrixDays,
            previousMonthsMatrixDays = loadPreviousMonthsCells(currentMonth),
            previousMonthTailDays = loadPreviousMonthTailCells(date)
        )
    }

    private fun restoreMushafGlobals(state: RuhRagaUiState): RuhRagaUiState {
        val lastPage = prefs.getInt("mushaf_last_page", 0)
        val bookmarkPage = prefs.getInt("mushaf_bookmark_page", 0).takeIf { it > 0 }
        val lastSurah = prefs.getString("mushaf_last_surah", null)
        val lastJuz = prefs.getString("mushaf_last_juz", null)
        val lastRange = prefs.getString("mushaf_last_ayat_range", null)
        return state.copy(
            tilawah = state.tilawah.copy(
                currentPage = if (lastPage > 0) lastPage else state.tilawah.currentPage,
                surahTitle = lastSurah ?: state.tilawah.surahTitle,
                juzLabel = lastJuz ?: state.tilawah.juzLabel,
                ayatRange = lastRange ?: state.tilawah.ayatRange,
                bookmarkedPage = bookmarkPage
            )
        )
    }

    fun loadMatrixForMonth(yearMonth: YearMonth): List<MatrixDayCell> {
        val totalDays = yearMonth.lengthOfMonth()
        val emptyList = (1..totalDays).map { day ->
            MatrixDayCell(
                day = day,
                status = DayMatrixStatus.REST,
                ruhPercent = 0,
                ragaPercent = 0,
                completionPercent = 0,
                summary = "Belum ada aktivitas tercatat"
            )
        }
        val raw = prefs.getString("matrix_$yearMonth", null) ?: return emptyList
        return try {
            val array = JSONArray(raw)
            val loadedMap = mutableMapOf<Int, MatrixDayCell>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val day = obj.getInt("day")
                val status = runCatching {
                    DayMatrixStatus.valueOf(obj.getString("status"))
                }.getOrDefault(DayMatrixStatus.REST)
                loadedMap[day] = MatrixDayCell(
                    day = day,
                    status = status,
                    ruhPercent = obj.optInt("ruhPercent", 0),
                    ragaPercent = obj.optInt("ragaPercent", 0),
                    completionPercent = obj.optInt("completionPercent", 0),
                    summary = obj.optString("summary", "Belum ada aktivitas tercatat")
                )
            }
            emptyList.map { cell -> loadedMap[cell.day] ?: cell }
        } catch (_: Exception) {
            emptyList
        }
    }

    fun loadDailyActivityResume(
        date: LocalDate,
        workoutPlan: List<CustomWorkoutItem>,
        matrixCell: MatrixDayCell?,
        today: LocalDate = LocalDate.now()
    ): DailyActivityResume? {
        if (date.isAfter(today)) return null
        val raw = prefs.getString("daily_log_$date", null)
        if (raw == null) {
            return DailyActivityResume(
                date = date,
                ruhPercent = matrixCell?.ruhPercent ?: 0,
                ragaPercent = matrixCell?.ragaPercent ?: 0,
                harmonyPercent = matrixCell?.completionPercent ?: 0,
                completedPrayers = emptyList(),
                completedSunnah = emptyList(),
                tilawahDone = false,
                workoutItems = if (matrixCell != null && matrixCell.status != DayMatrixStatus.REST) {
                    listOf(matrixCell.summary)
                } else {
                    emptyList()
                },
                totalReps = 0,
                cardioSummary = null
            )
        }
        return try {
            val obj = JSONObject(raw!!)
            val prayerLabels = mapOf(
                "subuh" to "Subuh",
                "dzuhur" to "Dzuhur",
                "ashar" to "Ashar",
                "maghrib" to "Maghrib",
                "isya" to "Isya"
            )
            val completedPrayers = mutableListOf<Pair<String, Boolean>>()
            val prayersArr = obj.optJSONArray("prayers")
            if (prayersArr != null) {
                for (i in 0 until prayersArr.length()) {
                    val pObj = prayersArr.getJSONObject(i)
                    if (pObj.optBoolean("isCompleted", false)) {
                        val id = pObj.getString("id")
                        completedPrayers.add((prayerLabels[id] ?: id) to pObj.optBoolean("isJamaah", false))
                    }
                }
            }

            val sunnahLabels = mapOf(
                "tahajjud" to "Tahajjud",
                "dhuha" to "Dhuha",
                "rawatib" to "Rawatib",
                "witir" to "Witir"
            )
            val completedSunnah = mutableListOf<String>()
            val sunnahArr = obj.optJSONArray("sunnah")
            if (sunnahArr != null) {
                for (i in 0 until sunnahArr.length()) {
                    val sObj = sunnahArr.getJSONObject(i)
                    if (sObj.optBoolean("isCompleted", false)) {
                        val id = sObj.getString("id")
                        completedSunnah.add(sunnahLabels[id] ?: id)
                    }
                }
            }

            val tilawahDone = obj.optJSONObject("tilawah")?.optBoolean("isCompletedToday", false) ?: false
            val planNames = workoutPlan.associateBy { it.id }
            val workoutItems = mutableListOf<String>()
            val planArr = obj.optJSONArray("workoutPlanDaily")
            if (planArr != null) {
                for (i in 0 until planArr.length()) {
                    val itemObj = planArr.getJSONObject(i)
                    if (itemObj.optBoolean("isCompletedToday", false)) {
                        val id = itemObj.getString("id")
                        val name = planNames[id]?.name ?: "Latihan"
                        val sets = itemObj.optInt("sets", 3)
                        val reps = itemObj.optInt("repsPerSet", 15)
                        workoutItems.add("$name ($sets set × $reps reps = ${sets * reps} reps)")
                    }
                }
            }

            val totalReps = obj.optInt("totalSessionReps", 0)
            val cardioDur = obj.optInt("cardioDurationMin", 0)
            val cardioSummary = if (cardioDur > 0) {
                val dist = obj.optDouble("cardioDistanceKm", 0.0)
                val kcal = obj.optInt("cardioCalories", 0)
                val modeName = obj.optString("cardioMode", "RUN")
                val modeLabel = runCatching { CardioMode.valueOf(modeName).label }.getOrDefault("Cardio")
                "$modeLabel • ${"%.1f".format(dist)} km • $cardioDur min • $kcal kcal"
            } else null

            DailyActivityResume(
                date = date,
                ruhPercent = matrixCell?.ruhPercent ?: 0,
                ragaPercent = matrixCell?.ragaPercent ?: 0,
                harmonyPercent = matrixCell?.completionPercent ?: 0,
                completedPrayers = completedPrayers,
                completedSunnah = completedSunnah,
                tilawahDone = tilawahDone,
                workoutItems = workoutItems,
                totalReps = totalReps,
                cardioSummary = cardioSummary
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun restoreWorkoutPlan(state: RuhRagaUiState): RuhRagaUiState {
        val configured = prefs.getBoolean("workout_plan_configured", false)
        val raw = prefs.getString("workout_plan_list", null) ?: return state.copy(isWorkoutPlanConfigured = configured)
        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<CustomWorkoutItem>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    CustomWorkoutItem(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        sets = obj.optInt("sets", 3),
                        repsPerSet = obj.optInt("repsPerSet", 15),
                        isCompletedToday = false
                    )
                )
            }
            state.copy(workoutPlan = list, isWorkoutPlanConfigured = configured)
        } catch (_: Exception) {
            state
        }
    }

    private fun restoreMatrix(state: RuhRagaUiState, yearMonth: YearMonth): RuhRagaUiState {
        val loadedMap = loadMatrixCellsForMonth(yearMonth).associateBy { it.day }
        if (loadedMap.isEmpty()) return state
        val merged = state.matrixDays.map { cell -> loadedMap[cell.day] ?: cell }
        return state.copy(matrixDays = merged)
    }

    private fun loadPreviousMonthsCells(currentMonth: YearMonth): List<MatrixDayCell> {
        return prefs.all.keys
            .asSequence()
            .filter { it.startsWith("matrix_") }
            .mapNotNull { key ->
                runCatching { YearMonth.parse(key.removePrefix("matrix_")) }.getOrNull()
            }
            .filter { it != currentMonth }
            .sorted()
            .flatMap { ym -> loadMatrixCellsForMonth(ym).asSequence() }
            .toList()
    }

    private fun loadPreviousMonthTailCells(today: LocalDate): List<MatrixDayCell> {
        val neededFromPrevMonth = 7 - today.dayOfMonth
        if (neededFromPrevMonth <= 0) return emptyList()
        val prevMonth = YearMonth.from(today).minusMonths(1)
        val startDayPrev = prevMonth.lengthOfMonth() - neededFromPrevMonth + 1
        return loadMatrixCellsForMonth(prevMonth).filter { it.day >= startDayPrev }
    }

    private fun loadMatrixCellsForMonth(yearMonth: YearMonth): List<MatrixDayCell> {
        val raw = prefs.getString("matrix_$yearMonth", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val status = runCatching {
                    DayMatrixStatus.valueOf(obj.getString("status"))
                }.getOrDefault(DayMatrixStatus.REST)
                MatrixDayCell(
                    day = obj.getInt("day"),
                    status = status,
                    ruhPercent = obj.optInt("ruhPercent", 0),
                    ragaPercent = obj.optInt("ragaPercent", 0),
                    completionPercent = obj.optInt("completionPercent", 0),
                    summary = obj.optString("summary", "Belum ada aktivitas tercatat")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun restoreDailyLog(state: RuhRagaUiState, date: LocalDate): RuhRagaUiState {
        val raw = prefs.getString("daily_log_$date", null) ?: return state
        return try {
            val obj = JSONObject(raw)

            val prayerMap = mutableMapOf<String, Triple<Boolean, Boolean, String?>>()
            val prayersArr = obj.optJSONArray("prayers")
            if (prayersArr != null) {
                for (i in 0 until prayersArr.length()) {
                    val pObj = prayersArr.getJSONObject(i)
                    val completedAtRaw = pObj.optString("completedAt", "")
                    prayerMap[pObj.getString("id")] = Triple(
                        pObj.optBoolean("isCompleted", false),
                        pObj.optBoolean("isJamaah", false),
                        completedAtRaw.ifBlank { null }
                    )
                }
            }
            val restoredPrayers: List<PrayerItem> = state.prayers.map { p ->
                val saved = prayerMap[p.id]
                if (saved != null) {
                    p.copy(
                        isCompleted = saved.first,
                        isJamaah = saved.second,
                        completedAt = saved.third
                    )
                } else p
            }

            val sunnahMap = mutableMapOf<String, Boolean>()
            val sunnahArr = obj.optJSONArray("sunnah")
            if (sunnahArr != null) {
                for (i in 0 until sunnahArr.length()) {
                    val sObj = sunnahArr.getJSONObject(i)
                    sunnahMap[sObj.getString("id")] = sObj.optBoolean("isCompleted", false)
                }
            }
            val restoredSunnah: List<SunnahItem> = state.sunnahItems.map { s ->
                val saved = sunnahMap[s.id]
                if (saved != null) s.copy(isCompleted = saved) else s
            }

            val tilawahObj = obj.optJSONObject("tilawah")
            val restoredTilawah: TilawahState = if (tilawahObj != null) {
                val dailyPage = tilawahObj.optInt("currentPage", 0)
                state.tilawah.copy(
                    isCompletedToday = tilawahObj.optBoolean("isCompletedToday", false),
                    progressPercent = tilawahObj.optInt("progressPercent", 0),
                    currentPage = if (dailyPage > 0) dailyPage else state.tilawah.currentPage,
                    surahTitle = tilawahObj.optString("surahTitle", "").ifBlank { state.tilawah.surahTitle },
                    juzLabel = tilawahObj.optString("juzLabel", "").ifBlank { state.tilawah.juzLabel },
                    ayatRange = tilawahObj.optString("ayatRange", "").ifBlank { state.tilawah.ayatRange }
                )
            } else state.tilawah

            val tasbihObj = obj.optJSONObject("tasbih")
            val restoredTasbih: TasbihState = if (tasbihObj != null) {
                state.tasbih.copy(
                    subhanallah = tasbihObj.optInt("subhanallah", 0),
                    alhamdulillah = tasbihObj.optInt("alhamdulillah", 0),
                    allahuAkbar = tasbihObj.optInt("allahuAkbar", 0)
                )
            } else state.tasbih

            val exercise = runCatching {
                ExerciseCategory.valueOf(obj.optString("selectedExercise", state.selectedExercise.name))
            }.getOrDefault(state.selectedExercise)

            val cardioMode = runCatching {
                CardioMode.valueOf(obj.optString("cardioMode", state.cardioMode.name))
            }.getOrDefault(state.cardioMode)

            val restoredSets = mutableListOf<WorkoutSetItem>()
            val setsArr = obj.optJSONArray("completedSets")
            if (setsArr != null) {
                for (i in 0 until setsArr.length()) {
                    val setObj = setsArr.getJSONObject(i)
                    restoredSets.add(
                        WorkoutSetItem(
                            setNumber = setObj.getInt("setNumber"),
                            reps = setObj.getInt("reps"),
                            restFormatted = setObj.getString("restFormatted"),
                            isDone = setObj.optBoolean("isDone", true)
                        )
                    )
                }
            }

            val dailyPlanMap = mutableMapOf<String, Triple<Int, Int, Boolean>>()
            val extraDailyItems = mutableListOf<CustomWorkoutItem>()
            val planArr = obj.optJSONArray("workoutPlanDaily")
            if (planArr != null) {
                for (i in 0 until planArr.length()) {
                    val itemObj = planArr.getJSONObject(i)
                    val id = itemObj.getString("id")
                    val sets = itemObj.optInt("sets", 3)
                    val reps = itemObj.optInt("repsPerSet", 15)
                    val done = itemObj.optBoolean("isCompletedToday", false)
                    val isMaster = itemObj.optBoolean("isMaster", true)
                    if (isMaster) {
                        dailyPlanMap[id] = Triple(sets, reps, done)
                    } else {
                        extraDailyItems.add(
                            CustomWorkoutItem(
                                id = id,
                                name = itemObj.optString("name", "Latihan Tambahan"),
                                sets = sets,
                                repsPerSet = reps,
                                isCompletedToday = done,
                                isMaster = false
                            )
                        )
                    }
                }
            }
            val restoredMaster = state.workoutPlan.map { item ->
                val daily = dailyPlanMap[item.id]
                if (daily != null) {
                    item.copy(
                        sets = daily.first,
                        repsPerSet = daily.second,
                        isCompletedToday = daily.third
                    )
                } else item
            }
            val restoredPlan = restoredMaster + extraDailyItems.filter { extra ->
                restoredMaster.none { it.id == extra.id }
            }

            state.copy(
                prayers = restoredPrayers,
                sunnahItems = restoredSunnah,
                tilawah = restoredTilawah,
                tasbih = restoredTasbih,
                workoutPlan = restoredPlan,
                selectedExercise = exercise,
                totalSessionTargetReps = exercise.targetReps,
                activeTimerMovement = exercise.label,
                currentExerciseReps = obj.optInt("currentExerciseReps", 0),
                totalSessionReps = obj.optInt("totalSessionReps", 0),
                currentSetNumber = obj.optInt("currentSetNumber", 1),
                activeTimerReps = obj.optInt("activeTimerReps", 0),
                completedSets = restoredSets,
                cardioMode = cardioMode,
                cardioDistanceKm = obj.optDouble("cardioDistanceKm", 0.0).toFloat(),
                cardioDurationMin = obj.optInt("cardioDurationMin", 0),
                cardioCalories = obj.optInt("cardioCalories", 0)
            )
        } catch (_: Exception) {
            state
        }
    }
}
