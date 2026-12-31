package com.anytypeio.anytype.features.sets.dv

import android.content.res.Configuration
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.core_ui.widgets.dv.board.BoardViewWidget
import com.anytypeio.anytype.presentation.relations.model.DefaultObjectRelationValueView
import com.anytypeio.anytype.presentation.sets.model.StatusView
import com.anytypeio.anytype.presentation.sets.model.Viewer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import com.anytypeio.anytype.core_ui.R as CoreR

/** Supplies deterministic calendar models to the same widget used by ObjectSetFragment. */
class DataviewWeekHarnessFragment : Fragment() {
    lateinit var board: BoardViewWidget
    val navigation = mutableListOf<Int>()
    val openedCards = mutableListOf<String>()
    private var firstDay = TODAY
    private var revision = 0
    private lateinit var model: Viewer.Board
    private val denseWeek get() = arguments?.getBoolean(ARG_DENSE_WEEK) == true
    private val profilingWeek get() = arguments?.getBoolean(ARG_PROFILE_WEEK) == true
    private val narrowYearBoundary get() = arguments?.getBoolean(ARG_NARROW_YEAR_BOUNDARY) == true
    private val today get() = if (narrowYearBoundary) YEAR_BOUNDARY.plusDays(2) else TODAY

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        if (narrowYearBoundary) firstDay = YEAR_BOUNDARY
        if (profilingWeek) revision = -1
        val configuration = Configuration(resources.configuration).apply { setLocale(russian) }
        val context = ContextThemeWrapper(requireContext(), R.style.AppTheme).apply {
            applyOverrideConfiguration(configuration)
        }
        board = BoardViewWidget(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            onCardClick = { openedCards.add(it) }
            onWeekNavigate = { direction ->
                navigation.add(direction)
                firstDay = if (direction == 0) today.minusDays((today.dayOfWeek.value - 1).toLong())
                    else firstDay.plusWeeks(direction.toLong())
                publish()
            }
        }
        publish()
        val window = requireActivity().window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val surface = ContextCompat.getColor(context, CoreR.color.background_primary)
        val lightSurface = ColorUtils.calculateLuminance(surface) > 0.5
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightSurface
            isAppearanceLightNavigationBars = lightSurface
        }
        return FrameLayout(context).apply {
            setBackgroundColor(surface)
            val boardWidth = if (narrowYearBoundary) (300 * resources.displayMetrics.density).roundToInt()
                else ViewGroup.LayoutParams.MATCH_PARENT
            addView(board, FrameLayout.LayoutParams(boardWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsetsCompat.CONSUMED
            }
        }
    }

    private fun week(): Viewer.Board {
        val columns = List(7) { index ->
            val date = firstDay.plusDays(index.toLong())
            val cards = if (denseWeek || profilingWeek) denseCards(date.toString()) else when (date) {
                TODAY.minusWeeks(1) -> listOf(task("survey", PREVIOUS_TASK, "📐", ready))
                TODAY -> listOf(
                    task("layouts", CURRENT_TASK, "📐", inProgress),
                    task("finishes", "Подобрать отделку душевых", "🎨", review),
                    task("furniture", "Собрать ведомость мебели", "📋", ready)
                )
                TODAY.plusDays(1) -> listOf(task("lighting", "Разметить свет в зале", "💡", inProgress))
                TODAY.plusDays(3) -> listOf(task("ventilation", "Проверить трассы вентиляции", "🛠️", review))
                TODAY.plusDays(4) -> listOf(task("signs", "Подготовить макеты навигации", "🧭", ready))
                TODAY.plusWeeks(1) -> listOf(task("ceiling", NEXT_TASK, "📄", review))
                else -> emptyList()
            }
            val label = date.format(dayLabel).replaceFirstChar { it.titlecase(russian) }
            Viewer.Board.Column(date.toString(), label, cards = cards, count = cards.size,
                hasLoadedRecords = !profilingWeek || revision >= 0)
        }
        val undated = if (denseWeek || profilingWeek) denseCards(UNDATED_ID) else
            listOf(task("reception", "Обновить визуализацию ресепшена", "🎨", inProgress))
        val undatedColumn = Viewer.Board.Column(UNDATED_ID, "Без даты", cards = undated, count = undated.size,
            hasLoadedRecords = !profilingWeek || revision >= 0)
        return Viewer.Board(
            id = "runtime-week",
            title = "Задачи по проектам",
            columns = if (denseWeek || profilingWeek || narrowYearBoundary) listOf(undatedColumn) + columns
                else columns + undatedColumn,
            groupingKey = "deadline",
            usesLocalColumnGroups = true,
            canMove = false,
            calendar = Viewer.Board.Week(firstDay = firstDay, today = today)
        )
    }

    private fun denseCards(columnId: String): List<Viewer.Board.Card> = List(
        when {
            !profilingWeek -> 24 + revision * 3
            revision < 0 -> 0
            columnId == UNDATED_ID -> 14
            else -> 8
        }
    ) { index ->
        val title = if (index == 0) "Поставка $revision · $columnId" else "Проверить задачу ${index + 1}"
        task("$columnId-$index", title, "📋", if (index % 2 == 0) inProgress else review)
    }

    private fun publish() {
        model = week()
        board.setBoard(model)
    }

    fun publishNextBatch() {
        revision++
        publish()
    }

    fun undatedCardIndex(): Int? {
        val saved = board.saveScrollState()
        return saved.getStringArrayList("viewers").orEmpty().asReversed().firstNotNullOfOrNull { key ->
            saved.getBundle(key)?.getBundle("anchors")?.getBundle(UNDATED_ID)?.getInt("index")
        }
    }

    fun dayLabelsNear(viewport: WeekViewport): Set<String> =
        model.columns.drop(viewport.index).take(2).mapTo(mutableSetOf()) { it.label }

    fun rowViewport(): WeekViewport? {
        val saved = board.saveScrollState()
        return saved.getStringArrayList("viewers").orEmpty().asReversed().firstNotNullOfOrNull { key ->
            val row = saved.getBundle(key)?.getBundle("row") ?: return@firstNotNullOfOrNull null
            val index = row.getInt("index")
            val id = model.columns.getOrNull(index)?.id ?: return@firstNotNullOfOrNull null
            val weekdayKey = if (id == UNDATED_ID) id else "calendar-weekday:${LocalDate.parse(id).dayOfWeek}"
            // Older APKs persist date IDs; newer ones keep a stable weekday key across weeks.
            if (row.getString("id") in listOf(id, weekdayKey)) WeekViewport(id, index, row.getInt("offset")) else null
        }
    }

    private fun task(id: String, title: String, emoji: String, status: StatusView) = Viewer.Board.Card(
        objectId = id,
        name = title,
        icon = ObjectIcon.Basic.Emoji(emoji),
        relations = listOf(DefaultObjectRelationValueView.Status(id, "status", listOf(status))),
        hideIcon = false
    )

    companion object {
        private val TODAY = LocalDate.of(2027, 1, 11)
        val YEAR_BOUNDARY: LocalDate = LocalDate.of(2026, 12, 28)
        private val russian = Locale.forLanguageTag("ru-RU")
        private val dayLabel = DateTimeFormatter.ofPattern("EEE, d MMM", russian)
        private val inProgress = StatusView("in-progress", "В работе", "blue")
        private val review = StatusView("review", "На проверке", "orange")
        private val ready = StatusView("ready", "Готово", "green")
        const val ARG_DENSE_WEEK = "dense-week"
        const val ARG_PROFILE_WEEK = "profile-week"
        const val ARG_NARROW_YEAR_BOUNDARY = "narrow-year-boundary"
        const val UNDATED_ID = "calendar-undated"
        const val TODAY_ID = "2027-01-11"
        const val PREVIOUS_TASK = "Уточнить обмеры раздевалок"
        const val CURRENT_TASK = "Согласовать план тренировочного зала"
        const val NEXT_TASK = "Выпустить план потолков"
    }
}

data class WeekViewport(val columnId: String, val index: Int, val offsetPx: Int)
