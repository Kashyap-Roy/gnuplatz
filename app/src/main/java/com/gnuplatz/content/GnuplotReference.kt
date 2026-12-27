package com.gnuplatz.content

enum class ReferenceCategory(val label: String) {
    PLOTTING("Plotting"),
    STYLING("Styling"),
    AXES("Axes & labels"),
    DATA("Data"),
    MATH("Math & stats"),
    THREE_D("3D"),
    LAYOUT("Layout"),
}

data class ReferenceSnippet(
    val id: String,
    val title: String,
    val category: ReferenceCategory,
    val syntax: String,
    val description: String,
)

/**
 * Syntax cards for the commands that cover most playground work. Snippets are
 * intended to be inserted into the user's script and edited there; data-file
 * names such as `data.dat` are examples to replace with your own file.
 */
object GnuplotReference {
    val snippets: List<ReferenceSnippet> = listOf(
        ReferenceSnippet(
            id = "plot-sin",
            title = "Basic function plot",
            category = ReferenceCategory.PLOTTING,
            syntax = "plot sin(x)",
            description = "Plot a single expression over the default x range. " +
                "Add `with lines` or a title to style it.",
        ),
        ReferenceSnippet(
            id = "plot-multiple",
            title = "Several curves on one graph",
            category = ReferenceCategory.PLOTTING,
            syntax = """
                plot sin(x) with lines lw 2 title "sin(x)", \
                     cos(x) with lines dt 2 title "cos(x)"
            """.trimIndent(),
            description = "Separate plot elements with commas. A backslash at the end " +
                "of a line continues the command on the next line.",
        ),
        ReferenceSnippet(
            id = "plot-parametric",
            title = "Parametric curve",
            category = ReferenceCategory.PLOTTING,
            syntax = """
                set parametric
                set samples 600
                plot cos(3*t), sin(2*t) with lines lw 2
                unset parametric
            """.trimIndent(),
            description = "With `set parametric`, plot takes two expressions in `t` " +
                "instead of a single y(x) expression.",
        ),
        ReferenceSnippet(
            id = "plot-polar",
            title = "Polar plot",
            category = ReferenceCategory.PLOTTING,
            syntax = """
                set polar
                set samples 600
                plot 1 + 0.5*cos(3*t) with lines lw 2
                unset polar
            """.trimIndent(),
            description = "Interpret the plotted function as r(t) in polar " +
                "coordinates.",
        ),
        ReferenceSnippet(
            id = "style-line",
            title = "Reusable line style",
            category = ReferenceCategory.STYLING,
            syntax = """
                set style line 1 lc rgb '#0B6E4F' lw 2 dt 2 pt 7 ps 0.9
                plot sin(x) with linespoints linestyle 1
            """.trimIndent(),
            description = "Define colour, line width (`lw`), dash type (`dt`), point " +
                "type (`pt`) and point size (`ps`) once, then reuse it with `linestyle`.",
        ),
        ReferenceSnippet(
            id = "style-points",
            title = "Lines and points shorthand",
            category = ReferenceCategory.STYLING,
            syntax = "plot sin(x) with linespoints lw 2 pt 7 ps 0.8 lc rgb '#0B6E4F'",
            description = "`lw` is line width, `pt` point type, `ps` point size and " +
                "`lc rgb` sets an exact colour.",
        ),
        ReferenceSnippet(
            id = "style-filled",
            title = "Fill between a curve and the x-axis",
            category = ReferenceCategory.STYLING,
            syntax = """
                set style fill transparent solid 0.35 noborder
                plot sin(x) with filledcurves y1=0 lc rgb '#0B6E4F'
            """.trimIndent(),
            description = "`filledcurves y1=0` fills down to the x-axis. Change the " +
                "numeric transparency to make the shading lighter or darker.",
        ),
        ReferenceSnippet(
            id = "style-key",
            title = "Legend placement",
            category = ReferenceCategory.STYLING,
            syntax = """
                set key top right box opaque
                plot sin(x), cos(x)
                unset key
            """.trimIndent(),
            description = "Place the legend at a corner and give it an opaque box, " +
                "or hide it completely with `unset key`.",
        ),
        ReferenceSnippet(
            id = "axes-title-labels",
            title = "Title and axis labels",
            category = ReferenceCategory.AXES,
            syntax = """
                set title "My graph"
                set xlabel "x"
                set ylabel "y"
            """.trimIndent(),
            description = "Every graph needs a title and labelled axes. Labels are " +
                "plain strings; use `font` to change their size.",
        ),
        ReferenceSnippet(
            id = "axes-ranges",
            title = "Fix the axis ranges",
            category = ReferenceCategory.AXES,
            syntax = """
                set xrange [-2*pi:2*pi]
                set yrange [-1.5:1.5]
            """.trimIndent(),
            description = "Set the visible x and y limits explicitly. Expressions " +
                "such as `2*pi` are allowed.",
        ),
        ReferenceSnippet(
            id = "axes-grid",
            title = "Grid with light dashed lines",
            category = ReferenceCategory.AXES,
            syntax = "set grid xtics ytics lc rgb '#C9D3C9' lw 1 dt 2",
            description = "Draw grid lines at the major ticks and style them so they " +
                "do not compete with the data.",
        ),
        ReferenceSnippet(
            id = "axes-log",
            title = "Logarithmic axis",
            category = ReferenceCategory.AXES,
            syntax = """
                set logscale y
                plot exp(x) with lines
                unset logscale y
            """.trimIndent(),
            description = "`set logscale y` switches the y-axis to base 10; use " +
                "`set logscale x` or `set logscale xy` as needed.",
        ),
        ReferenceSnippet(
            id = "axes-ticks",
            title = "Custom tick labels",
            category = ReferenceCategory.AXES,
            syntax = """
                set xtics ("low" 0, "mid" 1, "high" 2)
                plot 'points.dat' using 1:2 with linespoints
            """.trimIndent(),
            description = "Give specific tick positions their own text labels. " +
                "Data-file names are examples: use one of your attached files.",
        ),
        ReferenceSnippet(
            id = "axes-border",
            title = "Minimal bottom-left axes",
            category = ReferenceCategory.AXES,
            syntax = """
                set border 3
                set tics nomirror
                plot sin(x) with lines
            """.trimIndent(),
            description = "`set border 3` keeps only the bottom and left border; " +
                "`set tics nomirror` stops ticks appearing on the opposite sides.",
        ),
        ReferenceSnippet(
            id = "data-csv",
            title = "Read comma-separated data",
            category = ReferenceCategory.DATA,
            syntax = """
                set datafile separator ","
                plot 'data.csv' using 1:2 with linespoints
            """.trimIndent(),
            description = "Attach a CSV file with the Data button, then tell gnuplot " +
                "to split columns on commas. `using 1:2` picks the first two columns.",
        ),
        ReferenceSnippet(
            id = "data-errorbars",
            title = "Y error bars from a column",
            category = ReferenceCategory.DATA,
            syntax = "plot 'measurements.dat' using 1:2:3 with yerrorbars pt 7",
            description = "The third column is the error bar length. `pt 7` selects " +
                "the filled circle marker.",
        ),
        ReferenceSnippet(
            id = "data-columns",
            title = "Pick columns and use text labels",
            category = ReferenceCategory.DATA,
            syntax = "plot 'table.dat' using 1:3:xticlabels(2) with boxes",
            description = "Plot column 1 against column 3 and label each tick with " +
                "the text in column 2.",
        ),
        ReferenceSnippet(
            id = "data-time",
            title = "Time axis",
            category = ReferenceCategory.DATA,
            syntax = """
                set xdata time
                set timefmt "%Y-%m-%d"
                set format x "%b %d"
                plot 'series.dat' using 1:2 with linespoints
            """.trimIndent(),
            description = "Read ISO dates from the first column and format the " +
                "x-axis labels as month and day.",
        ),
        ReferenceSnippet(
            id = "math-stats",
            title = "Summary statistics",
            category = ReferenceCategory.MATH,
            syntax = """
                stats 'values.dat' using 2 prefix "v"
                print "mean = ", v_mean, ", stddev = ", v_stddev
                plot 'values.dat' using 1:2 with points pt 7
            """.trimIndent(),
            description = "`stats` computes mean, standard deviation and more. The " +
                "prefix makes variables such as `v_mean` available to your script.",
        ),
        ReferenceSnippet(
            id = "math-fit",
            title = "Fit a straight line",
            category = ReferenceCategory.MATH,
            syntax = """
                f(x) = a * x + b
                a = 1.0
                b = 0.0
                fit f(x) 'scatter.dat' using 1:2 via a, b
                plot 'scatter.dat' using 1:2 with points, f(x) with lines
            """.trimIndent(),
            description = "`fit` adjusts a and b to match the data. Give it reasonable " +
                "starting values before the `fit` command.",
        ),
        ReferenceSnippet(
            id = "math-function",
            title = "Define your own function",
            category = ReferenceCategory.MATH,
            syntax = """
                f(x) = A * exp(-k*x) * cos(w*x)
                A = 1.0; k = 0.2; w = 3.0
                plot [0:10] f(x) with lines lw 2
            """.trimIndent(),
            description = "Functions can use parameters; set the parameters before " +
                "plotting. Multiple statements on one line are separated by `;`.",
        ),
        ReferenceSnippet(
            id = "math-samples",
            title = "More samples and a piecewise function",
            category = ReferenceCategory.MATH,
            syntax = """
                set samples 500
                f(x) = x >= 0 ? x : -x
                plot [-3:3] f(x) with lines
            """.trimIndent(),
            description = "Increase `samples` for smoother curves. The ternary " +
                "operator `condition ? a : b` builds piecewise functions.",
        ),
        ReferenceSnippet(
            id = "3d-surface",
            title = "Hidden-line 3D surface",
            category = ReferenceCategory.THREE_D,
            syntax = """
                set hidden3d
                set isosamples 35,35
                splot sin(x) * cos(y) with lines
            """.trimIndent(),
            description = "`splot` draws a surface over x and y. `set hidden3d` " +
                "hides the lines behind the surface.",
        ),
        ReferenceSnippet(
            id = "3d-contour",
            title = "Contour map from above",
            category = ReferenceCategory.THREE_D,
            syntax = """
                set view map
                set contour base
                set cntrparam levels 12
                unset surface
                splot sin(sqrt(x*x + y*y)) with lines
            """.trimIndent(),
            description = "View the surface from directly above and draw only " +
                "contour lines with a chosen number of levels.",
        ),
        ReferenceSnippet(
            id = "3d-view",
            title = "Rotate the 3D viewpoint",
            category = ReferenceCategory.THREE_D,
            syntax = """
                set view 60, 30, 1, 1
                splot x**2 - y**2 with lines
            """.trimIndent(),
            description = "`set view rot_x, rot_z, scale, scale_z` changes the " +
                "viewing angles; 60 and 30 are a balanced default.",
        ),
        ReferenceSnippet(
            id = "layout-multiplot",
            title = "2 × 2 multiplot grid",
            category = ReferenceCategory.LAYOUT,
            syntax = """
                set multiplot layout 2,2 title "Dashboard"
                plot sin(x)
                plot cos(x)
                plot x**2
                plot exp(x)
                unset multiplot
            """.trimIndent(),
            description = "Each `plot` fills the next cell of the grid. Always finish " +
                "with `unset multiplot`.",
        ),
        ReferenceSnippet(
            id = "layout-inset",
            title = "Inset graph",
            category = ReferenceCategory.LAYOUT,
            syntax = """
                set multiplot
                set size 1,1
                set origin 0,0
                plot sin(x) with lines
                set size 0.42,0.42
                set origin 0.55,0.55
                set title "cos(x) inset"
                plot cos(x) with lines lw 2
                unset multiplot
            """.trimIndent(),
            description = "Pin the first plot to the whole canvas, then resize and " +
                "reposition the next plot to sit in its corner.",
        ),
        ReferenceSnippet(
            id = "layout-annotations",
            title = "Labels and arrows",
            category = ReferenceCategory.LAYOUT,
            syntax = """
                set arrow from 0.5, 0.5 to 1.2, 1.0 lw 1.5 lc rgb '#B35C00'
                set label 1 "peak" at 1.57, 1.05 center
                plot sin(x) with lines lw 2
            """.trimIndent(),
            description = "Annotate a feature with an arrow and a text label placed " +
                "in graph coordinates.",
        ),
    )

    fun find(id: String): ReferenceSnippet? = snippets.firstOrNull { it.id == id }
}
