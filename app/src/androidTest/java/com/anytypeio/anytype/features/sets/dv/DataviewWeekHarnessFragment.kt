package com.anytypeio.anytype.features.sets.dv

import android.content.res.Configuration
import android.os.Bundle
import android.view.ContextThemeWrapper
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
import com.anytypeio.anytype.core_ui.R as CoreR

/** Supplies deterministic calendar models to the same widget used by ObjectSetFragment. */
class DataviewWeekHarnessFragment : Fragment() {
    lateinit var board: BoardViewWidget
    val navigation = mutableListOf<Int>()
    private var firstDay = TODAY

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val configuration = Configuration(resources.configuration).apply { setLocale(russian) }
        val context = ContextThemeWrapper(requireContext(), R.style.AppTheme).apply {
            applyOverrideConfiguration(configuration)
        }
        board = BoardViewWidget(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            onWeekNavigate = { direction ->
                navigation.add(direction)
                firstDay = if (direction == 0) TODAY else firstDay.plusWeeks(direction.toLong())
                setBoard(week())
            }
            setBoard(week())
        }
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
            addView(board, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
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
            val cards = when (date) {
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
            Viewer.Board.Column(date.toString(), label, cards = cards, count = cards.size)
        }
        val undated = task("reception", "Обновить визуализацию ресепшена", "🎨", inProgress)
        return Viewer.Board(
            id = "runtime-week",
            title = "Задачи по проектам",
            columns = columns + Viewer.Board.Column("calendar-undated", "Без даты", cards = listOf(undated), count = 1),
            groupingKey = "deadline",
            usesLocalColumnGroups = true,
            canMove = false,
            calendar = Viewer.Board.Week(firstDay = firstDay, today = TODAY)
        )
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
        private val russian = Locale.forLanguageTag("ru-RU")
        private val dayLabel = DateTimeFormatter.ofPattern("EEE, d MMM", russian)
        private val inProgress = StatusView("in-progress", "В работе", "blue")
        private val review = StatusView("review", "На проверке", "orange")
        private val ready = StatusView("ready", "Готово", "green")
        const val PREVIOUS_TASK = "Уточнить обмеры раздевалок"
        const val CURRENT_TASK = "Согласовать план тренировочного зала"
        const val NEXT_TASK = "Выпустить план потолков"
    }
}
