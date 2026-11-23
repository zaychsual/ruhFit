package com.ruhraga.tracker.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ruhraga.tracker.R
import com.ruhraga.tracker.data.MushafDatabaseHelper
import com.ruhraga.tracker.tasmi.ArabicNormalizer
import com.ruhraga.tracker.tasmi.AudioCaptureController
import com.ruhraga.tracker.tasmi.TasmiAlignmentEngine
import com.ruhraga.tracker.tasmi.TasmiIntroType
import com.ruhraga.tracker.tasmi.WhisperQuranEngine
import com.ruhraga.tracker.ui.state.JuzInfo
import com.ruhraga.tracker.ui.state.MushafLineItem
import com.ruhraga.tracker.ui.state.MushafMode
import com.ruhraga.tracker.ui.state.MushafPageData
import com.ruhraga.tracker.ui.state.MushafWord
import com.ruhraga.tracker.ui.state.SurahInfo
import com.ruhraga.tracker.ui.state.TasmiHideStyle
import com.ruhraga.tracker.ui.state.TasmiSessionSummary
import com.ruhraga.tracker.ui.state.TasmiWordState
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val UthmanicFontFamily = FontFamily(Font(R.font.uthmanic_hafs))
private const val BASMALAH_UTHMANI = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"

private enum class AiMicStatus {
    IDLE,
    PREPARING_MODEL,
    LISTENING,
    PERMISSION_DENIED,
    ERROR
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class
)
@Composable
fun MushafScreen(
    initialMode: MushafMode,
    initialPage: Int,
    bookmarkedPage: Int?,
    isTilawahCompletedToday: Boolean,
    isDarkTheme: Boolean,
    onBack: () -> Unit,
    onPageChanged: (pageNumber: Int, surahName: String, juzNumber: Int) -> Unit,
    onToggleBookmark: (pageNumber: Int) -> Unit,
    onMarkTilawahComplete: (pageNumber: Int, surahName: String, juzNumber: Int) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val mushafDb = remember { MushafDatabaseHelper(context.applicationContext) }
    val whisperEngine = remember { WhisperQuranEngine(context.applicationContext) }
    val audioController = remember { AudioCaptureController() }

    DisposableEffect(mushafDb, whisperEngine, audioController) {
        onDispose {
            audioController.stop()
            whisperEngine.release()
            mushafDb.close()
        }
    }

    var isDbReady by remember { mutableStateOf(false) }
    var surahs by remember { mutableStateOf<List<SurahInfo>>(emptyList()) }
    var juzList by remember { mutableStateOf<List<JuzInfo>>(emptyList()) }
    val loadedPages = remember { mutableStateMapOf<Int, MushafPageData>() }

    var activeMode by remember { mutableStateOf(initialMode) }
    var hideStyle by remember { mutableStateOf(TasmiHideStyle.HIDE_ALL) }
    var showNavigatorSheet by remember { mutableStateOf(false) }
    var summaryDialogData by remember { mutableStateOf<TasmiSessionSummary?>(null) }

    var aiMicStatus by remember { mutableStateOf(AiMicStatus.IDLE) }
    var isVoiceDetected by remember { mutableStateOf(false) }
    var liveMicLevel by remember { mutableFloatStateOf(0f) }
    var aiHintMessage by remember { mutableStateOf<String?>(null) }
    var activeCursorWordId by remember { mutableStateOf<Int?>(null) }
    var selectedSurahId by remember { mutableStateOf<Int?>(null) }
    var pendingSurahJump by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val tasmiWordStates = remember { mutableStateMapOf<Int, TasmiWordState>() }
    val alignmentEngines = remember { mutableMapOf<Int, TasmiAlignmentEngine>() }

    val pagerState = rememberPagerState(
        initialPage = (initialPage - 1).coerceIn(0, MushafDatabaseHelper.TOTAL_PAGES - 1),
        pageCount = { MushafDatabaseHelper.TOTAL_PAGES }
    )
    val currentPageNumber = pagerState.currentPage + 1
    val currentPageData = loadedPages[currentPageNumber]
    val latestPageNumber by rememberUpdatedState(currentPageNumber)

    fun getAlignmentEngine(pageNum: Int): TasmiAlignmentEngine? {
        val pageData = loadedPages[pageNum] ?: return null
        return alignmentEngines.getOrPut(pageNum) {
            TasmiAlignmentEngine(pageData.allWords)
        }
    }

    fun activateSurahOnPage(pageNum: Int, surahId: Int) {
        val pageData = loadedPages[pageNum] ?: return
        selectedSurahId = surahId
        val engine = getAlignmentEngine(pageNum)
        if (engine != null && engine.jumpToSurahStart(surahId)) {
            activeCursorWordId = engine.currentTargetWordId()
        }
        aiHintMessage = null
        val targetSurah = surahs.firstOrNull { it.id == surahId } ?: pageData.primarySurah
        onPageChanged(pageNum, targetSurah.nameSimple, pageData.juzNumber)
    }

    fun stopAiMic() {
        audioController.stop()
        isVoiceDetected = false
        liveMicLevel = 0f
        if (aiMicStatus == AiMicStatus.LISTENING || aiMicStatus == AiMicStatus.PREPARING_MODEL) {
            aiMicStatus = AiMicStatus.IDLE
        }
    }

    fun startAiMic() {
        if (aiMicStatus == AiMicStatus.PREPARING_MODEL || aiMicStatus == AiMicStatus.LISTENING) {
            return
        }
        aiMicStatus = AiMicStatus.PREPARING_MODEL
        aiHintMessage = "Menyiapkan AI Qur'an on-device..."

        scope.launch {
            try {
                whisperEngine.ensureInitialized()
                val vad = whisperEngine.createVad()
                val currentEngine = getAlignmentEngine(latestPageNumber)
                activeCursorWordId = currentEngine?.currentTargetWordId()
                aiHintMessage = null
                aiMicStatus = AiMicStatus.LISTENING

                audioController.start(
                    context = context,
                    scope = scope,
                    vad = vad,
                    canAcceptPartial = { !whisperEngine.isInferenceBusy },
                    onVadState = { speaking, level ->
                        scope.launch(Dispatchers.Main) {
                            isVoiceDetected = speaking
                            liveMicLevel = level
                        }
                    },
                    onSpeechSegment = { samples, isFinal ->
                        val transcript = whisperEngine.transcribe(samples)
                        if (transcript.isBlank()) return@start

                        withContext(Dispatchers.Main) {
                            val pageNum = latestPageNumber
                            val pageData = loadedPages[pageNum] ?: return@withContext
                            val engine = getAlignmentEngine(pageNum) ?: return@withContext
                            val result = engine.processTranscript(transcript, isFinal)

                            result.newlyRevealedWordIds.forEach { id ->
                                tasmiWordStates[id] = TasmiWordState.REVEALED
                            }
                            result.newlyMissedWordIds.forEach { id ->
                                if (tasmiWordStates[id] != TasmiWordState.REVEALED) {
                                    tasmiWordStates[id] = TasmiWordState.MISTAKE
                                }
                            }
                            val targetWordAfter = engine.currentTargetWord()
                            activeCursorWordId = targetWordAfter?.id
                            if (targetWordAfter != null &&
                                selectedSurahId != null &&
                                targetWordAfter.surahId != selectedSurahId
                            ) {
                                selectedSurahId = targetWordAfter.surahId
                            }

                            if (result.newlyMissedWordIds.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                aiHintMessage = "Ada kata terlewat — cek tanda merah"
                            } else if (result.mismatchDetected) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                aiHintMessage = "Belum cocok — ulangi atau intip kata"
                            } else if (result.matchedCount == 0 && result.introRecited != null) {
                                aiHintMessage = when (result.introRecited) {
                                    TasmiIntroType.TAAWUDZ -> "Ta'awudz terdeteksi • Silakan lanjut"
                                    TasmiIntroType.BASMALAH -> "Basmalah terdeteksi • Lanjut Ayat 1"
                                }
                            } else if (result.matchedCount > 0) {
                                aiHintMessage = null
                            }

                            if (result.pageCompleted &&
                                pageNum == latestPageNumber &&
                                pageData.pageNumber < MushafDatabaseHelper.TOTAL_PAGES
                            ) {
                                delay(700L)
                                if (aiMicStatus == AiMicStatus.LISTENING &&
                                    latestPageNumber == pageNum
                                ) {
                                    pagerState.animateScrollToPage(pageNum)
                                }
                            }
                        }
                    },
                    onError = { err ->
                        scope.launch(Dispatchers.Main) {
                            isVoiceDetected = false
                            liveMicLevel = 0f
                            aiMicStatus = AiMicStatus.ERROR
                            aiHintMessage = err.message ?: "Gagal merekam audio"
                        }
                    }
                )
            } catch (t: Throwable) {
                aiMicStatus = AiMicStatus.ERROR
                aiHintMessage = t.message ?: "Gagal memuat model AI Tasmi'"
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startAiMic()
        } else {
            aiMicStatus = AiMicStatus.PERMISSION_DENIED
            aiHintMessage = "Izin mikrofon diperlukan untuk AI Tasmi'"
        }
    }

    fun toggleAiMic() {
        if (aiMicStatus == AiMicStatus.LISTENING || aiMicStatus == AiMicStatus.PREPARING_MODEL) {
            stopAiMic()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startAiMic()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(activeMode) {
        if (activeMode != MushafMode.TASMI) {
            stopAiMic()
        }
    }

    LaunchedEffect(currentPageNumber, currentPageData, pendingSurahJump) {
        val data = currentPageData ?: return@LaunchedEffect
        val pending = pendingSurahJump
        if (pending != null && pending.second == currentPageNumber) {
            activateSurahOnPage(currentPageNumber, pending.first)
            pendingSurahJump = null
            return@LaunchedEffect
        }
        if (selectedSurahId != null && data.allWords.none { it.surahId == selectedSurahId }) {
            selectedSurahId = null
        }
        val engine = getAlignmentEngine(currentPageNumber)
        activeCursorWordId = engine?.currentTargetWordId()
    }

    LaunchedEffect(currentPageNumber) {
        if (aiMicStatus == AiMicStatus.LISTENING) {
            aiHintMessage = null
        }
    }

    LaunchedEffect(Unit) {
        mushafDb.ensureReady()
        surahs = mushafDb.getAllSurahs()
        juzList = mushafDb.getAllJuz()
        val firstData = mushafDb.getPage(initialPage)
        loadedPages[initialPage] = firstData
        isDbReady = true
    }

    LaunchedEffect(pagerState.currentPage, isDbReady) {
        if (!isDbReady) return@LaunchedEffect
        val center = pagerState.currentPage + 1
        listOf(center, center - 1, center + 1)
            .filter { it in 1..MushafDatabaseHelper.TOTAL_PAGES }
            .forEach { targetPage ->
                if (!loadedPages.containsKey(targetPage)) {
                    loadedPages[targetPage] = mushafDb.getPage(targetPage)
                }
            }
    }

    LaunchedEffect(isDbReady) {
        if (!isDbReady) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledIdx ->
                val pageNum = settledIdx + 1
                val pageData = loadedPages[pageNum] ?: mushafDb.getPage(pageNum).also {
                    loadedPages[pageNum] = it
                }
                val pending = pendingSurahJump
                val activeSurah = if (pending != null && pending.second == pageNum) {
                    surahs.firstOrNull { it.id == pending.first } ?: pageData.primarySurah
                } else {
                    selectedSurahId
                        ?.takeIf { sid -> pageData.allWords.any { it.surahId == sid } }
                        ?.let { sid -> surahs.firstOrNull { it.id == sid } }
                        ?: pageData.primarySurah
                }
                onPageChanged(pageNum, activeSurah.nameSimple, pageData.juzNumber)
            }
    }

    val displayedSurah = remember(currentPageData, selectedSurahId, surahs) {
        val data = currentPageData ?: return@remember null
        selectedSurahId
            ?.takeIf { sid -> data.allWords.any { it.surahId == sid } }
            ?.let { sid -> surahs.firstOrNull { it.id == sid } }
            ?: data.primarySurah
    }

    val pageSurface = if (isDarkTheme) Color(0xFF10192D) else Color(0xFFFBF7EE)
    val pageBorder = if (isDarkTheme) Color(0xFF2B3A55) else Color(0xFFC8B58A)
    val arabicInk = if (isDarkTheme) Color(0xFFEFEAD8) else Color(0xFF1C1B18)
    val mutedInk = if (isDarkTheme) Color(0xFF9FB0CC) else Color(0xFF6B5E48)

    if (showNavigatorSheet && isDbReady) {
        MushafNavigatorSheet(
            surahs = surahs,
            juzList = juzList,
            currentPage = currentPageNumber,
            bookmarkedPage = bookmarkedPage,
            onDismiss = { showNavigatorSheet = false },
            onSelectSurah = { surah ->
                showNavigatorSheet = false
                if (currentPageNumber == surah.startPage && loadedPages[surah.startPage] != null) {
                    activateSurahOnPage(surah.startPage, surah.id)
                } else {
                    selectedSurahId = surah.id
                    pendingSurahJump = surah.id to surah.startPage
                    scope.launch {
                        pagerState.scrollToPage((surah.startPage - 1).coerceIn(0, 603))
                    }
                }
            },
            onSelectPage = { targetPage ->
                showNavigatorSheet = false
                selectedSurahId = null
                pendingSurahJump = null
                scope.launch {
                    pagerState.scrollToPage((targetPage - 1).coerceIn(0, 603))
                }
            }
        )
    }

    summaryDialogData?.let { summary ->
        TasmiSessionSummaryDialog(
            summary = summary,
            onDismiss = { summaryDialogData = null },
            onMarkDoneAndNext = {
                val pData = currentPageData
                if (pData != null) {
                    onMarkTilawahComplete(
                        pData.pageNumber,
                        pData.primarySurah.nameSimple,
                        pData.juzNumber
                    )
                }
                summaryDialogData = null
                if (currentPageNumber < MushafDatabaseHelper.TOTAL_PAGES) {
                    scope.launch { pagerState.animateScrollToPage(currentPageNumber) }
                }
            }
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                MushafTopChrome(
                    pageNumber = currentPageNumber,
                    pageData = currentPageData,
                    displayedSurah = displayedSurah,
                    isBookmarked = bookmarkedPage == currentPageNumber,
                    activeMode = activeMode,
                    onBack = onBack,
                    onOpenNavigator = { showNavigatorSheet = true },
                    onToggleBookmark = { onToggleBookmark(currentPageNumber) },
                    onSelectMode = { activeMode = it }
                )
            },
            bottomBar = {
                MushafBottomDeck(
                    activeMode = activeMode,
                    pageNumber = currentPageNumber,
                    pageData = currentPageData,
                    activeSurahId = displayedSurah?.id,
                    bookmarkedPage = bookmarkedPage,
                    isTilawahCompletedToday = isTilawahCompletedToday,
                    hideStyle = hideStyle,
                    tasmiWordStates = tasmiWordStates,
                    aiMicStatus = aiMicStatus,
                    isVoiceDetected = isVoiceDetected,
                    liveMicLevel = liveMicLevel,
                    aiHintMessage = aiHintMessage,
                    onSelectHideStyle = { hideStyle = it },
                    onJumpBookmark = { target ->
                        scope.launch { pagerState.animateScrollToPage((target - 1).coerceIn(0, 603)) }
                    },
                    onMarkComplete = {
                        currentPageData?.let { pData ->
                            onMarkTilawahComplete(
                                pData.pageNumber,
                                (displayedSurah ?: pData.primarySurah).nameSimple,
                                pData.juzNumber
                            )
                        }
                    },
                    onRevealNextWord = {
                        val page = currentPageData ?: return@MushafBottomDeck
                        val engine = getAlignmentEngine(page.pageNumber)
                        val startIdx = engine?.cursorIndex ?: 0
                        val nonEndWords = page.allWords.filter { !it.isAyahEnd }
                        val nextHidden = nonEndWords
                            .drop(startIdx)
                            .firstOrNull { isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }
                            ?: nonEndWords.firstOrNull { isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }
                        if (nextHidden != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tasmiWordStates[nextHidden.id] = TasmiWordState.REVEALED
                            engine?.jumpAfterWordId(nextHidden.id)
                            activeCursorWordId = engine?.currentTargetWordId()
                        }
                    },
                    onRevealNextAyah = {
                        val page = currentPageData ?: return@MushafBottomDeck
                        val engine = getAlignmentEngine(page.pageNumber)
                        val startIdx = engine?.cursorIndex ?: 0
                        val nonEndWords = page.allWords.filter { !it.isAyahEnd }
                        val firstHidden = nonEndWords
                            .drop(startIdx)
                            .firstOrNull { isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }
                            ?: nonEndWords.firstOrNull { isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }
                        if (firstHidden != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val ayahWords = nonEndWords.filter {
                                it.surahId == firstHidden.surahId &&
                                    it.ayahNumber == firstHidden.ayahNumber
                            }
                            ayahWords.forEach { word ->
                                if (tasmiWordStates[word.id] != TasmiWordState.MISTAKE) {
                                    tasmiWordStates[word.id] = TasmiWordState.REVEALED
                                }
                            }
                            ayahWords.lastOrNull()?.let { lastW ->
                                engine?.jumpAfterWordId(lastW.id)
                                activeCursorWordId = engine?.currentTargetWordId()
                            }
                        }
                    },
                    onResetPageTasmi = {
                        val page = currentPageData ?: return@MushafBottomDeck
                        val engine = getAlignmentEngine(page.pageNumber)
                        val activeSid = selectedSurahId?.takeIf { sid ->
                            page.allWords.any { it.surahId == sid }
                        }
                        val hasMultiSurah = page.allWords
                            .asSequence()
                            .filter { !it.isAyahEnd }
                            .map { it.surahId }
                            .distinct()
                            .count() > 1
                        if (activeSid != null && hasMultiSurah) {
                            page.allWords.filter { it.surahId == activeSid }.forEach {
                                tasmiWordStates.remove(it.id)
                            }
                            engine?.jumpToSurahStart(activeSid)
                        } else {
                            page.allWords.forEach { tasmiWordStates.remove(it.id) }
                            engine?.reset()
                        }
                        activeCursorWordId = engine?.currentTargetWordId()
                        aiHintMessage = null
                    },
                    onFinishTasmi = {
                        stopAiMic()
                        val page = currentPageData ?: return@MushafBottomDeck
                        val activeSid = selectedSurahId?.takeIf { sid ->
                            page.allWords.any { it.surahId == sid }
                        }
                        val hasMultiSurah = page.allWords
                            .asSequence()
                            .filter { !it.isAyahEnd }
                            .map { it.surahId }
                            .distinct()
                            .count() > 1
                        val nonEnd = if (activeSid != null && hasMultiSurah) {
                            page.allWords.filter { !it.isAyahEnd && it.surahId == activeSid }
                        } else {
                            page.allWords.filter { !it.isAyahEnd }
                        }
                        val mistakes = nonEnd.filter { tasmiWordStates[it.id] == TasmiWordState.MISTAKE }
                        val peeked = nonEnd.count { tasmiWordStates[it.id] == TasmiWordState.PEEKED }
                        val revealed = nonEnd.count { w ->
                            val st = tasmiWordStates[w.id]
                            st == TasmiWordState.REVEALED ||
                                (st == null && hideStyle == TasmiHideStyle.FIRST_WORD && w.wordPosition == 1)
                        }
                        summaryDialogData = TasmiSessionSummary(
                            pageNumber = page.pageNumber,
                            surahName = (displayedSurah ?: page.primarySurah).nameSimple,
                            totalWords = nonEnd.size,
                            revealedWords = revealed,
                            peekedWords = peeked,
                            mistakeWords = mistakes
                        )
                    },
                    onToggleAiMic = { toggleAiMic() }
                )
            }
        ) { innerPadding ->
            if (!isDbReady) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Menyiapkan Mushaf Utsmani 604 Halaman...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        pageSpacing = 10.dp
                    ) { pageIndex ->
                        val pageNum = pageIndex + 1
                        val pageData = loadedPages[pageNum]
                        if (pageData == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(pageSurface)
                                    .border(1.5.dp, pageBorder, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            MushafPageCard(
                                pageData = pageData,
                                mode = activeMode,
                                hideStyle = hideStyle,
                                tasmiWordStates = tasmiWordStates,
                                activeSurah = displayedSurah.takeIf { pageNum == currentPageNumber }
                                    ?: pageData.primarySurah,
                                cursorWordId = if (activeMode == MushafMode.TASMI) activeCursorWordId else null,
                                pageSurface = pageSurface,
                                pageBorder = pageBorder,
                                arabicInk = arabicInk,
                                mutedInk = mutedInk,
                                onSelectSurahOnPage = { surah ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activateSurahOnPage(pageData.pageNumber, surah.id)
                                },
                                onWordTap = { word ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedSurahId = word.surahId
                                    val current = tasmiWordStates[word.id]
                                    if (current == null || current == TasmiWordState.HIDDEN) {
                                        tasmiWordStates[word.id] = TasmiWordState.PEEKED
                                        val engine = getAlignmentEngine(pageData.pageNumber)
                                        engine?.jumpAfterWordId(word.id)
                                        activeCursorWordId = engine?.currentTargetWordId()
                                    } else if (current == TasmiWordState.PEEKED) {
                                        tasmiWordStates[word.id] = TasmiWordState.REVEALED
                                        val engine = getAlignmentEngine(pageData.pageNumber)
                                        engine?.jumpAfterWordId(word.id)
                                        activeCursorWordId = engine?.currentTargetWordId()
                                    } else if (current == TasmiWordState.MISTAKE) {
                                        tasmiWordStates[word.id] = TasmiWordState.PEEKED
                                    } else {
                                        tasmiWordStates.remove(word.id)
                                    }
                                },
                                onWordLongPress = { word ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (tasmiWordStates[word.id] == TasmiWordState.MISTAKE) {
                                        tasmiWordStates.remove(word.id)
                                    } else {
                                        tasmiWordStates[word.id] = TasmiWordState.MISTAKE
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isWordCurrentlyHidden(
    word: MushafWord,
    hideStyle: TasmiHideStyle,
    states: Map<Int, TasmiWordState>
): Boolean {
    if (word.isAyahEnd) return false
    val st = states[word.id]
    if (st != null) return st == TasmiWordState.HIDDEN
    return !(hideStyle == TasmiHideStyle.FIRST_WORD && word.wordPosition == 1)
}

@Composable
private fun MushafTopChrome(
    pageNumber: Int,
    pageData: MushafPageData?,
    displayedSurah: SurahInfo?,
    isBookmarked: Boolean,
    activeMode: MushafMode,
    onBack: () -> Unit,
    onOpenNavigator: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSelectMode: (MushafMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(onClick = onOpenNavigator)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (pageData != null)
                        "${(displayedSurah ?: pageData.primarySurah).nameSimple} • Juz ${pageData.juzNumber} • Hal. $pageNumber"
                    else "Halaman $pageNumber / 604",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Pilih Surah atau Juz",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            IconButton(onClick = onToggleBookmark, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark
                    else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Bookmark Halaman",
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Slim segmented control: Qiroah vs Tasmi'
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MushafMode.entries.forEach { mode ->
                val selected = mode == activeMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (selected) {
                                if (mode == MushafMode.TASMI)
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            } else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (mode == MushafMode.QIROAH) "Mode Qiroah" else "Mode Tasmi'",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = when {
                            selected && mode == MushafMode.TASMI -> MaterialTheme.colorScheme.secondary
                            selected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MushafPageCard(
    pageData: MushafPageData,
    mode: MushafMode,
    hideStyle: TasmiHideStyle,
    tasmiWordStates: Map<Int, TasmiWordState>,
    activeSurah: SurahInfo,
    cursorWordId: Int?,
    pageSurface: Color,
    pageBorder: Color,
    arabicInk: Color,
    mutedInk: Color,
    onSelectSurahOnPage: (SurahInfo) -> Unit,
    onWordTap: (MushafWord) -> Unit,
    onWordLongPress: (MushafWord) -> Unit
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val isOpeningSpread = pageData.pageNumber <= 2
    val hasMultipleSurahs = remember(pageData.pageNumber) {
        pageData.allWords.asSequence()
            .filter { !it.isAyahEnd }
            .map { it.surahId }
            .distinct()
            .count() > 1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(pageSurface)
            .border(1.5.dp, pageBorder, RoundedCornerShape(14.dp))
            .padding(2.dp)
            .border(0.75.dp, pageBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        // Page micro-header (RTL: primary surah on start/right, juz on end/left)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "سُورَةُ ${activeSurah.nameArabic}",
                style = TextStyle(
                    fontFamily = UthmanicFontFamily,
                    fontSize = 12.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = mutedInk,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "الجزء ${ArabicNormalizer.toArabicIndicDigits(pageData.juzNumber)}",
                style = TextStyle(
                    fontFamily = UthmanicFontFamily,
                    fontSize = 12.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = mutedInk,
                maxLines = 1,
                softWrap = false
            )
        }

        HorizontalDivider(color = pageBorder.copy(alpha = 0.45f), thickness = 0.75.dp)

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            val lineCount = pageData.lines.size.coerceAtLeast(1)
            val effectiveHeightDp = if (isOpeningSpread) maxHeight * 0.76f else maxHeight
            val slotHeightDp = effectiveHeightDp / lineCount
            val innerFrameWidthDp = if (isOpeningSpread) (maxWidth - 20.dp).coerceAtLeast(120.dp) else maxWidth
            val canvasWidthPx = with(density) { innerFrameWidthDp.toPx() }

            val maxHeightFontSp = (slotHeightDp.value * (if (isOpeningSpread) 0.44f else 0.56f))
                .coerceIn(13.5f, if (isOpeningSpread) 25f else 21.5f)

            val (uniformPageSp, fitMap) = remember(
                pageData.pageNumber,
                canvasWidthPx,
                maxHeightFontSp,
                mode
            ) {
                val testSp = maxHeightFontSp
                val measureStyle = TextStyle(
                    fontFamily = UthmanicFontFamily,
                    fontSize = testSp.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
                val perWordPadPx = if (mode == MushafMode.TASMI) {
                    with(density) { 4.dp.toPx() }
                } else {
                    with(density) { 1.dp.toPx() }
                }
                val minGapPx = with(density) { 2.dp.toPx() }
                val rosetteW = with(density) { (testSp * 1.12f).dp.toPx() }
                val rosettePadPx = with(density) { 2.dp.toPx() }

                val computedFit = HashMap<Int, Float>(lineCount)
                for (lineItem in pageData.lines) {
                    if (lineItem is MushafLineItem.TextLine && lineItem.words.isNotEmpty()) {
                        var scalableWidthPx = 0f
                        var constantExtrasPx = minGapPx * (lineItem.words.size - 1).coerceAtLeast(0)
                        for (w in lineItem.words) {
                            if (w.isAyahEnd) {
                                scalableWidthPx += rosetteW
                                constantExtrasPx += rosettePadPx
                            } else {
                                val measured = textMeasurer.measure(
                                    text = w.textUthmani,
                                    style = measureStyle,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                scalableWidthPx += measured.size.width.toFloat()
                                constantExtrasPx += perWordPadPx
                            }
                        }
                        val availablePx = (canvasWidthPx * 0.98f - constantExtrasPx).coerceAtLeast(1f)
                        val fitSp = if (scalableWidthPx > availablePx && scalableWidthPx > 0f) {
                            testSp * (availablePx / scalableWidthPx)
                        } else {
                            testSp
                        }
                        computedFit[lineItem.lineNumber] = fitSp
                    }
                }
                val sortedFits = computedFit.values.sorted()
                val uniform = if (sortedFits.isEmpty()) {
                    maxHeightFontSp
                } else {
                    sortedFits[(sortedFits.size * 0.15f).toInt().coerceIn(0, sortedFits.lastIndex)]
                        .coerceIn(12.5f, maxHeightFontSp)
                }
                uniform to computedFit
            }

            val innerModifier = if (isOpeningSpread) {
                Modifier
                    .fillMaxWidth()
                    .height(effectiveHeightDp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, pageBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            } else {
                Modifier.fillMaxSize()
            }

            Column(modifier = innerModifier) {
                pageData.lines.forEach { line ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        when (line) {
                            is MushafLineItem.SurahHeaderLine -> {
                                SurahOrnamentBanner(
                                    surah = line.surah,
                                    slotHeightDp = slotHeightDp.value,
                                    isActiveTasmiSurah = mode == MushafMode.TASMI &&
                                        hasMultipleSurahs &&
                                        line.surah.id == activeSurah.id,
                                    onClick = if (mode == MushafMode.TASMI) {
                                        { onSelectSurahOnPage(line.surah) }
                                    } else null,
                                    borderColor = pageBorder,
                                    inkColor = arabicInk,
                                    mutedInk = mutedInk
                                )
                            }
                            is MushafLineItem.BasmalahLine -> {
                                val basmalahSp = (uniformPageSp * 0.95f)
                                    .coerceAtMost(slotHeightDp.value * 0.56f)
                                    .coerceAtLeast(12f)
                                Text(
                                    text = BASMALAH_UTHMANI,
                                    style = TextStyle(
                                        fontFamily = UthmanicFontFamily,
                                        fontSize = basmalahSp.sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    color = arabicInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            is MushafLineItem.TextLine -> {
                                val lineFontSp = minOf(
                                    uniformPageSp,
                                    fitMap[line.lineNumber] ?: uniformPageSp
                                ).coerceAtLeast(11.5f)
                                val wordStyle = remember(lineFontSp) {
                                    TextStyle(
                                        fontFamily = UthmanicFontFamily,
                                        fontSize = lineFontSp.sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    )
                                }

                                MushafSingleLineRow(
                                    isCentered = line.isCentered,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    line.words.forEach { word ->
                                        if (word.isAyahEnd) {
                                            AyahEndRosette(
                                                ayahNumber = word.ayahNumber,
                                                lineFontSp = lineFontSp,
                                                borderColor = pageBorder,
                                                inkColor = MaterialTheme.colorScheme.primary
                                            )
                                        } else if (mode == MushafMode.QIROAH) {
                                            Text(
                                                text = word.textUthmani,
                                                style = wordStyle,
                                                color = arabicInk,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 0.5.dp)
                                            )
                                        } else {
                                            TasmiWordToken(
                                                word = word,
                                                wordStyle = wordStyle,
                                                hideStyle = hideStyle,
                                                explicitState = tasmiWordStates[word.id],
                                                isCursorTarget = word.id == cursorWordId,
                                                arabicInk = arabicInk,
                                                mutedInk = mutedInk,
                                                pageBorder = pageBorder,
                                                onClick = { onWordTap(word) },
                                                onLongClick = { onWordLongPress(word) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = pageBorder.copy(alpha = 0.45f), thickness = 0.75.dp)

        Text(
            text = ArabicNormalizer.toArabicIndicDigits(pageData.pageNumber),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = mutedInk,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
        )
    }
}

/**
 * Places Mushaf tokens strictly from RIGHT to LEFT on a single line.
 * When [isCentered] is false, justifies tokens evenly across the full line width.
 */
@Composable
private fun MushafSingleLineRow(
    isCentered: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val centeredGapPx = remember(density) { with(density) { 4.dp.toPx() } }

    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(
            minWidth = 0,
            maxWidth = Constraints.Infinity,
            minHeight = 0
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            placeables.sumOf { it.width }
        }
        val layoutHeight = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            placeables.maxOfOrNull { it.height } ?: 0
        }

        layout(layoutWidth, layoutHeight) {
            if (placeables.isEmpty()) return@layout
            val totalW = placeables.sumOf { it.width }

            if (isCentered) {
                val groupW = totalW + centeredGapPx * (placeables.size - 1).coerceAtLeast(0)
                var cursorX = ((layoutWidth + groupW) / 2f).coerceAtMost(layoutWidth.toFloat())
                for (p in placeables) {
                    cursorX -= p.width
                    val y = ((layoutHeight - p.height) / 2).coerceAtLeast(0)
                    p.place(cursorX.roundToInt(), y)
                    cursorX -= centeredGapPx
                }
            } else {
                if (placeables.size == 1) {
                    val p = placeables[0]
                    val y = ((layoutHeight - p.height) / 2).coerceAtLeast(0)
                    p.place((layoutWidth - p.width).coerceAtLeast(0), y)
                } else {
                    val gapPx = ((layoutWidth - totalW).toFloat() / (placeables.size - 1))
                        .coerceAtLeast(0f)
                    var cursorX = layoutWidth.toFloat()
                    for (p in placeables) {
                        cursorX -= p.width
                        val y = ((layoutHeight - p.height) / 2).coerceAtLeast(0)
                        p.place(cursorX.roundToInt(), y)
                        cursorX -= gapPx
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahOrnamentBanner(
    surah: SurahInfo,
    slotHeightDp: Float,
    isActiveTasmiSurah: Boolean,
    onClick: (() -> Unit)?,
    borderColor: Color,
    inkColor: Color,
    mutedInk: Color
) {
    val arabicFontSp = (slotHeightDp * 0.44f).coerceIn(12f, 18f)
    val bannerBorderColor = if (isActiveTasmiSurah) MaterialTheme.colorScheme.primary else borderColor
    val bannerBorderWidth = if (isActiveTasmiSurah) 1.5.dp else 1.dp
    val bannerBg = if (isActiveTasmiSurah) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bannerBg)
            .border(bannerBorderWidth, bannerBorderColor, RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "سُورَةُ ${surah.nameArabic}",
            style = TextStyle(
                fontFamily = UthmanicFontFamily,
                fontSize = arabicFontSp.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = inkColor,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = if (isActiveTasmiSurah) {
                "${surah.nameSimple} • Aktif"
            } else {
                "${surah.nameSimple} • ${surah.ayahCount} Ayat"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (isActiveTasmiSurah) FontWeight.Bold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = if (isActiveTasmiSurah) MaterialTheme.colorScheme.primary else mutedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AyahEndRosette(
    ayahNumber: Int,
    lineFontSp: Float,
    borderColor: Color,
    inkColor: Color
) {
    val diameterDp = (lineFontSp * 1.10f).coerceIn(15f, 25f).dp
    Box(
        modifier = Modifier
            .padding(horizontal = 1.dp)
            .size(diameterDp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.minDimension * 0.72f
            val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
            val stroke = Stroke(width = 1.dp.toPx())
            drawRoundRect(
                color = borderColor,
                topLeft = topLeft,
                size = Size(side, side),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
                style = stroke
            )
            rotate(degrees = 45f) {
                drawRoundRect(
                    color = borderColor,
                    topLeft = topLeft,
                    size = Size(side, side),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                    style = stroke
                )
            }
            drawCircle(
                color = inkColor.copy(alpha = 0.08f),
                radius = size.minDimension * 0.34f
            )
        }
        Text(
            text = ArabicNormalizer.toArabicIndicDigits(ayahNumber),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (lineFontSp * 0.43f).coerceIn(7.5f, 11f).sp,
                lineHeight = (lineFontSp * 0.46f).coerceIn(8f, 12f).sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = inkColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TasmiWordToken(
    word: MushafWord,
    wordStyle: TextStyle,
    hideStyle: TasmiHideStyle,
    explicitState: TasmiWordState?,
    isCursorTarget: Boolean,
    arabicInk: Color,
    mutedInk: Color,
    pageBorder: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val effectiveState = explicitState ?: if (
        hideStyle == TasmiHideStyle.FIRST_WORD && word.wordPosition == 1
    ) {
        TasmiWordState.REVEALED
    } else {
        TasmiWordState.HIDDEN
    }

    val bgColor = when (effectiveState) {
        TasmiWordState.HIDDEN -> if (isCursorTarget) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            mutedInk.copy(alpha = 0.13f)
        }
        TasmiWordState.REVEALED -> Color.Transparent
        TasmiWordState.PEEKED -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
        TasmiWordState.MISTAKE -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
    }

    val borderStrokeColor = when (effectiveState) {
        TasmiWordState.HIDDEN -> if (isCursorTarget) {
            MaterialTheme.colorScheme.primary
        } else {
            pageBorder.copy(alpha = 0.6f)
        }
        TasmiWordState.REVEALED -> Color.Transparent
        TasmiWordState.PEEKED -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        TasmiWordState.MISTAKE -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
    }
    val borderWidth = if (effectiveState == TasmiWordState.HIDDEN && isCursorTarget) 1.5.dp else 0.8.dp

    val textColor = when (effectiveState) {
        TasmiWordState.HIDDEN -> Color.Transparent
        TasmiWordState.REVEALED -> arabicInk
        TasmiWordState.PEEKED -> MaterialTheme.colorScheme.secondary
        TasmiWordState.MISTAKE -> MaterialTheme.colorScheme.error
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .then(
                if (borderStrokeColor != Color.Transparent) {
                    Modifier.border(borderWidth, borderStrokeColor, RoundedCornerShape(6.dp))
                } else {
                    Modifier
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 2.dp, vertical = 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = word.textUthmani,
            style = if (effectiveState == TasmiWordState.MISTAKE) {
                wordStyle.copy(textDecoration = TextDecoration.Underline)
            } else {
                wordStyle
            },
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
        if (effectiveState == TasmiWordState.HIDDEN) {
            Text(
                text = "••",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = mutedInk.copy(alpha = 0.45f),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun MushafBottomDeck(
    activeMode: MushafMode,
    pageNumber: Int,
    pageData: MushafPageData?,
    activeSurahId: Int?,
    bookmarkedPage: Int?,
    isTilawahCompletedToday: Boolean,
    hideStyle: TasmiHideStyle,
    tasmiWordStates: Map<Int, TasmiWordState>,
    aiMicStatus: AiMicStatus,
    isVoiceDetected: Boolean,
    liveMicLevel: Float,
    aiHintMessage: String?,
    onSelectHideStyle: (TasmiHideStyle) -> Unit,
    onJumpBookmark: (Int) -> Unit,
    onMarkComplete: () -> Unit,
    onRevealNextWord: () -> Unit,
    onRevealNextAyah: () -> Unit,
    onResetPageTasmi: () -> Unit,
    onFinishTasmi: () -> Unit,
    onToggleAiMic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (activeMode == MushafMode.QIROAH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Halaman $pageNumber / 604",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (bookmarkedPage != null && bookmarkedPage != pageNumber) {
                        Text(
                            text = "Ke Bookmark (Hal. $bookmarkedPage)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onJumpBookmark(bookmarkedPage) }
                                .padding(vertical = 2.dp)
                        )
                    }
                }

                Button(
                    onClick = onMarkComplete,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isTilawahCompletedToday)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isTilawahCompletedToday) "Selesai ✓" else "Tandai Selesai",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        } else {
            val allPageNonEnd = pageData?.allWords?.filter { !it.isAyahEnd }.orEmpty()
            val hasMultiSurah = allPageNonEnd.asSequence().map { it.surahId }.distinct().count() > 1
            val scopedNonEnd = if (hasMultiSurah && activeSurahId != null) {
                allPageNonEnd.filter { it.surahId == activeSurahId }
            } else {
                allPageNonEnd
            }
            val hasHidden = scopedNonEnd.any { isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }
            val mistakeCount = scopedNonEnd.count { tasmiWordStates[it.id] == TasmiWordState.MISTAKE }
            val revealedCount = scopedNonEnd.count { !isWordCurrentlyHidden(it, hideStyle, tasmiWordStates) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TasmiHideStyle.entries.forEach { style ->
                        val active = style == hideStyle
                        val shortLabel = if (style == TasmiHideStyle.HIDE_ALL) {
                            "Sembunyikan"
                        } else {
                            "Awal Ayat"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceContainer
                                )
                                .clickable { onSelectHideStyle(style) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = when {
                        aiHintMessage != null -> aiHintMessage
                        aiMicStatus == AiMicStatus.LISTENING && isVoiceDetected -> "Mendengarkan suara..."
                        aiMicStatus == AiMicStatus.LISTENING -> "AI siap • Silakan baca"
                        else -> "$revealedCount/${scopedNonEnd.size} • $mistakeCount ragu"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        aiMicStatus == AiMicStatus.ERROR || aiMicStatus == AiMicStatus.PERMISSION_DENIED ->
                            MaterialTheme.colorScheme.error
                        aiHintMessage != null && aiHintMessage.contains("terdeteksi") ->
                            MaterialTheme.colorScheme.primary
                        aiHintMessage != null -> MaterialTheme.colorScheme.secondary
                        aiMicStatus == AiMicStatus.LISTENING && isVoiceDetected ->
                            MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    textAlign = TextAlign.End
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRevealNextWord,
                    enabled = hasHidden,
                    modifier = Modifier.weight(1f).height(36.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+1 Kata",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onRevealNextAyah,
                    enabled = hasHidden,
                    modifier = Modifier.weight(1f).height(36.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        text = "+1 Ayat",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onResetPageTasmi,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Ulangi Halaman",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }

                val micBg = when (aiMicStatus) {
                    AiMicStatus.LISTENING -> if (isVoiceDetected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = (0.22f + liveMicLevel * 0.35f).coerceAtMost(0.55f))
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    }
                    AiMicStatus.PREPARING_MODEL -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                }
                IconButton(
                    onClick = onToggleAiMic,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(micBg)
                        .then(
                            if (aiMicStatus == AiMicStatus.LISTENING) {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(9.dp)
                                )
                            } else Modifier
                        )
                ) {
                    when (aiMicStatus) {
                        AiMicStatus.PREPARING_MODEL -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        AiMicStatus.LISTENING -> {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Hentikan AI Tasmi",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Mulai AI Tasmi",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onFinishTasmi,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Selesai", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TasmiSessionSummaryDialog(
    summary: TasmiSessionSummary,
    onDismiss: () -> Unit,
    onMarkDoneAndNext: () -> Unit
) {
    val cleanCount = (summary.totalWords - summary.mistakeWords.size - summary.peekedWords)
        .coerceAtLeast(0)
    val accuracy = if (summary.totalWords > 0) {
        ((cleanCount.toFloat() / summary.totalWords) * 100).toInt().coerceIn(0, 100)
    } else 100
    val mistakeAyatList = summary.mistakeWords
        .map { "${it.surahId}:${it.ayahNumber}" }
        .distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rekap Tasmi' • Hal. ${summary.pageNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Surah ${summary.surahName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Kelancaran estimasi: $accuracy% • Intip: ${summary.peekedWords} kata • Perlu muroja'ah: ${summary.mistakeWords.size} kata",
                    style = MaterialTheme.typography.bodySmall
                )
                if (mistakeAyatList.isNotEmpty()) {
                    Text(
                        text = "Ayat ditandai perlu diulang: ${mistakeAyatList.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = "MasyaAllah, tidak ada catatan kesalahan di halaman ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
        confirmButton = {
            Button(onClick = onMarkDoneAndNext) {
                Text("Simpan & Lanjut")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MushafNavigatorSheet(
    surahs: List<SurahInfo>,
    juzList: List<JuzInfo>,
    currentPage: Int,
    bookmarkedPage: Int?,
    onDismiss: () -> Unit,
    onSelectSurah: (SurahInfo) -> Unit,
    onSelectPage: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var pageInput by remember { mutableStateOf(currentPage.toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Navigasi Mushaf",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Surah (114)") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Juz (30)") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Halaman") }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        },
                        placeholder = { Text("Cari nama surah...") }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val filtered = remember(surahs, searchQuery) {
                        val q = searchQuery.trim().lowercase()
                        if (q.isEmpty()) surahs
                        else surahs.filter {
                            it.nameSimple.lowercase().contains(q) ||
                                it.nameTranslated.lowercase().contains(q) ||
                                it.id.toString() == q
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(filtered, key = { it.id }) { surah ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { onSelectSurah(surah) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${surah.id}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = surah.nameSimple,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${surah.nameTranslated} • ${surah.ayahCount} Ayat",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = surah.nameArabic,
                                        style = TextStyle(
                                            fontFamily = UthmanicFontFamily,
                                            fontSize = 18.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Hal. ${surah.startPage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(juzList, key = { it.juzNumber }) { juz ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { onSelectPage(juz.startPage) }
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "Juz ${juz.juzNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${juz.startSurahName} • Hal. ${juz.startPage}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = pageInput,
                            onValueChange = { value ->
                                if (value.all { it.isDigit() } && value.length <= 3) {
                                    pageInput = value
                                }
                            },
                            label = { Text("Nomor Halaman (1 - 604)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val parsedPage = pageInput.toIntOrNull()
                        Button(
                            onClick = {
                                if (parsedPage != null && parsedPage in 1..604) {
                                    onSelectPage(parsedPage)
                                }
                            },
                            enabled = parsedPage != null && parsedPage in 1..604,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buka Halaman")
                        }
                        if (bookmarkedPage != null) {
                            OutlinedButton(
                                onClick = { onSelectPage(bookmarkedPage) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Lompat ke Bookmark (Halaman $bookmarkedPage)")
                            }
                        }
                    }
                }
            }
        }
    }
}
