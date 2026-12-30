package com.anytypeio.anytype.features.sets.dv

import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.FrameLayout
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.core_ui.widgets.dv.board.BoardViewWidget
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.DataviewScrollHost
import com.anytypeio.anytype.presentation.relations.model.DefaultObjectRelationValueView
import com.anytypeio.anytype.presentation.sets.model.StatusView
import com.anytypeio.anytype.presentation.sets.model.Viewer

/** Production BoardViewWidget with deterministic models and no backend dependencies. */
class DataviewBoardHarnessFragment : Fragment() {
    lateinit var host: DataviewScrollHost
    lateinit var board: BoardViewWidget
    lateinit var header: TextView
    lateinit var model: Viewer.Board
    val pageRequests = mutableListOf<Int>()
    val columnOrders = mutableListOf<List<String>>()
    var persistedMoves = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val count = arguments?.getInt(ARG_COUNT, 100) ?: 100
        model = Viewer.Board("runtime-viewer", "Runtime board", listOf(column(count)))
        header = TextView(requireContext()).apply { text = "Runtime object header" }
        board = BoardViewWidget(requireContext()).apply {
            tag = BOARD_TAG
            canCreateObject = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            onCardMoved = { _, _, _, _ -> persistedMoves++ }
            onCardReordered = { _, _ -> persistedMoves++ }
            onLaneCollapsedChanged = { laneId, collapsed ->
                val collapsedIds = if (collapsed) model.collapsedLaneIds + laneId else model.collapsedLaneIds - laneId
                model = model.copy(collapsedLaneIds = collapsedIds)
                setBoard(model)
            }
            onColumnLoadMore = loadMore@ { columnId ->
                val loaded = model.columns.firstOrNull { it.id == columnId }?.cards?.size ?: return@loadMore
                pageRequests.add(loaded)
                if (arguments?.getBoolean(ARG_PAGINATE) == true && loaded < 3) {
                    model = model.copy(columns = listOf(column(loaded + 1, total = 3)))
                    setBoard(model)
                }
            }
        }
        host = DataviewScrollHost(requireContext()).apply {
            pinHeight = px(56)
            addView(header, ViewGroup.LayoutParams(-1, px(240)))
            addView(TextView(context).apply { text = "Runtime controls" }, ViewGroup.LayoutParams(-1, px(48)))
            addView(FrameLayout(context).apply { addView(board, ViewGroup.LayoutParams(-1, -1)) }, ViewGroup.LayoutParams(-1, -1))
            excludeNestedScrollTarget = board
            onGeometryChanging = { board.cancelDrag() }
        }
        board.scrollCoordinator = host.coordinator
        host.setStableViewportChild(board, board::setViewportTopInset)
        if (arguments?.getBoolean(ARG_PAGINATE) == true) model = model.copy(columns = listOf(column(count, total = 3)))
        board.setBoard(model)
        return host
    }

    fun column(count: Int, total: Int = count) = Viewer.Board.Column(
        id = COLUMN_ID,
        label = "Runtime column A",
        cards = (0 until count).map { card("A-$it") },
        count = total
    )

    fun showObjectSwimlanes(canReorderColumns: Boolean = false, extraLanes: Int = 0) {
        val projectA = "project-a"
        val projectB = "project-b"
        val brief = card("brief")
        val review = card("review")
        val extraCards = (1..extraLanes).map { card("swimlane-$it") }
        model = Viewer.Board(
            id = model.id,
            title = model.title,
            groupingKey = "project",
            usesLocalColumnGroups = true,
            laneGroupingKey = "team",
            canReorderColumns = canReorderColumns,
            columns = listOf(
                Viewer.Board.Column(
                    id = projectA,
                    label = "Project A",
                    cards = listOf(brief),
                    count = 1,
                    icon = ObjectIcon.Basic.Emoji("📐")
                ),
                Viewer.Board.Column(
                    id = projectB,
                    label = "Project B",
                    cards = listOf(review) + extraCards,
                    count = 1 + extraCards.size,
                    icon = ObjectIcon.Basic.Emoji("📘")
                )
            ),
            lanes = listOf(
                Viewer.Board.Lane(id = "team-a", label = "Team A", cells = mapOf(projectA to listOf(brief))),
                Viewer.Board.Lane(id = "team-b", label = "Team B", cells = mapOf(projectB to listOf(review)))
            ) + extraCards.mapIndexed { index, card ->
                val number = index + 1
                Viewer.Board.Lane("extra-$number", "Extra team $number", cells = mapOf(projectB to listOf(card)))
            }
        )
        if (canReorderColumns) {
            board.onColumnOrderChanged = { order ->
                columnOrders.add(order)
                val columnsById = model.columns.associateBy { it.id }
                model = model.copy(columns = order.map(columnsById::getValue))
                board.setBoard(model)
            }
        }
        host.coordinator.setExpanded(false)
        board.setBoard(model)
    }

    fun showProjectBoardForScreenshots() {
        val fitness = "fitness-club"
        val office = "office-lenina"
        fun task(id: String, title: String, icon: String, status: StatusView, deadline: String) =
            Viewer.Board.Card(
                objectId = id,
                name = title,
                icon = ObjectIcon.Basic.Emoji(icon),
                relations = listOf(
                    DefaultObjectRelationValueView.Status(id, "status", listOf(status)),
                    DefaultObjectRelationValueView.Text(id, "deadline", "Срок · $deadline")
                ),
                hideIcon = false,
                backgroundColor = status.color
            )

        val inProgress = StatusView("in-progress", "В работе", "blue")
        val review = StatusView("review", "На проверке", "orange")
        val ready = StatusView("ready", "Готово", "green")
        val lanes = listOf(
            Viewer.Board.Lane(
                id = "anna",
                label = "Анна Соколова",
                icon = ObjectIcon.Basic.Emoji("👩🏻‍💻"),
                cells = mapOf(
                    fitness to listOf(
                        task("measurements", "Уточнить обмеры раздевалок", "📐", inProgress, "14 янв"),
                        task("finishes", "Подобрать отделку душевых", "🎨", review, "19 янв")
                    ),
                    office to listOf(
                        task("meeting", "Разработать план переговорных", "📐", inProgress, "18 янв"),
                        task("furniture", "Собрать ведомость мебели", "📋", ready, "21 янв")
                    )
                )
            ),
            Viewer.Board.Lane(
                id = "ilya",
                label = "Илья Волков",
                icon = ObjectIcon.Basic.Emoji("👨🏻‍💻"),
                cells = mapOf(
                    fitness to listOf(
                        task("lighting", "Разметить свет в тренажёрном зале", "💡", review, "16 янв"),
                        task("air", "Проверить трассы вентиляции", "🛠️", inProgress, "20 янв")
                    ),
                    office to listOf(
                        task("electrical", "Согласовать схему электрики", "💡", review, "17 янв"),
                        task("ceiling", "Выпустить план потолков", "📄", inProgress, "22 янв")
                    )
                )
            ),
            Viewer.Board.Lane(
                id = "maria",
                label = "Мария Орлова",
                icon = ObjectIcon.Basic.Emoji("👩🏼‍💻"),
                cells = mapOf(
                    fitness to listOf(task("signs", "Подготовить макеты навигации", "🧭", ready, "23 янв")),
                    office to listOf(task("reception", "Обновить визуализацию ресепшена", "🎨", inProgress, "24 янв"))
                )
            )
        )

        fun project(id: String, name: String, icon: String): Viewer.Board.Column {
            val cards = lanes.flatMap { it.cells[id].orEmpty() }
            return Viewer.Board.Column(id, name, cards = cards, count = cards.size, icon = ObjectIcon.Basic.Emoji(icon))
        }

        model = Viewer.Board(
            id = "screenshot-project-board",
            title = "Задачи по проектам",
            groupingKey = "project",
            laneGroupingKey = "assignee",
            usesLocalColumnGroups = true,
            columns = listOf(project(fitness, "Фитнес-клуб", "🏋️"), project(office, "Офис на Ленина", "🏢")),
            lanes = lanes
        )
        header.apply {
            text = "Задачи по проектам"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(16), 0, px(16), 0)
            layoutParams = layoutParams.apply { height = px(56) }
        }
        (host.getChildAt(1) as TextView).apply {
            text = "Доска"
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(16), 0, px(16), 0)
            layoutParams = layoutParams.apply { height = px(36) }
        }
        board.setBoard(model)
    }

    fun card(id: String) = Viewer.Board.Card(id, "Runtime card $id", ObjectIcon.None, emptyList(), true)
    fun px(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    fun anchor(): Bundle? = board.saveScrollState().getBundle(model.id)?.getBundle("anchors")?.getBundle(COLUMN_ID)

    companion object {
        const val BOARD_TAG = "production-board-runtime"
        const val COLUMN_ID = "runtime-column-a"
        const val ARG_COUNT = "card-count"
        const val ARG_PAGINATE = "paginate"
    }
}
