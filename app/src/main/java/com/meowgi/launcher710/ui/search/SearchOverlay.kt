package com.meowgi.launcher710.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.meowgi.launcher710.R
import com.meowgi.launcher710.ai.AiAnswerSession
import com.meowgi.launcher710.ai.AiConfigResult
import com.meowgi.launcher710.ai.AiMarkdown
import com.meowgi.launcher710.ai.AiSecrets
import com.meowgi.launcher710.ai.AiSettings
import com.meowgi.launcher710.ai.AiState
import com.meowgi.launcher710.model.LaunchableItem
import com.meowgi.launcher710.ui.appgrid.AppAdapter
import com.meowgi.launcher710.ui.settings.SettingsActivity
import com.meowgi.launcher710.ui.settings.SettingsScreen
import com.meowgi.launcher710.util.AppRepository
import com.meowgi.launcher710.util.Calculator
import com.meowgi.launcher710.util.ContactSearchHelper
import com.meowgi.launcher710.util.CurrencyConverter
import com.meowgi.launcher710.util.CurrencyRatesCache
import com.meowgi.launcher710.util.CurrencyRatesCacheInterface
import com.meowgi.launcher710.util.DialNumber
import com.meowgi.launcher710.util.LauncherPrefs
import com.meowgi.launcher710.util.PlainWordsCommands
import com.meowgi.launcher710.util.PrintqClient
import com.meowgi.launcher710.util.PrintqConfig
import com.meowgi.launcher710.util.PrintqOutcome
import com.meowgi.launcher710.util.PrintqPending
import com.meowgi.launcher710.util.PrintqTidy
import com.meowgi.launcher710.util.SearchCommandData
import com.meowgi.launcher710.util.SearchNormalizer
import com.meowgi.launcher710.util.SearchRanker
import com.meowgi.launcher710.util.WebSuggestions
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Voice dictation diagnostics (privacy-safe, no transcripts or queries)
internal object VoiceDiagnostics {
    private val diagnosticLog = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private const val MAX_DIAGNOSTIC_ENTRIES = 50
    // Reuse SimpleDateFormat to avoid creating new instance on every log call
    private val timestampFormat = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
    
    private var totalStarts = 0
    private var totalPartialResults = 0
    private var totalFinalResults = 0
    private var totalErrors = 0
    private var totalManualEdits = 0
    private var totalFieldUpdates = 0
    
    fun addVoiceDiagnostic(message: String) {
        val timestamp = timestampFormat.format(java.util.Date())
        diagnosticLog.offer("[$timestamp] $message")
        while (diagnosticLog.size > MAX_DIAGNOSTIC_ENTRIES) {
            diagnosticLog.poll()
        }
        
        when {
            message.contains("Voice is now owner") -> totalStarts++
            message.contains("Partial results:") -> totalPartialResults++
            message.contains("Final results:") || message.contains("Final:") -> totalFinalResults++
            message.contains("Error:") -> totalErrors++
            message.contains("Manual edit") -> totalManualEdits++
            message.contains("Updating field") -> totalFieldUpdates++
        }
    }
    
    fun clear() {
        diagnosticLog.clear()
        totalStarts = 0
        totalPartialResults = 0
        totalFinalResults = 0
        totalErrors = 0
        totalManualEdits = 0
        totalFieldUpdates = 0
    }
    
    fun getDiagnosticLog(context: Context): String {
        val sb = StringBuilder()
        
        sb.append("=== Voice Recognition Service ===\n")
        val recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(context)
        sb.append("Available: ${android.speech.SpeechRecognizer.isRecognitionAvailable(context)}\n")
        recognizer?.destroy()
        
        sb.append("\n=== Request Configuration ===\n")
        sb.append("Partial results: requested\n")
        sb.append("Language model: FREE_FORM\n")
        sb.append("Max results: 1\n")
        sb.append("Prefer offline: false\n")
        
        sb.append("\n=== Session Aggregates ===\n")
        sb.append("Total starts: $totalStarts\n")
        sb.append("Partial results received: $totalPartialResults\n")
        sb.append("Final results received: $totalFinalResults\n")
        sb.append("Errors encountered: $totalErrors\n")
        sb.append("Manual edits: $totalManualEdits\n")
        sb.append("Field updates: $totalFieldUpdates\n")
        
        sb.append("\n=== Recent Events (last ${diagnosticLog.size}) ===\n")
        if (diagnosticLog.isEmpty()) {
            sb.append("No voice dictation activity recorded yet.\n")
        } else {
            diagnosticLog.forEach { sb.append(it).append("\n") }
        }
        
        sb.append("\n=== Privacy Notice ===\n")
        sb.append("No transcripts, queries, or audio recorded.\n")
        sb.append("Log bounded to $MAX_DIAGNOSTIC_ENTRIES most recent events.\n")
        
        return sb.toString()
    }
}

private fun addVoiceDiagnostic(message: String) = VoiceDiagnostics.addVoiceDiagnostic(message)
fun getVoiceDiagnosticLog(context: Context) = VoiceDiagnostics.getDiagnosticLog(context)

class SearchOverlay @JvmOverloads constructor(
    context: Context, 
    attrs: AttributeSet? = null,
    internal val ratesCacheForTest: CurrencyRatesCacheInterface? = null  // internal for testing
) : LinearLayout(context, attrs) {

    private companion object {
        val NON_COMMAND_CHARS = Regex("[^a-z0-9]")
    }

    private val prefs = LauncherPrefs(context)
    private val ratesCache = ratesCacheForTest ?: CurrencyRatesCache(context)
    
    // Test-only: allow replacing rates cache after construction
    internal var testRatesCache: CurrencyRatesCacheInterface? = null
        set(value) {
            field = value
        }
    
    // Test-only: skip post() and call updateCurrencyRows() synchronously
    internal var testSynchronousUpdate: Boolean = false
    private val lifecycleOwner: androidx.lifecycle.LifecycleOwner?
        get() = context as? androidx.lifecycle.LifecycleOwner
    private val dialRow: LinearLayout
    private val dialText: TextView
    private val calculatorRow: LinearLayout
    private val calculatorText: TextView
    internal val currencyRowsContainer: LinearLayout  // internal for testing
    private val commandRow: LinearLayout
    private val commandText: TextView
    private val commandSecondary: TextView
    private val extendedSearchBtn: TextView
    private val suggestionsBox: LinearLayout
    private val resultsRecycler: RecyclerView
    private val aiPanel: ScrollView
    private val aiText: TextView
    private val aiContentContainer: LinearLayout
    private val aiError: TextView
    private val aiSettingsLink: TextView
    // Unified progress indicator: replaces magnifier icon during voice/AI operations
    private var progressIndicator: ProgressBar? = null
    private var magnifierIcon: ImageView? = null
    // Activity tracking: progress visible only when voice OR AI active
    private var voiceActive = false
    private var aiActive = false
    
    // Test-accessible property for progress visibility (unified indicator state)
    internal val voiceProgressVisibility: Int
        get() = progressIndicator?.visibility ?: GONE
    private val adapter: AppAdapter
    private val font: Typeface? = ResourcesCompat.getFont(context, R.font.bbalphas)

    var repository: AppRepository? = null
    var iconResolver: ((LaunchableItem) -> android.graphics.drawable.Drawable)? = null
    var onDismiss: (() -> Unit)? = null
    var onLaunchItem: ((LaunchableItem) -> Unit)? = null
    var onItemLongClick: ((LaunchableItem, View) -> Unit)? = null
    /** Called to update search field text from voice (bypasses manual edit detection) */
    var onUpdateSearchText: ((String) -> Unit)? = null
    /** 0 = Qwerty (BlackBerry Bold style), 1 = T9. Used to convert letters to dial digits. */
    var dialerLayoutProvider: () -> Int = { 0 }
    /** 0 = always, 1 = disabled, 2 = @ prefix only */
    var contactModeProvider: () -> Int = { 0 }
    var contactSourceProvider: () -> String = { "all" }
    /** When set, provides the icon used for contact results in search (e.g. from Contacts app icon pack or custom). */
    var contactIconProvider: (() -> Drawable)? = null
    /** When set, search enters command mode when query starts with this trigger (e.g. "./"). */
    var commandTriggerProvider: (() -> String?)? = null
    /** When in command mode, provides the list of user-defined commands. */
    var commandsProvider: (() -> List<SearchCommandData>)? = null
    /** Icon shown for command results in search. */
    var commandIconProvider: (() -> Drawable)? = null
    /** Called when user taps "Refresh Cache" in search results. */
    var onRefreshCache: (() -> Unit)? = null

    /** A searchable item with its label pre-normalized once per session, not per keystroke. */
    private class IndexedItem(
        val item: LaunchableItem,
        val normalizedLabel: String,
        val words: List<String>,
        val normalizedPackage: String,
        val aliases: Array<out String> = emptyArray()
    ) {
        companion object {
            fun of(item: LaunchableItem, vararg aliases: String): IndexedItem {
                val app = (item as? LaunchableItem.App)?.app
                return if (app != null) {
                    IndexedItem(item, app.normalizedLabel, app.normalizedWords, app.normalizedPackage, aliases)
                } else {
                    val label = item.label.toString()
                    IndexedItem(item, SearchNormalizer.normalize(label), SearchNormalizer.words(label), "", aliases)
                }
            }
        }
    }

    private var filterIndex: List<IndexedItem>? = null
    private var lastQuery: String = ""
    /** Query the visible results belong to; null forces the next [applyQuery] to run. */
    private var appliedQuery: String? = null
    private var currentResults: List<LaunchableItem> = emptyList()
    private var searchContextLabel: String = "Extended"
    private var currentDialDigits = ""
    private var currentCommand: PlainWordsCommands.CommandResult? = null
    private var printqJob: Job? = null
    /** Runs on IO, including secret lookup, optional formatting and durable pending-note writes. */
    internal var printqSender: (String) -> PrintqOutcome = { text ->
        val secrets = AiSecrets(context)
        val config = PrintqConfig(prefs.printqServerUrl, secrets.printqToken, prefs.printqPrinter)
        PrintqClient().send(config, text, PrintqPending(prefs, PrintqTidy(prefs, secrets)))
    }

    // Per-session caches, cleared in show()/showFilter(). Building these touches icon packs,
    // bitmap shaping and PackageManager, which used to happen on every keystroke.
    private var builtInIndex: List<IndexedItem>? = null
    private var cachedContactIcon: Drawable? = null
    private var cachedCommandIcon: Drawable? = null

    /** Read once per session so the keystroke path doesn't touch prefs. */
    private var webSuggestionsEnabled = false
    /** False in command and @-contact modes, where web suggestions make no sense. */
    private var webSuggestionsAllowed = false
    internal val webSuggestions = WebSuggestions { query, suggestions -> showWebSuggestions(query, suggestions) }
    internal val aiSession = AiAnswerSession { renderAi(it) }
    /** Read on each AI trigger, so settings changes apply without reopening search. */
    internal var aiConfigProvider: () -> AiConfigResult = { AiSettings.load(prefs, AiSecrets(context)) }
    private val markdownStyle by lazy {
        AiMarkdown.Style(
            codeBackground = 0x33FFFFFF,
            quoteColor = resources.getColor(R.color.bb_text_secondary, null),
            indentPx = dp(14)
        )
    }
    /** Number the current query dials (dial row, Enter), or null; set before results are published. */
    private var queryDialNumber: String? = null
    /** Calculator result for the current query, or null; set before results are published. */
    private var queryCalculatorResult: String? = null
    private var queryCalculatorExpression: String? = null
    private var queryCalculatorCurrencyCode: String? = null
    /** Whether to show calculator row even without a valid result (when no app matches) */
    private var queryCalculatorShowIncomplete: Boolean = false
    
    /** Currency conversion results for the current query. */
    private var queryCurrencyResults: List<CurrencyConverter.ConversionResult> = emptyList()
    private var currencyRatesAvailable = false
    private var currencyRatesTimestamp = 0L
    /** Normalized current query, for telling text matches from keypad-digit matches. */
    private var queryNormalized = ""

    private val defaultContactIcon: Drawable by lazy {
        ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon) ?: android.graphics.drawable.ColorDrawable(Color.GRAY)
    }

    private fun contactIcon(): Drawable =
        cachedContactIcon ?: (contactIconProvider?.invoke() ?: defaultContactIcon).also { cachedContactIcon = it }

    private fun commandIcon(): Drawable =
        cachedCommandIcon ?: (commandIconProvider?.invoke() ?: defaultContactIcon).also { cachedCommandIcon = it }

    private fun builtIns(repo: AppRepository): List<IndexedItem> =
        builtInIndex ?: listOf(
            IndexedItem.of(repo.createLauncherSettingsItem(), "710"),
            IndexedItem.of(repo.createRefreshCacheItem())
        ).also { builtInIndex = it }

    private fun resetSession() {
        lastQuery = ""
        queryDialNumber = null
        queryCalculatorResult = null
        queryCalculatorExpression = null
        queryCalculatorShowIncomplete = false
        queryCurrencyResults = emptyList()
        queryNormalized = ""
        appliedQuery = null
        currentResults = emptyList()
        shownContacts = emptyList()
        builtInIndex = null
        cachedContactIcon = null
        cachedCommandIcon = null
        adoptedCurrencyCode = null
        adoptedFromQuery = null
        justActivatedResult = false
        justActivatedQuery = null
        ContactSearchHelper.invalidateCache()
        webSuggestionsEnabled = prefs.searchWebSuggestions
        aiSession.cancel()
        clearWebSuggestions()
        clearNavSelection()
        cancelVoiceDictation()
        // The overlay is only hidden between sessions, so its lists keep their scroll position.
        resultsRecycler.scrollToPosition(0)
        aiPanel.scrollTo(0, 0)
        if (webSuggestionsEnabled) webSuggestions.prewarm()
    }

    private fun acceptCalculatorResult() {
        val result = queryCalculatorResult ?: return
        // Append currency code if present (e.g., "10" becomes "10 JPY")
        val resultWithCurrency = if (queryCalculatorCurrencyCode != null) {
            "$result ${queryCalculatorCurrencyCode}"
        } else {
            result
        }
        justActivatedResult = true
        justActivatedQuery = resultWithCurrency
        // Replace entire query with result, cursor at end, search stays open
        onUpdateSearchText?.invoke(resultWithCurrency)
    }

    private fun formatCurrencyAmount(amount: Double): String {
        // m1: Format without toLong() clamping for large values
        // Use String format with 8 decimals, then strip trailing zeros
        if (!amount.isFinite()) {
            return amount.toString()
        }
        
        // Format with 8 decimal places, then strip trailing zeros
        val formatted = String.format(java.util.Locale.ROOT, "%.8f", amount)
        return formatted.trimEnd('0').trimEnd('.')
    }

    private fun acceptCurrencyResult(index: Int) {
        val result = queryCurrencyResults.getOrNull(index) ?: return
        // Format: "{amount} {code}" (lowercase code, no grouping)
        val amount = formatCurrencyAmount(result.toAmount)
        val code = result.toCurrency.lowercase()
        
        // R1: Track adopted currency for chaining
        adoptedCurrencyCode = result.toCurrency
        adoptedFromQuery = "$amount $code"
        
        justActivatedResult = true
        justActivatedQuery = "$amount $code"
        // Replace entire query with result, cursor at end, search stays open
        onUpdateSearchText?.invoke("$amount $code")
    }

    private fun publish(results: List<LaunchableItem>) {
        currentResults = results
        clearNavSelection()
        adapter.submitListDiffed(results)
        updateWebSuggestions(results)
    }

    init {
        orientation = VERTICAL
        updateBackground()
        setPadding(dp(12), dp(8), dp(12), dp(8))
        isFocusable = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        // Progress indicator will be set by LauncherActivity (unified voice/AI indicator)

        dialRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = GONE
            setPadding(0, dp(6), 0, dp(2))
            tag = "dialRow"  // For testing
        }
        dialText = TextView(context).apply {
            textSize = 14f
            setTextColor(resources.getColor(R.color.bb_text_primary, null))
            typeface = font
        }
        val phoneIcon = ImageView(context).apply {
            setImageResource(android.R.drawable.sym_action_call)
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }
        dialRow.addView(dialText)
        dialRow.addView(phoneIcon)
        dialRow.setOnClickListener { dial(currentDialDigits) }
        addView(dialRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        calculatorRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = GONE
            setPadding(0, dp(6), 0, dp(2))
            tag = "calculatorRow"  // For testing
        }
        calculatorText = TextView(context).apply {
            textSize = 14f
            setTextColor(resources.getColor(R.color.bb_text_primary, null))
            typeface = font
        }
        val equalsIcon = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_info_details)
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }
        calculatorRow.addView(calculatorText)
        calculatorRow.addView(equalsIcon)
        calculatorRow.setOnClickListener { acceptCalculatorResult() }
        addView(calculatorRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        currencyRowsContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
        }
        addView(currencyRowsContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        commandRow = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
            setPadding(dp(8), dp(6), dp(8), dp(6))
            isFocusable = true
            isFocusableInTouchMode = false
        }
        commandText = TextView(context).apply {
            textSize = 15f
            setTextColor(resources.getColor(R.color.bb_text_primary, null))
            typeface = font
        }
        commandSecondary = TextView(context).apply {
            textSize = 13f
            setTextColor(resources.getColor(R.color.bb_text_secondary, null))
            typeface = font
            setPadding(0, dp(2), 0, 0)
        }
        commandRow.addView(commandText)
        commandRow.addView(commandSecondary)
        commandRow.setOnClickListener { executeCommand() }
        addView(commandRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        extendedSearchBtn = TextView(context).apply {
            text = "$searchContextLabel search"
            textSize = 13f
            setTextColor(resources.getColor(R.color.bb_text_secondary, null))
            typeface = font
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(6))
            isFocusable = true
            isFocusableInTouchMode = false
            setOnClickListener { performExtendedSearch() }
        }
        addView(extendedSearchBtn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        suggestionsBox = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
        }
        addView(suggestionsBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        resultsRecycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 4)
            // Its size comes from the weight, not the content, so result changes must not
            // request a layout of the whole activity on every keystroke.
            setHasFixedSize(true)
            // Results should snap to the new query, not fade/slide over a few frames.
            itemAnimator = null
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(4))
            isFocusable = true
            isFocusableInTouchMode = false
        }
        adapter = AppAdapter(
            context,
            onClick = { item -> openResult(item) },
            onLongClick = { item, view -> onItemLongClick?.invoke(item, view) },
            iconResolver = { item -> iconResolver?.invoke(item) ?: item.icon }
        )
        resultsRecycler.adapter = adapter
        resultsRecycler.isClickable = true
        resultsRecycler.setOnClickListener { /* consume so root click doesn't dismiss */ }
        addView(resultsRecycler, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        aiText = TextView(context).apply {
            textSize = 15f
            setTextColor(resources.getColor(R.color.bb_text_primary, null))
            typeface = font
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        aiContentContainer = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        aiError = TextView(context).apply {
            textSize = 14f
            setTextColor(resources.getColor(R.color.bb_text_secondary, null))
            typeface = font
        }
        aiSettingsLink = TextView(context).apply {
            text = context.getString(R.string.ai_open_settings)
            textSize = 14f
            setTextColor(prefs.accentColor)
            typeface = font
            setPadding(0, dp(10), 0, dp(10))
            isFocusable = true
            setOnClickListener {
                context.startActivity(SettingsActivity.intent(context, SettingsScreen.AI))
                dismiss()
            }
        }
        val aiContent = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(16))
            addView(aiText, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(aiContentContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(aiError, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(aiSettingsLink, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        aiPanel = ScrollView(context).apply {
            visibility = GONE
            isFocusable = true
            isFocusableInTouchMode = false
            isFillViewport = true
            setOnClickListener { /* consume so root click doesn't dismiss */ }
            addView(aiContent, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(aiPanel, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        setOnClickListener { dismiss() }

        resultsRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (navPos != null) invalidate()
            }
        })
        aiPanel.setOnScrollChangeListener { _, _, _, _, _ -> if (navPos != null) invalidate() }
    }

    private fun openResult(item: LaunchableItem) {
        val handler = onLaunchItem
        if (handler != null) {
            handler(item)
            dismiss()
            return
        }
        when (item) {
            is LaunchableItem.App -> {
                repository?.launchApp(item.app)
                dismiss()
            }
            is LaunchableItem.Contact -> {
                item.phoneNumbers.firstOrNull()?.let { num ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                        dismiss()
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.dial_no_app, Toast.LENGTH_SHORT).show()
                    }
                } ?: dismiss()
            }
            is LaunchableItem.LauncherSettings -> {
                context.startActivity(com.meowgi.launcher710.ui.settings.SettingsActivity.intent(context))
                dismiss()
            }
            is LaunchableItem.RefreshCache -> {
                onRefreshCache?.invoke()
                dismiss()
            }
            is LaunchableItem.Shortcut, is LaunchableItem.IntentShortcut -> { }
            is LaunchableItem.SearchCommand -> {
                when (item.actionType) {
                    0 -> item.actionPackage?.let { pkg ->
                        context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    1 -> item.intentUri?.let { uri ->
                        try {
                            context.startActivity(Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) { }
                    }
                }
                dismiss()
            }
            is LaunchableItem.CalculatorResult -> { }
        }
    }

    /** Something the trackpad highlight can rest on. */
    sealed class NavTarget {
        object Dial : NavTarget() { override fun toString() = "dial" }
        object Calculator : NavTarget() { override fun toString() = "calculator" }
        data class Currency(val index: Int) : NavTarget() { override fun toString() = "currency:$index" }
        object Command : NavTarget() { override fun toString() = "command" }
        data class Suggestion(val index: Int) : NavTarget() { override fun toString() = "suggestion:$index" }
        data class Result(val position: Int) : NavTarget() { override fun toString() = "result:$position" }
        object AiSettings : NavTarget() { override fun toString() = "ai-settings" }
    }

    /**
     * Trackpad highlight. Keyboard focus never leaves the search field (so typing always lands
     * there); this is a virtual selection over the rows below it, drawn by [dispatchDraw].
     */
    private var navPos: NavPos? = null
    private val navPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val navRect = android.graphics.Rect()
    private val navRectF = android.graphics.RectF()

    private fun navTargetRows(): List<List<NavTarget>> {
        val rows = mutableListOf<List<NavTarget>>()
        if (dialRow.visibility == VISIBLE) rows += listOf(NavTarget.Dial)
        if (calculatorRow.visibility == VISIBLE) rows += listOf(NavTarget.Calculator)
        if (currencyRowsContainer.visibility == VISIBLE) {
            for (i in 0 until currencyRowsContainer.childCount) rows += listOf(NavTarget.Currency(i))
        }
        if (commandRow.visibility == VISIBLE) rows += listOf(NavTarget.Command)
        if (suggestionsBox.visibility == VISIBLE) {
            for (i in 0 until suggestionsBox.childCount) rows += listOf(NavTarget.Suggestion(i))
        }
        if (resultsRecycler.visibility == VISIBLE) {
            val span = (resultsRecycler.layoutManager as? GridLayoutManager)?.spanCount ?: 1
            currentResults.indices.chunked(span).forEach { chunk -> rows += chunk.map { NavTarget.Result(it) } }
        }
        if (aiPanel.visibility == VISIBLE && aiSettingsLink.visibility == VISIBLE) rows += listOf(NavTarget.AiSettings)
        return rows
    }

    private fun navRows(rows: List<List<NavTarget>>) =
        rows.mapIndexed { i, row -> NavRow(row.size, if (row.first() is NavTarget.Result) -1 else i) }

    internal val navSelection: NavTarget?
        get() = navPos?.let { p -> navTargetRows().getOrNull(p.row)?.getOrNull(p.col) }

    val hasNavSelection: Boolean get() = navSelection != null

    fun clearNavSelection() {
        if (navPos == null) return
        navPos = null
        invalidate()
    }

    /**
     * Moves the trackpad highlight. Up/down are always consumed while search is shown, so focus
     * can't wander to the home screen behind it; left/right only while a row is highlighted,
     * otherwise they move the field's cursor. In an AI answer, up/down past the rows scroll it.
     */
    fun navigate(dRow: Int, dCol: Int): Boolean {
        if (visibility != VISIBLE) return false
        val targets = navTargetRows()
        val rows = navRows(targets)
        val from = navPos?.takeIf { it.row in rows.indices && it.col < rows[it.row].size }
        if (dRow == 0 && from == null) return false
        if (aiPanel.visibility == VISIBLE && dRow != 0) {
            val atEnd = if (dRow > 0) from?.row == rows.lastIndex || rows.isEmpty() else from == null
            if (atEnd && aiPanel.canScrollVertically(dRow)) {
                aiPanel.scrollBy(0, dRow * maxOf(aiPanel.height / 3, dp(48)))
                return true
            }
        }
        navPos = SearchNavigation.move(rows, from, dRow, dCol)
        navPos?.let { revealNavTarget(targets[it.row][it.col]) }
        invalidate()
        return true
    }

    /** Activates the highlighted row as a tap would. False when nothing is highlighted. */
    fun activateNavSelection(): Boolean {
        val target = navSelection ?: return false
        navPos = null
        invalidate()
        when (target) {
            NavTarget.Dial -> dial(currentDialDigits)
            NavTarget.Calculator -> acceptCalculatorResult()
            is NavTarget.Currency -> acceptCurrencyResult(target.index)
            NavTarget.Command -> executeCommand()
            is NavTarget.Suggestion -> suggestionsBox.getChildAt(target.index)?.performClick()
            is NavTarget.Result -> currentResults.getOrNull(target.position)?.let(::openResult)
            NavTarget.AiSettings -> aiSettingsLink.performClick()
        }
        return true
    }

    private fun revealNavTarget(target: NavTarget) {
        when (target) {
            is NavTarget.Result -> {
                resultsRecycler.scrollToPosition(target.position)
                // The item may only be laid out on the next pass; redraw the highlight then.
                resultsRecycler.post { invalidate() }
            }
            NavTarget.AiSettings -> {
                val content = aiSettingsLink.parent as View
                aiPanel.scrollTo(0, maxOf(0, aiSettingsLink.bottom + content.paddingBottom - aiPanel.height))
            }
            else -> {}
        }
    }

    private fun navTargetView(target: NavTarget): View? = when (target) {
        NavTarget.Dial -> dialRow
        NavTarget.Calculator -> calculatorRow
        is NavTarget.Currency -> currencyRowsContainer.getChildAt(target.index)
        NavTarget.Command -> commandRow
        is NavTarget.Suggestion -> suggestionsBox.getChildAt(target.index)
        is NavTarget.Result -> resultsRecycler.findViewHolderForAdapterPosition(target.position)?.itemView
        NavTarget.AiSettings -> aiSettingsLink
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        val target = navSelection ?: return
        val view = navTargetView(target)?.takeIf { it.isShown } ?: return
        navRect.set(0, 0, view.width, view.height)
        offsetDescendantRectToMyCoords(view, navRect)
        val clipTo: View? = when (target) {
            is NavTarget.Result -> resultsRecycler
            NavTarget.AiSettings -> aiPanel
            else -> null
        }
        canvas.save()
        if (clipTo != null) canvas.clipRect(clipTo.left, clipTo.top, clipTo.right, clipTo.bottom)
        navRectF.set(navRect)
        navRectF.inset(dp(1).toFloat(), dp(1).toFloat())
        val radius = dp(6).toFloat()
        navPaint.color = navHighlightColor
        canvas.drawRoundRect(navRectF, radius, radius, navPaint)
        canvas.restore()
    }

    /**
     * A soft neutral fill, lighter than whatever is under it. The highlight always sits on the
     * overlay's own background, so contrast is judged against that: white on a dark (or mostly
     * see-through) background, black on a light one.
     */
    internal val navHighlightColor: Int
        get() {
            val bg = (background as? android.graphics.drawable.ColorDrawable)?.color ?: Color.BLACK
            val lightBg = Color.alpha(bg) >= 0x80 && androidx.core.graphics.ColorUtils.calculateLuminance(bg) > 0.5
            return if (lightBg) Color.argb(0x1A, 0, 0, 0) else Color.argb(0x1F, 255, 255, 255)
        }

    /**
     * Answers the current query with the configured AI model, in place of the results. Typing,
     * closing or reopening search cancels it. Returns false when there is no query to answer.
     */
    fun startAiAnswer(): Boolean {
        val query = lastQuery.trim()
        if (visibility != VISIBLE || query.isEmpty()) return false
        clearWebSuggestions()
        aiSession.start(query, aiConfigProvider())
        return true
    }

    /**
     * Returns the current AI answer text if one exists for the current query, null otherwise.
     * Used for long-press copy functionality.
     */
    fun getCurrentAiAnswerForCopy(): String? {
        val currentQuery = lastQuery.trim()
        if (currentQuery.isEmpty()) return null
        val state = aiSession.state
        if (state !is AiState.Answer) return null
        if (state.query != currentQuery) return null
        if (state.text.isEmpty()) return null
        val rendered = AiMarkdown.parse(state.text)
        return AiMarkdown.toPlainText(rendered)
    }

    /**
     * Copies the current AI answer to clipboard and shows a toast. Returns false if no answer to copy.
     */
    fun copyCurrentAiAnswer(): Boolean {
        val text = getCurrentAiAnswerForCopy() ?: return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AI Answer", text))
        Toast.makeText(context, R.string.ai_answer_copied, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun createTableView(table: AiMarkdown.Table): View {
        val scrollView = HorizontalScrollView(context).apply {
            isFillViewport = false
            isHorizontalScrollBarEnabled = true
        }
        val tableLayout = TableLayout(context).apply {
            setPadding(0, dp(8), 0, dp(8))
        }
        for ((rowIdx, row) in table.rows.withIndex()) {
            val tableRow = TableRow(context)
            for (cell in row) {
                val cellView = TextView(context).apply {
                    text = AiMarkdown.toSpanned(
                        AiMarkdown.Rendered(cell.text, cell.spans),
                        markdownStyle
                    )
                    textSize = 14f
                    setTextColor(resources.getColor(R.color.bb_text_primary, null))
                    typeface = font
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    if (rowIdx == 0 && table.hasHeader) {
                        setTypeface(typeface, Typeface.BOLD)
                        setBackgroundColor(0x20FFFFFF)
                    }
                }
                tableRow.addView(cellView)
            }
            if (rowIdx == 0 && table.hasHeader) {
                tableRow.setBackgroundColor(0x10FFFFFF)
            } else if (rowIdx % 2 == 1) {
                tableRow.setBackgroundColor(0x08FFFFFF)
            }
            tableLayout.addView(tableRow)
        }
        scrollView.addView(tableLayout)
        return scrollView
    }

    private fun renderAi(state: AiState) {
        val active = state !is AiState.Idle
        clearNavSelection()
        aiPanel.visibility = if (active) VISIBLE else GONE
        resultsRecycler.visibility = if (active) GONE else VISIBLE
        // Clear AI progress before early return when going idle (cancel/dismiss cleanup)
        if (!active) {
            hideProgressForAI()
            return
        }
        if (suggestionsBox.visibility == VISIBLE) clearWebSuggestions()
        val loading = state is AiState.Loading || (state is AiState.Answer && state.text.isEmpty() && !state.done)
        if (loading) showProgressForAI() else hideProgressForAI()
        when (state) {
            is AiState.Answer -> {
                aiError.visibility = GONE
                aiSettingsLink.visibility = GONE
                if (state.done && state.text.isBlank()) {
                    aiText.visibility = GONE
                    aiContentContainer.visibility = GONE
                    aiError.visibility = VISIBLE
                    aiError.text = context.getString(R.string.ai_empty_answer)
                } else {
                    val rendered = AiMarkdown.parse(state.text)
                    if (rendered.tables.isEmpty()) {
                        aiText.visibility = if (state.text.isEmpty()) GONE else VISIBLE
                        aiText.text = AiMarkdown.toSpanned(rendered, markdownStyle)
                        aiContentContainer.visibility = GONE
                        aiContentContainer.removeAllViews()
                    } else {
                        aiText.visibility = GONE
                        aiContentContainer.visibility = VISIBLE
                        aiContentContainer.removeAllViews()
                        val tablePlaceholder = Regex("\\[Table: \\d+ rows × \\d+ columns\\]")
                        val parts = rendered.text.split(tablePlaceholder)
                        var offset = 0
                        for ((partIdx, part) in parts.withIndex()) {
                            if (part.isNotEmpty()) {
                                val partSpans = rendered.spans.filter { span ->
                                    span.start >= offset && span.end <= offset + part.length
                                }.map { span ->
                                    AiMarkdown.Span(span.start - offset, span.end - offset, span.kind, span.level)
                                }
                                val partRendered = AiMarkdown.Rendered(part, partSpans)
                                val textView = TextView(context).apply {
                                    text = AiMarkdown.toSpanned(partRendered, markdownStyle)
                                    textSize = 15f
                                    setTextColor(resources.getColor(R.color.bb_text_primary, null))
                                    typeface = font
                                    setLineSpacing(dp(2).toFloat(), 1f)
                                }
                                aiContentContainer.addView(textView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                            }
                            offset += part.length
                            if (partIdx < parts.size - 1 && partIdx < rendered.tables.size) {
                                aiContentContainer.addView(createTableView(rendered.tables[partIdx]), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                                val placeholder = rendered.text.substring(offset).indexOf("[Table:")
                                if (placeholder >= 0) {
                                    val endPlaceholder = rendered.text.indexOf("]", offset + placeholder)
                                    if (endPlaceholder >= 0) {
                                        offset = endPlaceholder + 1
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is AiState.Failed -> {
                aiText.visibility = GONE
                aiContentContainer.visibility = GONE
                aiContentContainer.removeAllViews()
                aiError.visibility = VISIBLE
                aiError.text = state.message
                aiSettingsLink.visibility = VISIBLE
            }
            else -> {
                aiText.visibility = GONE
                aiContentContainer.visibility = GONE
                aiContentContainer.removeAllViews()
                aiError.visibility = GONE
                aiSettingsLink.visibility = GONE
                aiPanel.scrollTo(0, 0)
            }
        }
    }

    /** Set label for the extended search button, e.g. "Frequents", "All Apps", "Extended". */
    fun setSearchContextLabel(label: String) {
        searchContextLabel = label
        extendedSearchBtn.text = "$label search"
    }

    /**
     * Set unified progress indicator that replaces magnifier icon during voice/AI operations.
     * Called once by LauncherActivity during setup.
     */
    fun setProgressIndicator(progress: ProgressBar, magnifier: ImageView) {
        progressIndicator = progress
        magnifierIcon = magnifier
        // Set progress tint to match magnifier icon color (uses same alpha 0.7)
        val iconColor = magnifier.imageTintList?.defaultColor ?: android.graphics.Color.WHITE
        progress.indeterminateTintList = android.content.res.ColorStateList.valueOf(iconColor)
    }

    /**
     * Show progress indicator in place of magnifier icon.
     * Tracks voice/AI activity independently - progress visible when ANY operation active.
     */
    private fun showProgressForVoice() {
        voiceActive = true
        updateProgressVisibility()
    }

    private fun hideProgressForVoice() {
        voiceActive = false
        updateProgressVisibility()
    }

    private fun showProgressForAI() {
        aiActive = true
        updateProgressVisibility()
    }

    private fun hideProgressForAI() {
        aiActive = false
        updateProgressVisibility()
    }

    /**
     * Update progress visibility based on current voice/AI activity.
     * Progress visible if voice OR AI active, magnifier restored only when both idle.
     */
    private fun updateProgressVisibility() {
        if (voiceActive || aiActive) {
            magnifierIcon?.visibility = GONE
            progressIndicator?.visibility = VISIBLE
        } else {
            progressIndicator?.visibility = GONE
            magnifierIcon?.visibility = VISIBLE
        }
    }

    fun show() {
        filterIndex = null
        resetSession()
        visibility = VISIBLE
    }

    fun showFilter(items: List<LaunchableItem>) {
        filterIndex = items.map { IndexedItem.of(it) }
        resetSession()
        visibility = VISIBLE
        applyQuery("")
    }

    fun dismiss() {
        ContactSearchHelper.cancel()
        aiSession.cancel()
        clearWebSuggestions()
        clearNavSelection()
        cancelVoiceDictation()
        visibility = GONE
        onDismiss?.invoke()
    }

    /** Synchronous and cheap enough to run on every keystroke; a repeat of the shown query is a no-op. */
    fun applyQuery(query: String) {
        if (query == appliedQuery) return
        lastQuery = query
        appliedQuery = query
        if (aiSession.isActive) aiSession.cancel()
        android.os.Trace.beginSection("SearchOverlay.applyQuery")
        try {
            onSearch(query)
        } finally {
            android.os.Trace.endSection()
        }
    }

    private fun dial(number: String) {
        try {
            // Encode # as %23 so it is not interpreted as URI fragment (otherwise dialer only receives "*" for *#06#)
            val telUri = "tel:" + number.replace("#", "%23")
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse(telUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            dismiss()
        } catch (_: Exception) {
            Toast.makeText(context, R.string.dial_no_app, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * On Enter / Extended search. In command mode, an exactly typed command runs. A dialable number
     * dials, like tapping the dial row shown above the results. Otherwise the first result launches,
     * or the query goes to web search.
     */
    fun performExtendedSearch() {
        val trigger = commandTriggerProvider?.invoke()
        val commandMode = !trigger.isNullOrEmpty() && lastQuery.startsWith(trigger)
        if (commandMode) {
            val commandPart = lastQuery.removePrefix(trigger!!).trim()
            val commands = commandsProvider?.invoke() ?: emptyList()
            val exact = commands.find { it.name.equals(commandPart, ignoreCase = true) }
            if (exact != null) {
                val icon = commandIcon()
                val item = LaunchableItem.SearchCommand(
                    commandName = exact.name,
                    actionType = exact.actionType,
                    actionPackage = exact.actionPackage,
                    intentUri = exact.intentUri,
                    actionName = exact.actionName,
                    icon = icon
                )
                onLaunchItem?.invoke(item)
                dismiss()
                return
            }
        }
        // Keypad letters ("wer") only dial when nothing matched; real digits always dial.
        val number = when {
            commandMode -> null
            DialNumber.dialable(lastQuery) != null -> DialNumber.dialable(lastQuery)
            currentResults.isEmpty() -> queryDialNumber
            else -> null
        }
        if (number != null) {
            dial(number)
            return
        }
        val first = currentResults.firstOrNull()
        if (first != null) {
            val handler = onLaunchItem
            if (handler != null) {
                handler(first)
            } else when (first) {
                is LaunchableItem.App -> repository?.launchApp(first.app)
                is LaunchableItem.Contact -> first.phoneNumbers.firstOrNull()?.let { num ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    } catch (_: Exception) { Toast.makeText(context, R.string.dial_no_app, Toast.LENGTH_SHORT).show() }
                }
                is LaunchableItem.LauncherSettings -> context.startActivity(com.meowgi.launcher710.ui.settings.SettingsActivity.intent(context))
                is LaunchableItem.RefreshCache -> onRefreshCache?.invoke()
                is LaunchableItem.Shortcut, is LaunchableItem.IntentShortcut -> { }
                is LaunchableItem.SearchCommand -> {
                    when (first.actionType) {
                        0 -> first.actionPackage?.let { pkg ->
                            context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                        1 -> first.intentUri?.let { uri ->
                            try {
                                context.startActivity(Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) { }
                        }
                    }
                }
                is LaunchableItem.CalculatorResult -> { }
            }
            dismiss()
        } else {
            openWebSearchWithQuery(lastQuery)
        }
    }

    /**
     * Accepts a web suggestion into the search field, keeping search open with cursor at the end.
     * Called when user clicks a Google suggestion or activates one with Enter.
     */
    private fun acceptWebSuggestion(suggestionText: String) {
        // Update the search field with the suggestion text
        onUpdateSearchText?.invoke(suggestionText)
        // Search overlay remains open, search results will update automatically via the text watcher
    }

    fun openWebSearchWithQuery(query: String) {
        if (query.isNotBlank()) {
            // NEW_TASK keeps the search app out of the launcher's own task, because the home task
            // is never listed in Recents. CLEAR_TASK then finishes whatever task a previous
            // fallback left behind, so the search app is recreated with this query rather than the
            // stale task being brought forward with its old results.
            val searchLaunchFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra("query", query)
                addFlags(searchLaunchFlags)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(searchLaunchFlags))
            }
            dismiss()
        }
    }

    /** Contact rows currently shown, carried into the next keystroke while its own lookup runs. */
    private var shownContacts: List<LaunchableItem.Contact> = emptyList()

    private fun onSearch(query: String) {
        // Clear activation flag if user edited the query (not the just-activated query)
        if (justActivatedResult && query != justActivatedQuery) {
            justActivatedResult = false
            justActivatedQuery = null
        }
        
        val trigger = commandTriggerProvider?.invoke()
        if (!trigger.isNullOrEmpty() && query.startsWith(trigger)) {
            webSuggestionsAllowed = false
            queryDialNumber = null
            queryCalculatorResult = null
            queryCalculatorExpression = null
            ContactSearchHelper.cancel()
            handleCommandSearch(query.removePrefix(trigger))
            return
        }
        val contactMode = contactModeProvider()
        if (contactMode == 2 && query.startsWith("@")) {
            webSuggestionsAllowed = false
            queryDialNumber = null
            queryCalculatorResult = null
            queryCalculatorExpression = null
            handleAtContactSearch(query.removePrefix("@").trimStart())
            return
        }
        // Keep printer notes out of web suggestion requests and their optional query trace.
        webSuggestionsAllowed = !(query.startsWith("note", ignoreCase = true) &&
            query.getOrNull(4)?.isWhitespace() == true && prefs.notesDestinationApp == "printq")
        val layout = dialerLayoutProvider().coerceIn(0, 1)
        val keypadDigits = convertToDialDigits(query, layout)
        val dialDigitsForAppSearch = keypadDigits.filter { it in '0'..'9' }.takeIf { it.isNotEmpty() }
        val nq = SearchNormalizer.normalize(query)
        queryDialNumber = DialNumber.dialable(query, layout)
        queryNormalized = nq
        
        val filter = filterIndex
        if (filter != null) {
            ContactSearchHelper.cancel()
            val filtered = if (nq.isEmpty() && dialDigitsForAppSearch == null) {
                filter.map { it.item }
            } else {
                val repo = repository
                val ranked = mutableListOf<SearchRanker.Ranked<LaunchableItem>>()
                for (entry in filter) {
                    val tier = SearchRanker.tier(nq, dialDigitsForAppSearch, entry.normalizedLabel, entry.words, entry.normalizedPackage)
                    if (tier == SearchRanker.NO_MATCH) continue
                    val app = (entry.item as? LaunchableItem.App)?.app
                    val usage = if (app != null && repo != null) repo.usageKey(app.componentKey) else SearchRanker.NO_USAGE
                    // Empty sort label: ties keep the page's own order (the sort is stable).
                    ranked += SearchRanker.Ranked(entry.item, tier, usage, "")
                }
                SearchRanker.sort(ranked, repo?.usageRankingEnabled ?: false)
            }
            publish(filtered)
            evaluateCalculator(query, layout, filtered.isNotEmpty())
            lifecycleOwner?.let { evaluateCurrency(query, layout, it.lifecycleScope) }
            updateCommandRow()
        } else {
            val repo = repository ?: return
            val appResults = repo.searchApps(query, dialDigitsForAppSearch).map { LaunchableItem.App(it) }
            val builtInItems = builtIns(repo).filter { matchesBuiltIn(it, nq, dialDigitsForAppSearch) }.map { it.item }
            val baseResults = appResults + builtInItems
            if (contactMode == 0) {
                // Typing usually narrows the query, so the previous contacts that still match are
                // shown right away instead of blinking out until this keystroke's lookup returns.
                val carried = shownContacts.filter { contactStillMatches(it, nq, dialDigitsForAppSearch) }
                shownContacts = carried
                val initialResults = baseResults + carried
                publish(initialResults)
                evaluateCalculator(query, layout, initialResults.isNotEmpty())
                lifecycleOwner?.let { evaluateCurrency(query, layout, it.lifecycleScope) }
                updateCommandRow()
                val queryForContact = query
                ContactSearchHelper.searchAsync(
                    context,
                    queryForContact,
                    dialDigitsForAppSearch,
                    contactIcon(),
                    enabled = true,
                    sourceFilter = contactSourceProvider()
                ) { contactResults ->
                    if (lastQuery != queryForContact) return@searchAsync
                    shownContacts = contactResults
                    val finalResults = baseResults + contactResults
                    publish(finalResults)
                    evaluateCalculator(queryForContact, layout, finalResults.isNotEmpty())
                    lifecycleOwner?.let { evaluateCurrency(queryForContact, layout, it.lifecycleScope) }
                    updateCommandRow()
                }
            } else {
                ContactSearchHelper.cancel()
                shownContacts = emptyList()
                publish(baseResults)
                evaluateCalculator(query, layout, baseResults.isNotEmpty())
                lifecycleOwner?.let { evaluateCurrency(query, layout, it.lifecycleScope) }
                updateCommandRow()
            }
        }
        updateDialRow(queryDialNumber ?: "")
    }
    
    private fun evaluateCalculator(query: String, layout: Int, hasResults: Boolean) {
        queryCalculatorResult = null
        queryCalculatorExpression = null
        queryCalculatorShowIncomplete = false
        queryCalculatorCurrencyCode = null
        
        if (!prefs.searchCalculatorEnabled) {
            updateCalculatorRow()
            return
        }
        
        val exprResult = Calculator.toExpressionWithCurrency(query, layout)
        if (exprResult != null) {
            val expression = exprResult.expression
            val currencyCode = exprResult.currencyCode
            // DISPLAY RULES: Decide whether to show calculator row
            // These rules are separate from Calculator.toExpression API contract
            
            // Rule 0: Don't show calculator for expressions with leading or trailing operators
            // e.g., "*100 yen", "100yen*"
            // BUT allow leading minus for negative numbers like "-50 euro * 2"
            if (expression.matches(Regex("^[+*/].*")) || expression.matches(Regex(".*[+\\-*/]$"))) {
                updateCalculatorRow()
                return
            }
            
            // Rule 1: Don't show calculator for unbalanced or invalid parentheses
            // e.g., "100(" from "w00t", "3(4)" from "rt4)" (implicit multiplication not supported)
            val openParens = expression.count { it == '(' }
            val closeParens = expression.count { it == ')' }
            if (openParens != closeParens) {
                updateCalculatorRow()
                return
            }
            // Also reject expressions like "3(4)" where a digit is directly followed by '('
            if (expression.matches(Regex(".*\\d\\(.*"))) {
                updateCalculatorRow()
                return
            }
            
            // Check if expression contains binary operators (not just leading minus)
            val hasBinaryOperator = expression.contains('+') || 
                                   expression.contains('*') || 
                                   expression.contains('/') ||
                                   expression.contains('(') || expression.contains(')') ||
                                   (expression.contains('-') && expression.indexOf('-') > 0) // minus not at start
            
            // Rule 2: Don't show calculator for plain numbers (positive or negative)
            // This includes: "123", "-4185", "w00" (mapped to 100), "-w00" (mapped to -100)
            if (!hasBinaryOperator) {
                val isPlainNumber = expression.matches(Regex("^-?\\d+(?:\\.\\d+)?$"))
                if (isPlainNumber) {
                    updateCalculatorRow()
                    return
                }
            }
            
            // Rule 3: Don't show calculator for plain currency amounts (no operators)
            // but DO show for currency arithmetic like "100 yen * 10"
            if (!hasBinaryOperator) {
                val trimmedQuery = query.trim().lowercase()
                val hasCurrencyKeywords = trimmedQuery.contains(" to ") || 
                                         trimmedQuery.contains(" in ") ||
                                         trimmedQuery.contains("jpy") ||
                                         trimmedQuery.contains("usd") ||
                                         trimmedQuery.contains("eur") ||
                                         trimmedQuery.contains("try") ||
                                         trimmedQuery.contains("tl") ||
                                         trimmedQuery.contains("yen") ||
                                         trimmedQuery.contains("lira") ||
                                         trimmedQuery.contains("euro") ||
                                         trimmedQuery.startsWith("$") ||
                                         trimmedQuery.contains("€") ||
                                         trimmedQuery.contains("£") ||
                                         trimmedQuery.contains("¥")
                if (hasCurrencyKeywords) {
                    updateCalculatorRow()
                    return
                }
            }
            
            // Rule 4: Don't show calculator for single letters or short words without operators
            // e.g., "w", "wee", "year"
            if (!hasBinaryOperator && query.trim().length <= 4) {
                updateCalculatorRow()
                return
            }
            
            // Calculator.toExpression now uses QueryTokenizer which properly handles
            // currency detection and letter-digit mapping. Trust its return value.
            
            // Try to evaluate the expression
            val result = Calculator.evaluate(expression, allowPlainNumber = !hasResults)
            
            if (!hasResults) {
                // No app/contact matches: show expression even if not yet evaluated
                queryCalculatorExpression = expression
                queryCalculatorCurrencyCode = currencyCode
                queryCalculatorShowIncomplete = true
                if (result != null) {
                    queryCalculatorResult = result
                }
            } else {
                // Have matches: only show calculator if expression evaluates successfully
                if (result != null) {
                    queryCalculatorResult = result
                    queryCalculatorExpression = expression
                    queryCalculatorCurrencyCode = currencyCode
                }
            }
        }
        
        updateCalculatorRow()
    }

    private fun updateCalculatorRow() {
        val result = queryCalculatorResult
        val expression = queryCalculatorExpression
        val currencyCode = queryCalculatorCurrencyCode
        val showIncomplete = queryCalculatorShowIncomplete
        
        // Hide row if a command is present (commands take precedence)
        if (currentCommand != null) {
            if (calculatorRow.visibility == VISIBLE) clearNavSelection()
            calculatorRow.visibility = GONE
            return
        }
        
        // Hide row if no expression
        if (expression == null) {
            if (calculatorRow.visibility == VISIBLE) clearNavSelection()
            calculatorRow.visibility = GONE
            return
        }
        
        // Determine text to show
        val displayText = if (result != null) {
            // Append currency code to result if present (e.g., "100 yen / 10 = 10 JPY")
            val resultWithCurrency = if (currencyCode != null) "$result $currencyCode" else result
            "$expression = $resultWithCurrency"
        } else if (showIncomplete) {
            expression // Show incomplete expression without result
        } else {
            // No result and not showing incomplete -> hide row
            if (calculatorRow.visibility == VISIBLE) clearNavSelection()
            calculatorRow.visibility = GONE
            return
        }
        
        if (calculatorRow.visibility != VISIBLE || calculatorText.text.toString() != displayText) {
            clearNavSelection()
        }
        calculatorRow.visibility = VISIBLE
        calculatorText.text = displayText
    }

    // R2: Track query generation to prevent stale async overwrites
    private var currencyQueryGeneration = 0
    
    // R1: Track if current query is from adopted currency result
    internal var adoptedCurrencyCode: String? = null  // internal for testing
    private var adoptedFromQuery: String? = null  // Track query that led to adoption
    
    /** Track if a result was just activated to prevent immediate re-activation */
    private var justActivatedResult = false
    /** Track the query text that was set by activation */
    private var justActivatedQuery: String? = null
    
    private fun evaluateCurrency(query: String, layout: Int, lifecycleScope: LifecycleCoroutineScope) {
        queryCurrencyResults = emptyList()
        
        if (!prefs.searchCurrencyEnabled) {
            updateCurrencyRows()
            return
        }
        
        // Clear adopted currency for fresh queries (not arithmetic chaining)
        // Adoption should persist only if current query is a continuation of the adopted result
        val adoptedQuery = adoptedFromQuery
        if (adoptedCurrencyCode != null && adoptedQuery != null) {
            // Check if current query starts with the adopted result (arithmetic chaining)
            // or if query is completely different (fresh query after clear/dismiss)
            if (!query.startsWith(adoptedQuery, ignoreCase = true)) {
                // Not a continuation - clear adoption
                adoptedCurrencyCode = null
                adoptedFromQuery = null
            }
        }
        
        // R2: Increment generation for this query
        val thisGeneration = ++currencyQueryGeneration
        
        // Use test cache if available, otherwise prod cache
        val effectiveCache = testRatesCache ?: ratesCache
        
        // Try to parse as currency query
        lifecycleScope.launch {
            val ratesResult = effectiveCache.getRates()
            
            when (ratesResult) {
                is CurrencyRatesCache.RatesResult.Success,
                is CurrencyRatesCache.RatesResult.Cached -> {
                    val rates = when (ratesResult) {
                        is CurrencyRatesCache.RatesResult.Success -> {
                            currencyRatesAvailable = true
                            currencyRatesTimestamp = ratesResult.timestamp
                            ratesResult.rates
                        }
                        is CurrencyRatesCache.RatesResult.Cached -> {
                            currencyRatesAvailable = true
                            currencyRatesTimestamp = ratesResult.timestamp
                            ratesResult.rates
                        }
                        else -> emptyMap()
                    }
                    
                    if (rates.isNotEmpty()) {
                        val parsedQuery = CurrencyConverter.parse(query, layout, rates.keys)
                        if (parsedQuery != null) {
                            val displayCurrencies = prefs.getSearchCurrencyList()
                            // R1: Pass adopted currency for chaining behavior
                            val results = CurrencyConverter.convert(parsedQuery, rates, displayCurrencies, adoptedCurrencyCode)
                            
                            // R2: Only update if this is still the current query
                            if (thisGeneration == currencyQueryGeneration) {
                                queryCurrencyResults = results
                            }
                        }
                    }
                    
                    // Update UI on main thread (only if still current)
                    if (thisGeneration == currencyQueryGeneration) {
                        if (testSynchronousUpdate) {
                            updateCurrencyRows()
                        } else {
                            post { updateCurrencyRows() }
                        }
                    }
                }
                is CurrencyRatesCache.RatesResult.Error -> {
                    currencyRatesAvailable = false
                    if (thisGeneration == currencyQueryGeneration) {
                        if (testSynchronousUpdate) {
                            updateCurrencyRows()
                        } else {
                            post { updateCurrencyRows() }
                        }
                    }
                }
            }
        }
    }

    private fun updateCurrencyRows() {
        currencyRowsContainer.removeAllViews()
        
        if (queryCurrencyResults.isEmpty()) {
            if (currencyRowsContainer.visibility == VISIBLE) clearNavSelection()
            currencyRowsContainer.visibility = GONE
            return
        }
        
        // Create a row for each conversion result
        for ((index, result) in queryCurrencyResults.withIndex()) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(2))
                setOnClickListener { acceptCurrencyResult(index) }
            }
            
            val text = TextView(context).apply {
                textSize = 14f
                setTextColor(resources.getColor(R.color.bb_text_primary, null))
                typeface = font
                this.text = CurrencyConverter.formatResult(result)
            }
            
            val icon = ImageView(context).apply {
                setImageResource(android.R.drawable.ic_menu_info_details)
                setPadding(dp(4), dp(4), dp(8), dp(4))
            }
            
            row.addView(text)
            row.addView(icon)
            currencyRowsContainer.addView(row)
        }
        
        // Add "rates as of" hint if we have results
        if (queryCurrencyResults.isNotEmpty() && currencyRatesTimestamp > 0) {
            val hintRow = TextView(context).apply {
                textSize = 11f
                setTextColor(resources.getColor(R.color.bb_text_secondary, null))
                typeface = font
                text = "Rates ${CurrencyConverter.formatRatesDate(currencyRatesTimestamp)}"
                setPadding(dp(4), 0, 0, dp(4))
            }
            currencyRowsContainer.addView(hintRow)
        }
        
        if (currencyRowsContainer.visibility != VISIBLE) {
            clearNavSelection()
        }
        currencyRowsContainer.visibility = VISIBLE
    }

    /**
     * Runs on every publish, so it stays cheap: when suggestions don't apply it only cancels;
     * otherwise it hands the query to [WebSuggestions], where a repeat of the same query is a no-op.
     */
    private fun updateWebSuggestions(results: List<LaunchableItem>) {
        val query = lastQuery.trim()
        if (aiSession.isActive || !WebSuggestions.shouldRequest(webSuggestionsEnabled, webSuggestionsAllowed, query,
                dialable = queryDialNumber != null, hasTextMatch = results.any(::matchesText))
        ) {
            clearWebSuggestions()
            return
        }
        webSuggestions.request(query)
    }

    private fun updateCommandRow() {
        val command = PlainWordsCommands.detect(lastQuery)
        currentCommand = command
        
        if (command == null) {
            if (commandRow.visibility == VISIBLE) clearNavSelection()
            commandRow.visibility = GONE
            return
        }
        
        if (commandRow.visibility != VISIBLE || commandText.text.toString() != command.displayText) {
            clearNavSelection()
        }
        commandText.text = command.displayText
        commandSecondary.text = if (command.command is PlainWordsCommands.Command.Note && prefs.notesDestinationApp == "printq") {
            "📝 Note → Printer"
        } else command.secondaryText
        commandSecondary.visibility = if (command.secondaryText != null) VISIBLE else GONE
        commandRow.visibility = VISIBLE
    }

    fun hasCommand(): Boolean = currentCommand != null

    fun activateCommand() {
        executeCommand()
    }

    /** Check if calculator/currency/dial is visible AND has valid result to activate 
     * AND was not just activated (to allow second Enter to search) */
    fun hasCalculatorOrCurrency(): Boolean {
        if (justActivatedResult) {
            // Just activated, let next Enter search instead
            return false
        }
        return when {
            dialRow.visibility == VISIBLE && currentDialDigits.isNotEmpty() -> true
            calculatorRow.visibility == VISIBLE && queryCalculatorResult != null -> true
            currencyRowsContainer.visibility == VISIBLE && queryCurrencyResults.isNotEmpty() -> true
            else -> false
        }
    }
    
    /** Clear the activation flag to allow future auto-activation */
    fun clearActivationFlag() {
        justActivatedResult = false
        justActivatedQuery = null
    }
    
    /** Check if there are any "real results" (apps, contacts, suggestions) that Enter should open.
     * Prioritizes app/contact results. Google suggestions only block calculator adoption when
     * there's no calculator row (prevents blocking chaining scenarios like "2+2" → "4+2"). */
    fun hasRealResults(): Boolean {
        // Always prioritize app/contact results
        if (resultsRecycler.visibility == VISIBLE && currentResults.isNotEmpty()) {
            return true
        }
        
        // Google suggestions block adoption ONLY if there's no calculator/currency row
        // (this allows chaining like "2+2" → "4+2" even when Google shows suggestions)
        if (suggestionsBox.visibility == VISIBLE) {
            val hasCalcOrCurrency = when {
                dialRow.visibility == VISIBLE && currentDialDigits.isNotEmpty() -> true
                calculatorRow.visibility == VISIBLE && queryCalculatorResult != null -> true
                currencyRowsContainer.visibility == VISIBLE && queryCurrencyResults.isNotEmpty() -> true
                else -> false
            }
            return !hasCalcOrCurrency
        }
        
        return false
    }

    fun activateCalculatorOrCurrency(): Boolean {
        // Activate first visible special row in priority order: dial, calculator, currency
        // Return true if activation succeeded
        return when {
            dialRow.visibility == VISIBLE && currentDialDigits.isNotEmpty() -> {
                dial(currentDialDigits)
                true
            }
            calculatorRow.visibility == VISIBLE && queryCalculatorResult != null -> {
                acceptCalculatorResult()
                true
            }
            currencyRowsContainer.visibility == VISIBLE && queryCurrencyResults.isNotEmpty() -> {
                acceptCurrencyResult(0)
                true
            }
            else -> false
        }
    }

    private fun executeCommand() {
        val command = currentCommand?.command ?: return
        when (command) {
            is PlainWordsCommands.Command.Timer -> {
                val intent = Intent(android.provider.AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(android.provider.AlarmClock.EXTRA_LENGTH, command.seconds)
                    putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    dismiss()
                } catch (e: Exception) {
                    Toast.makeText(context, "No clock app found", Toast.LENGTH_SHORT).show()
                }
            }
            is PlainWordsCommands.Command.ShowTimers -> {
                val intent = Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    dismiss()
                } catch (e: Exception) {
                    Toast.makeText(context, "No clock app found", Toast.LENGTH_SHORT).show()
                }
            }
            is PlainWordsCommands.Command.TimeZone -> {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Time", currentCommand?.displayText ?: ""))
                Toast.makeText(context, "Time copied to clipboard", Toast.LENGTH_SHORT).show()
            }
            is PlainWordsCommands.Command.Note -> sendNote(command.breaksAsNewlines)
        }
    }

    private fun sendNote(text: String) {
        val notesApp = prefs.notesDestinationApp
        val notesPhone = prefs.notesDestinationPhone
        
        when {
            notesPhone != null && notesPhone.isNotEmpty() -> {
                val url = "https://wa.me/$notesPhone?text=${Uri.encode(text)}"
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                        setPackage("com.whatsapp")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (e2: Exception) {
                        Toast.makeText(context, "WhatsApp not found", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            notesApp == "share" -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Save note to...").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            notesApp == "printq" -> return printNote(text)
            notesApp != null && notesApp.isNotEmpty() -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    setPackage(notesApp)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "App not found", Toast.LENGTH_SHORT).show()
                }
            }
            else -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    setPackage("com.google.android.keep")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    val fallback = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(fallback, "Save note to...").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        dismiss()
    }

    private fun printNote(text: String) {
        if (printqJob?.isActive == true) return
        val app = context.applicationContext
        val query = lastQuery
        printqJob = lifecycleOwner?.lifecycleScope?.launch {
            val result = withContext(Dispatchers.IO) { printqSender(text) }
            when (result) {
                is PrintqOutcome.Printed -> {
                    Toast.makeText(app, result.message, Toast.LENGTH_SHORT).show()
                    // Don't discard a different query typed while the request was in flight.
                    if (visibility == VISIBLE && lastQuery == query) dismiss()
                }
                is PrintqOutcome.Failed -> Toast.makeText(app, result.reason.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun matchesText(item: LaunchableItem): Boolean {
        val nq = queryNormalized
        if (nq.isEmpty()) return false
        val app = (item as? LaunchableItem.App)?.app
        val match = if (app != null) {
            SearchNormalizer.match(nq, null, app.normalizedLabel, app.normalizedWords, app.normalizedPackage)
        } else {
            val label = item.label.toString()
            SearchNormalizer.match(nq, null, SearchNormalizer.normalize(label), SearchNormalizer.words(label), "")
        }
        return match != SearchNormalizer.NO_MATCH
    }

    private fun showWebSuggestions(query: String, suggestions: List<String>) {
        if (visibility != VISIBLE || query != lastQuery.trim() || !webSuggestionsAllowed || queryDialNumber != null || aiSession.isActive ||
            currentResults.any(::matchesText)
        ) return
        clearNavSelection()
        suggestionsBox.removeAllViews()
        for (s in suggestions) suggestionsBox.addView(webSuggestionRow(s), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        suggestionsBox.visibility = if (suggestions.isEmpty()) GONE else VISIBLE
    }

    private fun clearWebSuggestions() {
        webSuggestions.cancel()
        if (suggestionsBox.visibility == VISIBLE) clearNavSelection()
        if (suggestionsBox.childCount > 0) suggestionsBox.removeAllViews()
        suggestionsBox.visibility = GONE
    }

    private fun webSuggestionRow(text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 15f
        setTextColor(resources.getColor(R.color.bb_text_primary, null))
        typeface = font
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(10), dp(8), dp(10))
        compoundDrawablePadding = dp(12)
        val icon = ContextCompat.getDrawable(context, android.R.drawable.ic_menu_search)?.mutate()?.apply {
            setTint(resources.getColor(R.color.bb_text_secondary, null))
            setBounds(0, 0, dp(20), dp(20))
        }
        setCompoundDrawables(icon, null, null, null)
        contentDescription = "Search Google for $text"
        isFocusable = true
        isClickable = true
        val outValue = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
        setBackgroundResource(outValue.resourceId)
        setOnClickListener { acceptWebSuggestion(text) }
    }

    private fun updateDialRow(dialDigits: String) {
        // Hide row if a command is present (commands take precedence)
        if (currentCommand != null) {
            if (dialRow.visibility == VISIBLE) clearNavSelection()
            dialRow.visibility = GONE
            return
        }
        if (dialDigits.isEmpty()) {
            if (dialRow.visibility == VISIBLE) clearNavSelection()
            dialRow.visibility = GONE
            return
        }
        if (dialRow.visibility != VISIBLE || dialDigits != currentDialDigits) clearNavSelection()
        dialRow.visibility = VISIBLE
        // setText always requests a layout, so skip it when the digits didn't change.
        if (dialDigits != currentDialDigits) {
            currentDialDigits = dialDigits
            dialText.text = "${context.getString(R.string.dial_prefix)} $dialDigits"
        }
    }

    private fun matchesBuiltIn(entry: IndexedItem, nq: String, digits: String?): Boolean {
        if (nq.isEmpty() && digits == null) return true
        if (nq.isNotEmpty() && entry.normalizedLabel.contains(nq)) return true
        if (nq.isNotEmpty() && SearchNormalizer.matchesPrefixPerWord(nq, entry.words)) return true
        for (alias in entry.aliases) {
            if (nq.isNotEmpty() && alias.contains(nq)) return true
            if (digits != null && alias.contains(digits)) return true
        }
        return digits != null && entry.normalizedLabel.contains(digits)
    }

    private fun contactStillMatches(contact: LaunchableItem.Contact, nq: String, digits: String?): Boolean {
        if (nq.isNotEmpty() && SearchNormalizer.normalize(contact.displayName.toString()).startsWith(nq)) return true
        return digits != null && contact.phoneNumbers.any { number -> number.filter { it in '0'..'9' }.contains(digits) }
    }

    private fun handleAtContactSearch(contactQuery: String) {
        dialRow.visibility = GONE
        calculatorRow.visibility = GONE
        currencyRowsContainer.visibility = GONE
        if (contactQuery.isEmpty()) {
            ContactSearchHelper.cancel()
            shownContacts = emptyList()
            publish(emptyList())
            return
        }
        val snapshotQuery = lastQuery
        val layout = dialerLayoutProvider().coerceIn(0, 1)
        val dialDigits = convertToDialDigits(contactQuery, layout)
        val dialDigitsForContact = dialDigits.filter { it in '0'..'9' }.takeIf { it.isNotEmpty() }
        val carried = shownContacts.filter {
            contactStillMatches(it, SearchNormalizer.normalize(contactQuery), dialDigitsForContact)
        }
        shownContacts = carried
        publish(carried)
        ContactSearchHelper.searchAsync(
            context,
            contactQuery,
            dialDigitsForContact,
            contactIcon(),
            enabled = true,
            sourceFilter = contactSourceProvider()
        ) { contactResults ->
            if (lastQuery != snapshotQuery) return@searchAsync
            shownContacts = contactResults
            publish(contactResults)
        }
    }

    private fun handleCommandSearch(commandQuery: String) {
        dialRow.visibility = GONE
        calculatorRow.visibility = GONE
        currencyRowsContainer.visibility = GONE
        shownContacts = emptyList()
        val commands = commandsProvider?.invoke() ?: emptyList()
        val icon = commandIcon()
        val q = NON_COMMAND_CHARS.replace(commandQuery.trim().lowercase(), "")
        val filtered = if (q.isEmpty()) {
            commands
        } else {
            commands.filter { cmd ->
                NON_COMMAND_CHARS.replace(cmd.name.lowercase(), "").contains(q)
            }
        }
        val items = filtered.map { cmd ->
            LaunchableItem.SearchCommand(
                commandName = cmd.name,
                actionType = cmd.actionType,
                actionPackage = cmd.actionPackage,
                intentUri = cmd.intentUri,
                actionName = cmd.actionName,
                icon = icon
            )
        }
        publish(items)
    }

    /**
     * Keypad digits for matching app labels and contact numbers by digits (e.g. "zw0" finds
     * "710 Launcher"). Never shown or dialled: the dial row and Enter use [DialNumber.dialable].
     *
     * Converts search query to dial digits using the selected layout.
     * Layout 0 = Qwerty: w→1, e→2, r→3, s→4, d→5, f→6, z→7, x→8, c→9; a→*, q→#, o→+; digits and +*# pass through.
     * Layout 1 = T9: abc→2, def→3, ghi→4, jkl→5, mno→6, pqrs→7, tuv→8, wxyz→9; 0/space→0, . or 1→1; digits and +*# pass through.
     */
    private fun convertToDialDigits(query: String, layout: Int): String {
        if (query.isEmpty()) return ""
        // If the user has typed a space, treat the query as normal text only
        // and stop generating dial digits / dialer suggestions.
        if (query.any { it.isWhitespace() }) return ""
        val sb = StringBuilder()
        when (layout) {
            1 -> { // T9
                for (ch in query) {
                    when (ch) {
                        '+', '*', '#' -> sb.append(ch)
                        in '0'..'9' -> sb.append(ch)
                        ' ', '\u00A0' -> sb.append('0')
                        '.' -> sb.append('1')
                        in 'a'..'z' -> sb.append(t9LetterToDigit(ch))
                        in 'A'..'Z' -> sb.append(t9LetterToDigit(ch.lowercaseChar()))
                        else -> { /* skip */ }
                    }
                }
            }
            else -> { // 0 = Qwerty (a→*, q→#, o→+; w/e/r/s/d/f/z/x/c→1–9)
                for (ch in query) {
                    when (ch) {
                        '+', '*', '#' -> sb.append(ch)
                        in '0'..'9' -> sb.append(ch)
                        else -> DialNumber.keypadChar(ch, DialNumber.LAYOUT_QWERTY)?.let { sb.append(it) }
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun t9LetterToDigit(c: Char): Char = when (c) {
        in "abc" -> '2'; in "def" -> '3'; in "ghi" -> '4'; in "jkl" -> '5'
        in "mno" -> '6'; in "pqrs" -> '7'; in "tuv" -> '8'; in "wxyz" -> '9'
        else -> '0'
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            dismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    fun applyOpacity(alpha: Int) {
        updateBackground(alpha)
    }

    private fun updateBackground(alpha: Int = prefs.searchOverlayAlpha) {
        val color = if (prefs.searchOverlayUseDefaultBackground) {
            Color.argb(alpha, 0, 0, 0)
        } else {
            val c = prefs.searchOverlayCustomBackgroundColor
            Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
        }
        setBackgroundColor(color)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    
    // --- Voice Dictation ---
    
    private var voiceDictationHelper: VoiceDictationHelper? = null
    internal var voiceIsOwner = false  // Internal for testing
    private var lastVoiceResult = ""
    private var voiceTypedPrefix = ""  // Text typed before voice started
    private var updatingFromVoice = false
    // Activation gesture state: reject IME commit from hold-0 gesture, not genuine edits
    private var activationGestureCommitExpected = false
    private var activationExpectedPrefix = ""
    
    // For testing: allows injection of fake SpeechRecognizer
    internal var speechRecognizerFactory: SpeechRecognizerFactory = DefaultSpeechRecognizerFactory()
    
    /**
     * Starts voice dictation if available and permission granted. Returns false if voice is not available
     * or permission denied. Partial results update the search field in real-time.
     * No visual indicator - the live transcribed text IS the feedback.
     */
    fun startVoiceDictation(restoredPrefix: String? = null): Boolean {
        addVoiceDiagnostic("startVoiceDictation called, visibility=${if (visibility == VISIBLE) "VISIBLE" else "GONE"}, hasRestoredPrefix=${restoredPrefix != null}")
        if (visibility != VISIBLE) return false
        
        // Check if already listening
        if (voiceDictationHelper?.isListening == true) {
            addVoiceDiagnostic("Already listening, returning true")
            return true
        }
        
        // Handle prefix preservation for hold-0 gesture
        if (restoredPrefix != null) {
            // User held 0 to activate. The saved prefix is from keyDown time.
            // But user might have typed DURING the hold (before activation).
            // Check if current field has more content than saved prefix.
            val currentQuery = lastQuery
            if (currentQuery.length > restoredPrefix.length && currentQuery.startsWith(restoredPrefix)) {
                // User typed during hold - preserve the additional text as prefix
                voiceTypedPrefix = currentQuery
                addVoiceDiagnostic("Preserving text typed during hold: len=${currentQuery.length} (saved was ${restoredPrefix.length})")
            } else {
                // Restore saved prefix (removes any late IME commits)
                updatingFromVoice = true
                try {
                    onUpdateSearchText?.invoke(restoredPrefix)
                    voiceTypedPrefix = restoredPrefix
                    addVoiceDiagnostic("Restored prefix: len=${restoredPrefix.length}")
                } finally {
                    updatingFromVoice = false
                }
            }
        } else {
            // Save current typed text as prefix before voice starts
            voiceTypedPrefix = lastQuery
            addVoiceDiagnostic("Saved prefix: len=${voiceTypedPrefix.length}")
        }
        
        // Create helper if needed (reused across sessions for performance)
        if (voiceDictationHelper == null) {
            voiceDictationHelper = VoiceDictationHelper(
                context = context,
                onPartialResult = { text -> handleVoicePartialResult(text) },
                onFinalResult = { text -> handleVoiceFinalResult(text) },
                onError = { error -> handleVoiceError(error) },
                onEndOfSpeechCallback = { handleVoiceEndOfSpeech() },
                recognizerFactory = speechRecognizerFactory
            )
        }
        
        val started = voiceDictationHelper?.startListening() ?: false
        addVoiceDiagnostic("startListening returned: $started")
        if (started) {
            voiceIsOwner = true
            lastVoiceResult = ""
            // Show voice progress indicator
            showProgressForVoice()
            // Expect potential IME commit from activation gesture (hold-0)
            // Will reject first change if it's appending single '0', but allow genuine edits
            activationGestureCommitExpected = true
            activationExpectedPrefix = voiceTypedPrefix
            addVoiceDiagnostic("Voice is now owner, expecting activation commit, prefix len=${activationExpectedPrefix.length}")
        } else {
            // Failed to start - ensure progress is hidden
            hideProgressForVoice()
        }
        return started
    }
    
    /**
     * Stops voice dictation and keeps the current transcribed text.
     */
    fun stopVoiceDictation() {
        voiceDictationHelper?.stopListening()
        voiceIsOwner = false
        voiceTypedPrefix = ""
        hideProgressForVoice()
    }
    
    /**
     * Cancels voice dictation. Does not restore original query since typing may have happened.
     */
    fun cancelVoiceDictation() {
        voiceDictationHelper?.cancelListening()
        voiceIsOwner = false
        lastVoiceResult = ""
        voiceTypedPrefix = ""
        hideProgressForVoice()
    }
    
    /**
     * Called when user types manually - cancels voice ownership so late results don't overwrite.
     * Ignores programmatic updates (from voice itself).
     * Rejects ONLY the first IME commit from activation gesture, treating subsequent edits as genuine.
     *
     * @param currentFieldText The current text in the search field after this change
     * @param fromPhysicalKey True if this edit is from a physical key event (not IME commitText)
     */
    internal fun onManualEdit(currentFieldText: String, fromPhysicalKey: Boolean = false) {
        if (updatingFromVoice) return
        
        // Check if this is the FIRST edit after activation (potential activation gesture commit)
        if (activationGestureCommitExpected) {
            activationGestureCommitExpected = false  // Clear flag immediately - only check once
            
            val expectedActivationText = activationExpectedPrefix + "0"
            
            // Physical key events are genuine user actions, never reject them
            if (!fromPhysicalKey && currentFieldText == expectedActivationText) {
                // This is likely the IME commit from hold-0 gesture - reject it
                addVoiceDiagnostic("Activation gesture '0' commit detected and rejected (fieldLen=${currentFieldText.length}, expectedLen=${expectedActivationText.length}, match=true)")
                // Remove the activation '0'
                updatingFromVoice = true
                try {
                    onUpdateSearchText?.invoke(activationExpectedPrefix)
                } finally {
                    updatingFromVoice = false
                }
                return
            } else {
                // First edit but not the activation commit, OR physical key - this is a genuine edit, cancel voice
                val reason = if (fromPhysicalKey) "physical key" else "field mismatch"
                addVoiceDiagnostic("First edit after activation is genuine ($reason, fieldLen=${currentFieldText.length}, expectedLen=${expectedActivationText.length}, match=${currentFieldText == expectedActivationText}), canceling voice")
                // Fall through to cancel voice
            }
        }
        
        if (voiceIsOwner) {
            addVoiceDiagnostic("Manual edit detected, canceling voice ownership")
            voiceIsOwner = false
            voiceDictationHelper?.stopListening()
            hideProgressForVoice()
        }
    }
    
    private fun handleVoiceEndOfSpeech() {
        addVoiceDiagnostic("handleVoiceEndOfSpeech: visibility=${if (visibility == VISIBLE) "VISIBLE" else "GONE"}, voiceIsOwner=$voiceIsOwner")
        // Hide progress indicator when listening stops, but keep voice ownership for final results
        hideProgressForVoice()
    }
    
    private fun handleVoicePartialResult(text: String) {
        addVoiceDiagnostic("handleVoicePartialResult: len=${text.length}, visibility=${if (visibility == VISIBLE) "VISIBLE" else "GONE"}, voiceIsOwner=$voiceIsOwner, unchanged=${text == lastVoiceResult}")
        // Ignore if search closed, voice lost ownership, or result unchanged
        if (visibility != VISIBLE || !voiceIsOwner || text == lastVoiceResult) {
            addVoiceDiagnostic("Partial result ignored")
            return
        }
        
        lastVoiceResult = text
        // Append voice text to saved prefix, update field via callback
        // TextWatcher will call applyQuery, so don't call it here (avoids duplicate)
        updatingFromVoice = true
        try {
            val combinedText = voiceTypedPrefix + text
            addVoiceDiagnostic("Updating field: prefixLen=${voiceTypedPrefix.length}, totalLen=${combinedText.length}")
            onUpdateSearchText?.invoke(combinedText)
        } finally {
            updatingFromVoice = false
        }
    }
    
    private fun handleVoiceFinalResult(text: String) {
        addVoiceDiagnostic("handleVoiceFinalResult: len=${text.length}, visibility=${if (visibility == VISIBLE) "VISIBLE" else "GONE"}, voiceIsOwner=$voiceIsOwner")
        // Ignore if search closed or voice lost ownership
        if (visibility != VISIBLE || !voiceIsOwner) {
            addVoiceDiagnostic("Final result ignored")
            return
        }
        
        lastVoiceResult = text
        voiceIsOwner = false
        // Hide progress indicator unconditionally (terminal result cleanup)
        // onEndOfSpeech normally hides it first, but Android doesn't guarantee that callback order
        hideProgressForVoice()
        // Append voice text to saved prefix, update field via callback
        // TextWatcher will call applyQuery, so don't call it here (avoids duplicate)
        updatingFromVoice = true
        try {
            val combinedText = voiceTypedPrefix + text
            addVoiceDiagnostic("Final: prefixLen=${voiceTypedPrefix.length}, totalLen=${combinedText.length}")
            onUpdateSearchText?.invoke(combinedText)
        } finally {
            updatingFromVoice = false
        }
    }
    
    private fun handleVoiceError(error: String) {
        voiceIsOwner = false
        lastVoiceResult = ""
        voiceTypedPrefix = ""
        hideProgressForVoice()
        // Only show error for permission/availability issues, not timeouts
        if (error.isNotEmpty()) {
            android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    
    internal fun cleanupVoiceDictation() {
        voiceDictationHelper?.destroy()
        voiceDictationHelper = null
        voiceIsOwner = false
        lastVoiceResult = ""
    }
}

/**
 * Helper class that manages Android SpeechRecognizer lifecycle for voice dictation.
 * Handles permission requests, recognizer availability, partial/final results, and errors.
 * Recognizer instance is reused across listening sessions for performance.
 * Session ID prevents callbacks from previous sessions.
 */
/**
 * Wrapper interface for SpeechRecognizer operations.
 * Allows injection of test doubles for unit testing.
 */
interface SpeechRecognizerWrapper {
    fun setRecognitionListener(listener: android.speech.RecognitionListener?)
    fun startListening(intent: android.content.Intent)
    fun stopListening()
    fun cancel()
    fun destroy()
}

/**
 * Production wrapper using real Android SpeechRecognizer.
 */
private class RealSpeechRecognizerWrapper(
    private val recognizer: android.speech.SpeechRecognizer
) : SpeechRecognizerWrapper {
    override fun setRecognitionListener(listener: android.speech.RecognitionListener?) {
        recognizer.setRecognitionListener(listener)
    }
    
    override fun startListening(intent: android.content.Intent) {
        recognizer.startListening(intent)
    }
    
    override fun stopListening() {
        recognizer.stopListening()
    }
    
    override fun cancel() {
        recognizer.cancel()
    }
    
    override fun destroy() {
        recognizer.destroy()
    }
}

/**
 * Factory interface for creating SpeechRecognizer instances.
 * Allows injection of test doubles for unit testing.
 */
interface SpeechRecognizerFactory {
    fun createRecognizer(context: Context): SpeechRecognizerWrapper?
    fun isRecognitionAvailable(context: Context): Boolean
}

/**
 * Default production implementation using Android system SpeechRecognizer.
 */
private class DefaultSpeechRecognizerFactory : SpeechRecognizerFactory {
    override fun createRecognizer(context: Context): SpeechRecognizerWrapper? {
        val recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(context)
        return recognizer?.let { RealSpeechRecognizerWrapper(it) }
    }
    
    override fun isRecognitionAvailable(context: Context): Boolean =
        android.speech.SpeechRecognizer.isRecognitionAvailable(context)
}

private class VoiceDictationHelper(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onEndOfSpeechCallback: () -> Unit,
    private val recognizerFactory: SpeechRecognizerFactory = DefaultSpeechRecognizerFactory()
) {
    private var speechRecognizer: SpeechRecognizerWrapper? = null
    private var recognizerAvailable = false
    private var sessionId = 0
    var isListening = false
        private set
    
    init {
        recognizerAvailable = recognizerFactory.isRecognitionAvailable(context)
    }
    
    fun startListening(): Boolean {
        // Check if recognition is available
        if (!recognizerAvailable) {
            onError(context.getString(R.string.voice_not_available))
            return false
        }
        
        // Check microphone permission (Android 6.0+)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val permission = android.Manifest.permission.RECORD_AUDIO
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, permission) 
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                // Request permission from activity
                val activity = context as? android.app.Activity
                if (activity != null) {
                    androidx.core.app.ActivityCompat.requestPermissions(activity, arrayOf(permission), REQUEST_CODE_RECORD_AUDIO)
                } else {
                    onError(context.getString(R.string.voice_permission_denied))
                }
                return false
            }
        }
        
        // Increment session ID to invalidate any pending callbacks
        sessionId++
        val currentSession = sessionId
        
        // Create recognizer once and reuse for performance
        // This MUST be called on the main thread per Android SpeechRecognizer requirements
        if (speechRecognizer == null) {
            try {
                speechRecognizer = recognizerFactory.createRecognizer(context)
                if (speechRecognizer == null) {
                    onError(context.getString(R.string.voice_not_available))
                    return false
                }
            } catch (e: Exception) {
                onError(context.getString(R.string.voice_error))
                return false
            }
        }
        
        // Set listener with current session ID
        speechRecognizer?.setRecognitionListener(createRecognitionListener(currentSession))
        
        // Start listening (must be on main thread)
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, 
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Use system default language, prefer network for better accuracy
            putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
        
        try {
            speechRecognizer?.startListening(intent)
            isListening = true
            return true
        } catch (e: Exception) {
            onError(context.getString(R.string.voice_error))
            return false
        }
    }
    
    fun stopListening() {
        if (!isListening) return
        // Increment session to invalidate callbacks
        sessionId++
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            // Ignore errors on stop
        }
        isListening = false
    }
    
    fun cancelListening() {
        if (!isListening) return
        // Increment session to invalidate callbacks
        sessionId++
        try {
            speechRecognizer?.cancel()  // Cancel immediately without waiting for final result
        } catch (e: Exception) {
            // Ignore errors on cancel
        }
        isListening = false
    }
    
    fun destroy() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            // Ignore errors on destroy
        }
        speechRecognizer = null
        isListening = false
    }
    
    private fun createRecognitionListener(expectedSession: Int) = object : android.speech.RecognitionListener {
        override fun onReadyForSpeech(params: android.os.Bundle?) {
            addVoiceDiagnostic("Ready for speech, session=$expectedSession")
        }
        
        override fun onBeginningOfSpeech() {
            addVoiceDiagnostic("Speech started")
        }
        
        override fun onRmsChanged(rmsdB: Float) {}
        
        override fun onBufferReceived(buffer: ByteArray?) {}
        
        override fun onEndOfSpeech() {
            // Check session validity - ignore callbacks from old sessions
            if (sessionId != expectedSession) {
                addVoiceDiagnostic("End-of-speech from old session (expected=$expectedSession, current=$sessionId)")
                return
            }
            addVoiceDiagnostic("Speech ended")
            // Notify that listening has stopped (for UI feedback) but keep ownership for final results
            onEndOfSpeechCallback()
            // Don't clear isListening yet - wait for results/error
        }
        
        override fun onError(error: Int) {
            // Check session validity - ignore callbacks from old sessions
            if (sessionId != expectedSession) {
                addVoiceDiagnostic("Error from old session: $error (expected=$expectedSession, current=$sessionId)")
                return
            }
            
            isListening = false
            
            // Log all errors for diagnostics
            val errorName = when (error) {
                android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "INSUFFICIENT_PERMISSIONS"
                android.speech.SpeechRecognizer.ERROR_AUDIO -> "AUDIO"
                android.speech.SpeechRecognizer.ERROR_NETWORK -> "NETWORK"
                android.speech.SpeechRecognizer.ERROR_SERVER -> "SERVER"
                android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RECOGNIZER_BUSY"
                android.speech.SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
                android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
                android.speech.SpeechRecognizer.ERROR_CLIENT -> "CLIENT"
                android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT"
                else -> "UNKNOWN($error)"
            }
            addVoiceDiagnostic("Error: $errorName")
            
            // Only report user-facing errors, not normal flow like timeout or no match
            val errorMessage = when (error) {
                android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> context.getString(R.string.voice_permission_denied)
                android.speech.SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                android.speech.SpeechRecognizer.ERROR_NETWORK -> "Network error. Check internet connection."
                android.speech.SpeechRecognizer.ERROR_SERVER -> "Speech service error. Try again."
                android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer busy. Try again."
                // Normal flow - don't show errors but give helpful hint
                android.speech.SpeechRecognizer.ERROR_NO_MATCH -> {
                    addVoiceDiagnostic("No speech recognized - user may need to speak louder/clearer")
                    "No speech recognized. Try speaking clearly."
                }
                android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    addVoiceDiagnostic("Speech timeout - waiting for user to speak")
                    ""  // Don't show error for timeout (user just didn't speak)
                }
                android.speech.SpeechRecognizer.ERROR_CLIENT,
                android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> ""
                else -> ""
            }
            
            onError(errorMessage)
        }
        
        override fun onResults(results: android.os.Bundle?) {
            // Check session validity - ignore callbacks from old sessions
            if (sessionId != expectedSession) {
                addVoiceDiagnostic("Final results from old session (expected=$expectedSession, current=$sessionId)")
                return
            }
            
            isListening = false
            
            val matches = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
            addVoiceDiagnostic("Final results: matches=${matches?.size ?: 0}, hasText=${!matches.isNullOrEmpty()}")
            val bestMatch = matches?.firstOrNull()
            if (bestMatch != null && bestMatch.isNotEmpty()) {
                onFinalResult(bestMatch)
            } else {
                addVoiceDiagnostic("Final result empty - no transcription")
            }
        }
        
        override fun onPartialResults(partialResults: android.os.Bundle?) {
            // Check session validity - ignore callbacks from old sessions
            if (sessionId != expectedSession) {
                addVoiceDiagnostic("Partial results from old session (expected=$expectedSession, current=$sessionId)")
                return
            }
            
            // Partial results arrive during speech - feed to search for live updates
            val matches = partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
            addVoiceDiagnostic("Partial results: matches=${matches?.size ?: 0}, hasText=${!matches.isNullOrEmpty()}")
            val bestMatch = matches?.firstOrNull()
            if (bestMatch != null && bestMatch.isNotEmpty()) {
                onPartialResult(bestMatch)
            }
        }
        
        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
    }
    
    companion object {
        private const val REQUEST_CODE_RECORD_AUDIO = 1001
    }
}
