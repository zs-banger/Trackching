package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.key
import app.trackching.db.TrackchingDatabase
import app.trackching.db.Txn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import trackching.shared.generated.resources.Res
import trackching.shared.generated.resources.ic_categories
import trackching.shared.generated.resources.ic_chart
import trackching.shared.generated.resources.ic_events
import trackching.shared.generated.resources.ic_eye
import trackching.shared.generated.resources.ic_eye_off
import trackching.shared.generated.resources.ic_home
import trackching.shared.generated.resources.ic_ious
import trackching.shared.generated.resources.ic_settings
import trackching.shared.generated.resources.ic_transactions
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The 5 bottom tabs. */
enum class Tab(
    val label: String,
    val icon: DrawableResource,
    val addLabel: String,
    val enabled: Boolean = true,
) {
    Home("Home", Res.drawable.ic_home, "New transaction"),
    Transactions("Transactions", Res.drawable.ic_transactions, "New transaction"),
    Events("Events", Res.drawable.ic_events, "New event"),
    Categories("Categories", Res.drawable.ic_categories, "New category"),
    Ious("IOUs", Res.drawable.ic_ious, "New IOU"),
}

/** The app: setup on first launch, the tabs after that. */
@OptIn(ExperimentalTime::class)
@Composable
fun AppShell(
    database: TrackchingDatabase,
    version: String = "",
    opening: ReminderTarget? = null,   // a tapped reminder (P3-11)
    onOpened: () -> Unit = {},
    devTools: Boolean = false,         // P5-3: the Dev app's sample data button. Never on in the release app
    onLockedBack: () -> Unit = {},     // Back on the lock screen: leave the app, as before Phase 5 audit #1
) {
    val ledger = remember(database) { Ledger(database) }
    var setupDone by remember(ledger) { mutableStateOf(ledger.setupDone()) }
    var theme by remember(ledger) { mutableStateOf(ledger.theme()) }
    var generation by remember { mutableStateOf(0) }
    var justRestored by remember { mutableStateOf(false) }

    // P6-13: a restore can bring Reminders switches back on, so the daily check is started right after it.
    val reminders = rememberReminderControl()

    // P5-1: the app lock. Only when the phone still has a lock to ask for, so nobody is locked out.
    val appLock = rememberAppLock()
    fun lockNeeded() = ledger.appLockOn() && appLock.available()
    var locked by rememberSaveable { mutableStateOf(setupDone && lockNeeded()) }
    var leftAt by rememberSaveable { mutableStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftAt = Clock.System.now().toEpochMilliseconds() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (lockOnReturn(leftAt, Clock.System.now().toEpochMilliseconds()) && setupDone && lockNeeded()) {
            locked = true
            justRestored = false // "Restored" was already said
        }
        leftAt = 0L
    }

    // P6-8: at most once a day, only when Check for updates is on, never in the Dev app.
    // A failed check stays quiet and isn't remembered, so the next open tries again.
    LaunchedEffect(ledger) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (updatesSupported && !devTools && ledger.updatesOn() && updateCheckDue(ledger.lastUpdateCheck(), now)) {
            checkForUpdate(ledger, version, now)
        }
    }

    TrackchingTheme(theme) {
        HideFromRecents(setupDone && ledger.appLockOn()) // audit #2: read again after a restore or erase
        if (setupDone) {
            // Audit #1: the app stays underneath the lock screen, so the open tab, pages and sheet are still there
            // after unlocking. TalkBack can't reach it, and sheets and dialogs wait (LocalAppLocked).
            val focus = LocalFocusManager.current
            LaunchedEffect(locked) { if (locked) focus.clearFocus(force = true) }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
                    CompositionLocalProvider(LocalAppLocked provides locked) {
                        key(generation) {
                            MainShell(
                                ledger,
                                version = version,
                                devTools = devTools,
                                theme = theme,
                                onTheme = { theme = it; ledger.setTheme(it) },
                                onErased = { theme = ThemeChoice.Dark; justRestored = false; setupDone = false },
                                onRestored = {
                                    theme = ledger.theme()
                                    justRestored = true
                                    setupDone = ledger.setupDone()
                                    generation++
                                    reminders.schedule(ledger.anyReminderOn()) // P6-13: now, not on the next start
                                },
                                justRestored = justRestored,
                                opening = opening,
                                onOpened = onOpened,
                            )
                        }
                    }
                }
                if (locked) {
                    PlatformBackHandler(enabled = true) { onLockedBack() } // composed last, so it goes first
                    LockScreen(onUnlock = {
                        if (!lockNeeded()) locked = false
                        else appLock.unlock { ok -> if (ok) locked = false }
                    })
                }
            }
        } else {
            SetupScreen(
                ledger,
                onDone = { justRestored = false; setupDone = true },
                onRestored = {
                    theme = ledger.theme()
                    justRestored = true
                    setupDone = true
                    reminders.schedule(ledger.anyReminderOn()) // P6-13: now, not on the next start
                },
            )
        }
    }
}

@OptIn(ExperimentalTime::class)
@Composable
private fun MainShell(
    ledger: Ledger,
    version: String,
    devTools: Boolean,
    theme: ThemeChoice,
    onTheme: (ThemeChoice) -> Unit,
    onErased: () -> Unit,
    onRestored: () -> Unit,
    justRestored: Boolean,
    opening: ReminderTarget?,
    onOpened: () -> Unit,
) {
    val c = TrackchingTheme.colors
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var pages by remember { mutableStateOf(listOf<Page>()) }
    fun back() { pages = pages.dropLast(1) }
    fun open(page: Page) { pages = pages + page }

    PlatformBackHandler(enabled = pages.isNotEmpty() && !LocalAppLocked.current) { back() }
    var hidden by remember(ledger) { mutableStateOf(ledger.amountsHidden()) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Once per MainShell: right after a restore, say so.
    LaunchedEffect(Unit) {
        if (justRestored) snackbar.showSnackbar("Restored from your backup file")
    }
    var adding by remember { mutableStateOf(false) }
    var addingCategory by remember { mutableStateOf(false) }
    var addingEvent by remember { mutableStateOf(false) }
    var newEventKind by remember { mutableStateOf<EventKind?>(null) } // P7-13: from an empty box, skips the choice
    var editing by remember { mutableStateOf<Txn?>(null) }
    var editingEvent by remember { mutableStateOf<EventRow?>(null) }
    var runSheet by remember { mutableStateOf<RunSheetFor?>(null) } // new or changed dates of an occasional event (P3-19, P3-20)
    var managingAccounts by remember { mutableStateOf(false) }
    var checkingIn by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) } // the REPORTS sheet (P4-8)
    var iouReporting by remember { mutableStateOf(false) } // the IOU REPORTS sheet (v59)
    var screenReporting by remember { mutableStateOf<Tab?>(null) } // REPORTS on Events or Categories (P7-9, P7-10)
    val today = rememberToday() // audit #5: moves on at midnight and when the app comes back
    val dueCount by remember(ledger, today) { ledger.dueCount(today) }.collectAsState(initial = 0)
    val overdue by remember(ledger, today) { ledger.overdueCount(today) }.collectAsState(initial = 0)
    var newIou by remember { mutableStateOf<IouKind?>(null) }   // New IOU, starting on this kind (P3-8)
    var editingIou by remember { mutableStateOf<Long?>(null) }  // Edit IOU: its id (P3-8)
    var payingIou by remember { mutableStateOf<Long?>(null) }   // Record payment / Payment received / Hand back (P3-9)
    // Once per app start, and again on a new day: anything due opens the check-in.
    LaunchedEffect(today) {
        if (ledger.dueRepeats(today).isNotEmpty() || ledger.dueInstallments(today).isNotEmpty() || ledger.dueCardPayments(today).isNotEmpty()) {
            checkingIn = true
        }
    }

    // P3-11: a tapped reminder opens the IOUs tab, the check-in, or Settings.
    LaunchedEffect(opening) {
        when (opening ?: return@LaunchedEffect) {
            ReminderTarget.Ious -> { pages = emptyList(); tab = Tab.Ious }
            ReminderTarget.CheckIn -> checkingIn = true
            ReminderTarget.Settings -> pages = listOf(Page.Settings)
        }
        onOpened()
    }

    // One place for every "… · Undo" message: shows it for 5 seconds, runs onUndo if tapped.
    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(5_000) {
                snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Indefinite)
            }
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }
    // P4-22: once per app start and each new day, the daily interest of the days since it was last saved.
    LaunchedEffect(today) {
        val saved = ledger.creditInterest(today, TimeZone.currentSystemDefault())
        if (saved.txnIds.isNotEmpty()) {
            val amount = masked(formatAmount(saved.centavos, AmountKind.Transfer), hidden)
            showUndo(interestSavedMessage(saved.days, amount)) { ledger.undoInterest(saved) }
        }
    }
    // P4-9: a swipe in Transactions. Linked ones stay, with the Edit sheet's message; the row springs back.
    fun swipeDelete(id: Long): Boolean {
        ledger.linkedTo(id)?.let { why ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(why)
            }
            return false
        }
        val deleted = ledger.delete(id) ?: return false
        showUndo("Deleted") { ledger.restore(deleted) }
        return true
    }

    CompositionLocalProvider(LocalAmountsHidden provides hidden) {
        Scaffold(
            topBar = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Wordmark(Modifier.weight(1f))
                    // P4-8, v59: Reports on Transactions (things waiting for an OK), IOUs (overdue),
                    // and Events and Categories (P7-9, P7-10).
                    val reportsBadge = when (tab) {
                        Tab.Ious -> overdue
                        Tab.Transactions -> dueCount
                        else -> 0
                    }
                    if (tab != Tab.Home && pages.isEmpty()) {
                        IconButton(onClick = {
                            when (tab) {
                                Tab.Ious -> iouReporting = true
                                Tab.Transactions -> reporting = true
                                else -> screenReporting = tab
                            }
                        }) {
                            BadgedBox(badge = { if (reportsBadge > 0) Badge(Modifier.clearAndSetSemantics {}) { Text("$reportsBadge") } }) {
                                Icon(
                                    painterResource(Res.drawable.ic_chart),
                                    contentDescription = when {
                                        reportsBadge == 0 -> "Reports"
                                        tab == Tab.Ious -> "Reports, $reportsBadge overdue"
                                        else -> "Reports, $reportsBadge waiting"
                                    },
                                    tint = c.orangeInk,
                                )
                            }
                        }
                    }
                    IconButton(onClick = {
                        hidden = !hidden
                        ledger.setAmountsHidden(hidden)
                    }) {
                        Icon(
                            painterResource(if (hidden) Res.drawable.ic_eye_off else Res.drawable.ic_eye),
                            contentDescription = if (hidden) "Show amounts" else "Hide amounts",
                            tint = c.orangeInk,
                        )
                    }
                    if (pages.lastOrNull() != Page.Settings) {
                        IconButton(onClick = { open(Page.Settings) }) {
                            Icon(painterResource(Res.drawable.ic_settings), contentDescription = "Settings", tint = c.orangeInk)
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        val selected = t == tab
                        NavigationBarItem(
                            selected = selected,
                            // P4-4: the selected tab is a solid blue sticker with an orange edge.
                            modifier = if (selected) {
                                Modifier
                                    .padding(start = 2.dp, top = 6.dp, end = 6.dp, bottom = 9.dp)
                                    .offsetShadow(c.orange, x = 4.dp, y = 3.dp)
                                    .background(c.blue)
                            } else {
                                Modifier
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.onBlue,
                                selectedTextColor = c.onBlue,
                                indicatorColor = Color.Transparent, // no Material pill; the block is the highlight
                                unselectedIconColor = c.ink2,
                                unselectedTextColor = c.ink2,
                            ),
                            onClick = {
                                snackbar.currentSnackbarData?.dismiss() // an Undo belongs to the tab it came from
                                tab = t
                                pages = emptyList()
                            },
                            enabled = t.enabled,
                            icon = {
                                BadgedBox(badge = {
                                    // P5-2: TalkBack says "Transactions, 3 waiting", not just "3".
                                    if (t == Tab.Transactions && dueCount > 0) Badge(Modifier.clearAndSetSemantics { contentDescription = "$dueCount waiting" }) { Text("$dueCount") }
                                    if (t == Tab.Ious && overdue > 0) Badge(Modifier.clearAndSetSemantics { contentDescription = "$overdue overdue" }) { Text("$overdue") }
                                }) {
                                    Icon(painterResource(t.icon), contentDescription = null)
                                }
                            },
                            label = { Text(t.label, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
            },
            floatingActionButton = {
                // What it opens per tab is wired up in P1-4, P1-8, P1-11 and P1-14.
                OffsetBlock(
                    Modifier.clickable(role = Role.Button) {
                        when (tab) {
                            Tab.Home, Tab.Transactions -> adding = true
                            Tab.Categories -> addingCategory = true
                            Tab.Events -> addingEvent = true
                            Tab.Ious -> newIou = IouKind.OWE
                        }
                    },
                    color = c.blue,
                    edge = c.orange,
                ) {
                    Text(
                        "+ ${tab.addLabel.uppercase()}",
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        color = c.onBlue,
                        fontSize = 17.sp,
                        fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(snackbar)
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (val page = pages.lastOrNull()) {
                    null -> when (tab) {
                        Tab.Home -> HomeScreen(
                            ledger,
                            version = version,
                            onOpenSettings = { open(Page.Settings) },
                            onLog = { adding = true },
                            onNewEvent = { addingEvent = true },
                            onOpenAccounts = { open(Page.Accounts) },
                            onOpenEvent = { open(Page.EventDetail(it, "Home")) },
                            onOpenTxn = { id ->
                                snackbar.currentSnackbarData?.dismiss()
                                editing = ledger.get(id)
                            },
                            onHeadsUp = { target ->
                                // P6-6: each line opens the screen listed for its rule in p6-insights.md
                                val thisMonth = monthBucket(firstOfMonth(today), TimeZone.currentSystemDefault(), running = true)
                                when (target) {
                                    is InsightTarget.Iou -> open(Page.IouDetail(target.id, "Home"))
                                    InsightTarget.Ious -> tab = Tab.Ious
                                    InsightTarget.CheckIn -> checkingIn = true
                                    is InsightTarget.Account -> open(Page.AccountHistory(target.id, target.name))
                                    InsightTarget.Accounts -> open(Page.Accounts)
                                    is InsightTarget.Spending -> {
                                        val id = target.categoryId
                                        if (id != null) open(Page.CategoryHistory(id, target.name ?: "Category", thisMonth, "Home"))
                                        else open(Page.PeriodHistory(thisMonth, TypeTab.Expenses, from = "Home"))
                                    }
                                    is InsightTarget.Transaction -> {
                                        snackbar.currentSnackbarData?.dismiss()
                                        editing = ledger.get(target.id)
                                    }
                                    InsightTarget.MonthReview -> open(Page.MonthReview("Home", back = 1)) // "October is in": last month
                                    InsightTarget.Backup -> open(Page.Settings)
                                    InsightTarget.Update -> Unit // Home opens the update sheet itself (P7-12)
                                }
                            },
                            showUndo = ::showUndo,
                        )

                        Tab.Transactions -> TransactionsScreen(
                            ledger,
                            onDelete = ::swipeDelete,
                            onOpen = { id ->
                                snackbar.currentSnackbarData?.dismiss()
                                editing = ledger.get(id)
                            },
                            onLog = { adding = true },
                            title = "Transactions",
                        )

                        Tab.Events -> EventsScreen(
                            ledger,
                            onNewEvent = { newEventKind = null; addingEvent = true },
                            onOpenEvent = { open(Page.EventDetail(it, "Events")) },
                            onNewKind = { newEventKind = it; addingEvent = true },
                        )
                        Tab.Categories -> CategoriesScreen(
                            ledger,
                            onLog = { adding = true },
                            onOpenCategory = { id, kind -> open(Page.CategoryDetail(id, kind)) },
                        )
                        Tab.Ious -> IousScreen(
                            ledger,
                            today = today,
                            onOpenPerson = { line, kind -> open(Page.PersonIous(line.personId, line.person, kind)) },
                            onNew = { newIou = it },
                            onOpenIou = { open(Page.IouDetail(it, "IOUs")) },
                            onOpenCredit = { open(Page.CreditAccount(it, "IOUs")) },
                        )
                    }
                    Page.Accounts -> AccountsScreen(
                        ledger,
                        onBack = ::back,
                        onOpenAccount = { open(Page.AccountHistory(it.id, it.name)) },
                        onOpenCredit = { open(Page.CreditAccount(it, "Accounts")) },
                    )
                    is Page.CreditAccount -> CreditScreen(
                        ledger,
                        cardId = page.id,
                        today = today,
                        backTo = page.from,
                        onBack = ::back,
                        onBillPaid = { message, paid -> showUndo(message) { ledger.undoBill(paid) } },
                        onSaved = { message, id -> showUndo(message) { ledger.undo(id) } },
                    )
                    is Page.PersonIous -> PersonIousScreen(
                        ledger, today, page.personId, page.name, page.kind, onBack = ::back,
                        onOpenIou = { open(Page.IouDetail(it, page.name)) },
                    )
                    Page.DueSoon -> DueSoonScreen(ledger, today, onBack = ::back, onOpenIou = { open(Page.IouDetail(it, "Due soon")) })
                    is Page.IouDetail -> IouScreen(
                        ledger,
                        iouId = page.id,
                        today = today,
                        backTo = page.from,
                        onBack = ::back,
                        onRecord = { payingIou = page.id },
                        onEdit = { editingIou = page.id },
                        onDeletedPayment = { deleted -> showUndo("Payment deleted") { ledger.restorePayment(deleted) } },
                    )
                    Page.Settings -> SettingsScreen(
                        ledger,
                        version = version,
                        devTools = devTools,
                        theme = theme,
                        onTheme = onTheme,
                        onBack = ::back,
                        backTo = tab.label,
                        onManageAccounts = { managingAccounts = true },
                        onManageCategories = {
                            pages = emptyList()
                            tab = Tab.Categories
                        },
                        onErased = onErased,
                        onRestored = onRestored,
                    )
                    is Page.AccountHistory -> TransactionsScreen(
                        ledger,
                        onDelete = ::swipeDelete,
                        onOpen = { id ->
                            snackbar.currentSnackbarData?.dismiss()
                            editing = ledger.get(id)
                        },
                        onLog = { adding = true },
                        account = page.accountId,
                        onBack = ::back,
                        header = { InterestCard(ledger, page.accountId, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) },
                    )
                    Page.IncomeVsExpenses -> IncomeVsExpensesScreen(
                        ledger,
                        onBack = ::back,
                        onOpenPeriod = { bucket, tab -> open(Page.PeriodHistory(bucket, tab)) },
                    )
                    Page.InterestRecord -> InterestRecordScreen(ledger, onBack = ::back)
                    is Page.CategoryDetail -> CategoryScreen(
                        ledger,
                        categoryId = page.id,
                        kind = page.kind,
                        onBack = ::back,
                        onOpenTransactions = { id, name, bucket, from -> open(Page.CategoryHistory(id, name, bucket, from)) },
                    )
                    is Page.CategoryHistory -> TransactionsScreen(
                        ledger,
                        onDelete = ::swipeDelete,
                        onOpen = { id ->
                            snackbar.currentSnackbarData?.dismiss()
                            editing = ledger.get(id)
                        },
                        onLog = { adding = true },
                        fixed = page.bucket,
                        backTo = page.from,
                        onBack = ::back,
                        title = page.name,
                        startCategory = FilterOption(page.categoryId, page.name),
                    )
                    is Page.MonthReview -> MonthReviewScreen(
                        ledger,
                        tab = page.tab,
                        from = page.from,
                        startBack = page.back,
                        onBack = ::back,
                        onOpenPeriod = { bucket, tab -> open(Page.PeriodHistory(bucket, tab, from = "Month in review")) },
                        onOpenEvent = { id -> open(Page.EventDetail(id, from = "Month in review")) },
                        onOpenCategory = { id, kind -> open(Page.CategoryDetail(id, kind)) },
                        onOpenIou = { id -> open(Page.IouDetail(id, from = "Month in review")) },
                    )
                    is Page.PeriodHistory -> TransactionsScreen(
                        ledger,
                        onDelete = ::swipeDelete,
                        onOpen = { id ->
                            snackbar.currentSnackbarData?.dismiss()
                            editing = ledger.get(id)
                        },
                        onLog = { adding = true },
                        fixed = page.bucket,
                        startTab = page.tab,
                        backTo = page.from,
                        onBack = ::back,
                    )
                    is Page.EventDetail -> EventScreen(
                        ledger,
                        eventId = page.id,
                        backTo = page.from,
                        onBack = ::back,
                        onEdit = { editingEvent = it },
                        onOpenTransactions = { bucket, tab -> open(Page.EventHistory(page.id, bucket, tab)) },
                        onLog = { adding = true },
                        onNewDates = { runSheet = RunSheetFor(page.id) },
                        onChangeDates = { run -> runSheet = RunSheetFor(page.id, run) },
                    )
                    is Page.EventHistory -> TransactionsScreen(
                        ledger,
                        onDelete = ::swipeDelete,
                        onOpen = { id ->
                            snackbar.currentSnackbarData?.dismiss()
                            editing = ledger.get(id)
                        },
                        onLog = { adding = true },
                        event = page.eventId,
                        fixed = page.bucket,
                        startTab = page.tab,
                        backTo = page.bucket.title,
                        onBack = ::back,
                    )
                }
            }
            if (adding) {
                TxnSheet(
                    ledger = ledger,
                    onDismiss = { adding = false },
                    onSaved = { id -> showUndo("Saved") { ledger.undo(id) } },
                )
            }
            if (addingCategory) {
                CategorySheet(ledger, onDismiss = { addingCategory = false })
            }
            if (addingEvent) {
                EventSheet(
                    ledger,
                    startKind = newEventKind,
                    onDismiss = { addingEvent = false; newEventKind = null },
                    onSaved = { scope.launch { snackbar.showSnackbar("Event saved") } },
                )
            }
            runSheet?.let { open ->
                EventRunSheet(
                    ledger,
                    eventId = open.eventId,
                    editing = open.editing,
                    onDismiss = { runSheet = null },
                    onSaved = { changed ->
                        if (changed == null) scope.launch { snackbar.showSnackbar("Dates saved") }
                        else showUndo(runMessage("Dates changed", changed)) { ledger.undoRun(changed) }
                    },
                    onDeleted = { deleted -> showUndo(runMessage("Dates deleted", deleted)) { ledger.undoRun(deleted) } },
                )
            }
            newIou?.let { kind ->
                IouSheet(
                    ledger,
                    startKind = kind,
                    onDismiss = { newIou = null },
                    onSaved = { scope.launch { snackbar.showSnackbar("IOU saved") } },
                )
            }
            payingIou?.let { id ->
                PaymentSheet(
                    ledger,
                    iouId = id,
                    onDismiss = { payingIou = null },
                    onSaved = { paymentId ->
                        showUndo("Payment saved") { ledger.deletePayment(paymentId) }
                    },
                )
            }
            editingIou?.let { id ->
                IouSheet(
                    ledger,
                    editing = id,
                    onDismiss = { editingIou = null },
                    onSaved = { scope.launch { snackbar.showSnackbar("IOU saved") } },
                )
            }
            if (managingAccounts) {
                ManageAccountsSheet(ledger, onDismiss = { managingAccounts = false })
            }
            if (reporting) {
                ReportsSheet(
                    waiting = dueCount,
                    onIncomeVsExpenses = { reporting = false; open(Page.IncomeVsExpenses) },
                    onMonthReview = { reporting = false; open(Page.MonthReview("Transactions")) },
                    onPending = { reporting = false; checkingIn = true },
                    onDismiss = { reporting = false },
                )
            }
            if (iouReporting) {
                IouReportsSheet(
                    overdue = overdue,
                    onDueSoon = { iouReporting = false; open(Page.DueSoon) },
                    onMonthReview = { iouReporting = false; open(Page.MonthReview("IOUs", ReviewTab.Ious)) },
                    onInterestRecord = { iouReporting = false; open(Page.InterestRecord) },
                    onDismiss = { iouReporting = false },
                )
            }
            screenReporting?.let { on ->
                val events = on == Tab.Events
                ScreenReportsSheet(
                    subtitle = if (events) "A review of this month’s events so far" else "This month’s amounts by group and category, against last month",
                    onMonthReview = {
                        screenReporting = null
                        open(Page.MonthReview(on.label, if (events) ReviewTab.Events else ReviewTab.Categories))
                    },
                    onDismiss = { screenReporting = null },
                )
            }
            if (checkingIn) {
                CheckInSheet(ledger, onDismiss = { checkingIn = false })
            }
            val toEdit = editing
            if (toEdit != null) {
                TxnSheet(
                    ledger = ledger,
                    editing = toEdit,
                    onDismiss = { editing = null },
                    onSaved = {},
                    onDeleted = { deleted -> showUndo("Deleted") { ledger.restore(deleted) } },
                )
            }
            val eventToEdit = editingEvent
            if (eventToEdit != null) {
                EventSheet(
                    ledger,
                    editing = eventToEdit,
                    onDismiss = { editingEvent = null },
                    onSaved = { scope.launch { snackbar.showSnackbar("Event saved") } },
                    onDeleted = { deleted ->
                        // Close the deleted event's pages, then offer Undo.
                        pages = pages.filterNot {
                            (it is Page.EventDetail && it.id == deleted.event.id) ||
                                (it is Page.EventHistory && it.eventId == deleted.event.id)
                        }
                        showUndo("Event deleted") { ledger.restoreEvent(deleted) }
                    },
                )
            }
        }
    }
}

/** "Dates deleted · 2 transactions untagged", or just "Dates deleted" when nothing was. */
internal fun runMessage(what: String, undo: RunUndo): String =
    if (undo.untagged.isEmpty()) what else "$what · ${plural(undo.untagged.size.toLong(), "transaction")} untagged"
