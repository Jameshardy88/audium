package app.homeplay.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/*
 * Audium's own tab icons: rounded outlines of one thickness, each with a solid twin for the chosen tab.
 * Drawn on a 24 by 24 grid. The colour here is a placeholder: Icon() tints them.
 */
private fun tabIcon(name: String, draw: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(draw).build()

private fun ImageVector.Builder.line(path: String, width: Float = 1.9f) {
    addPath(
        addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
}

/** Overlapping shapes in one path cut holes, such as the door in the house. */
private fun ImageVector.Builder.solid(path: String) {
    addPath(addPathNodes(path), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black))
}

/** The solid open book: the chosen Books tab, and the Series button on the Books page. */
val OpenBook: ImageVector = tabIcon("BooksChosen") {
    solid("M10.9 7.1C9 5.7 6.9 5.1 4.5 5A1 1 0 0 0 3.5 6v11a1 1 0 0 0 1 1c2.5 0.1 4.6 0.6 6.4 1.9zM13.1 7.1C15 5.7 17.1 5.1 19.5 5A1 1 0 0 1 20.5 6v11a1 1 0 0 1-1 1c-2.5 0.1-4.6 0.6-6.4 1.9z")
    line("M10.9 7.1C9 5.7 6.9 5.1 4.5 5A1 1 0 0 0 3.5 6v11a1 1 0 0 0 1 1c2.5 0.1 4.6 0.6 6.4 1.9zM13.1 7.1C15 5.7 17.1 5.1 19.5 5A1 1 0 0 1 20.5 6v11a1 1 0 0 1-1 1c-2.5 0.1-4.6 0.6-6.4 1.9z", 1.2f)
}

/** The five tabs, in order. */
val AudiumTabs: List<TabSpec> = listOf(
    TabSpec(
        "Home",
        tabIcon("Home") {
            line("M4 10.7 10.7 4.9a2 2 0 0 1 2.6 0L20 10.7V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z")
            line("M9.6 20v-4.1a2.4 2.4 0 0 1 4.8 0V20")
        },
        tabIcon("HomeChosen") {
            solid("M3.05 10.6c0-0.3 0.1-0.55 0.35-0.75L10.1 4.2a3 3 0 0 1 3.8 0l6.7 5.65c0.25 0.2 0.35 0.45 0.35 0.75V18a2.95 2.95 0 0 1-2.95 2.95H14.5V16a2.5 2.5 0 0 0-5 0v4.95H6A2.95 2.95 0 0 1 3.05 18z")
        },
    ),
    TabSpec(
        "Music",
        tabIcon("Music") {
            line("M4 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM14 15.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM9 17.5V6.3l10-2v11.2M9 10.3l10-2")
        },
        tabIcon("MusicChosen") {
            solid("M4 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM14 15.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM9 6.3l10-2v4L9 10.3z")
            line("M4 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM14 15.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM9 17.5V6.3l10-2v11.2M9 10.3l10-2")
        },
    ),
    TabSpec(
        "Books",
        tabIcon("Books") {
            line("M12 7c-1.8-1.4-4.2-2-7.5-2A1 1 0 0 0 3.5 6v11a1 1 0 0 0 1 1c3.3 0 5.7 0.6 7.5 2 1.8-1.4 4.2-2 7.5-2a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1C16.2 5 13.8 5.6 12 7zM12 7v13")
        },
        OpenBook,
    ),
    TabSpec(
        "Podcasts",
        tabIcon("Podcasts") {
            line("M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
        },
        tabIcon("PodcastsChosen") {
            solid("M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3z")
            line("M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
        },
    ),
    TabSpec(
        "Radio",
        tabIcon("Radio") {
            line("M5.5 8.5h13a2.5 2.5 0 0 1 2.5 2.5v6.5a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-6.5a2.5 2.5 0 0 1 2.5 -2.5zM7 8.5 17 4M15 12.6h2.5M15 16h2.5M6.2 14.25a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0z")
        },
        tabIcon("RadioChosen") {
            solid("M5.3 7.6h13.4a3.2 3.2 0 0 1 3.2 3.2v6.9a3.2 3.2 0 0 1 -3.2 3.2h-13.4a3.2 3.2 0 0 1 -3.2 -3.2v-6.9a3.2 3.2 0 0 1 3.2 -3.2zM5.6 14.25a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0zM14.95 11.6h2.5a0.95 0.95 0 0 1 0.95 0.95v0a0.95 0.95 0 0 1 -0.95 0.95h-2.5a0.95 0.95 0 0 1 -0.95 -0.95v-0a0.95 0.95 0 0 1 0.95 -0.95zM14.95 15h2.5a0.95 0.95 0 0 1 0.95 0.95v0a0.95 0.95 0 0 1 -0.95 0.95h-2.5a0.95 0.95 0 0 1 -0.95 -0.95v-0a0.95 0.95 0 0 1 0.95 -0.95z")
            line("M7 8 17 4")
        },
    ),
)
