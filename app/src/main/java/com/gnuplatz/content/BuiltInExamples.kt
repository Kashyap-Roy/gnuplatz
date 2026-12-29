package com.gnuplatz.content

import com.gnuplatz.data.DataFile

enum class ExampleCategory(val label: String) {
    BASICS("Basics"),
    STYLING("Styling"),
    DATA("Data"),
    MATH("Math"),
    THREE_D("3D"),
    MULTIPLOT("Multiplot"),
}

data class GnuplotExample(
    val id: String,
    val title: String,
    val category: ExampleCategory,
    val summary: String,
    val script: String,
    val dataFiles: List<DataFile> = emptyList(),
)

/** Template used when the user starts a blank playground script. */
const val STARTER_SCRIPT: String = """# New GNUPLATZ script
# Edit this text, then press Run.
plot sin(x) with lines lw 2 title "sin(x)"
"""

/**
 * Curated examples shipped with the app. Every example is executed by the
 * real engine in `BuiltInExamplesInstrumentedTest`, so the catalogue cannot
 * silently drift into scripts that do not run on GNUPLATZ's SVG-only build.
 */
object BuiltInExamples {
    val all: List<GnuplotExample> = listOf(
        GnuplotExample(
            id = "damped-oscillation",
            title = "Damped oscillation",
            category = ExampleCategory.BASICS,
            summary = "Two damped waves on one set of axes. A good first plot: " +
                "title, labels, grid, legend and line styles.",
            script = """
                # Real gnuplot 6.0.5 running on this device.
                # Open the Graph tab: pinch or +/- to zoom, drag to pan.
                set title "Damped oscillation"
                set xlabel "x"
                set ylabel "y"
                set grid
                set key top right
                plot sin(x) * exp(-0.2 * x) with lines lw 2 title "damped sine", \
                     cos(x) * exp(-0.2 * x) with lines lw 2 dt 2 title "damped cosine"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "sine-cosine",
            title = "Sine and cosine",
            category = ExampleCategory.BASICS,
            summary = "Plot the two classic trigonometric functions over one full " +
                "period using explicit ranges, tick spacing and colours.",
            script = """
                set title "Sine and cosine"
                set xlabel "x (radians)"
                set ylabel "amplitude"
                set xrange [0:2*pi]
                set xtics 0, pi/2, 2*pi
                set yrange [-1.2:1.2]
                set grid
                set key bottom left
                plot sin(x) with lines lw 2 lc rgb '#0B6E4F' title "sin(x)", \
                     cos(x) with lines lw 2 dt 2 lc rgb '#B35C00' title "cos(x)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "quick-styles",
            title = "Lines, points and impulses",
            category = ExampleCategory.STYLING,
            summary = "Compare gnuplot's common plotting styles and point types in " +
                "a single graph.",
            script = """
                set title "Line and point styles"
                set xlabel "x"
                set ylabel "y"
                set xrange [-4:4]
                set yrange [-2.6:2.6]
                set grid
                set key top right
                plot sin(x) with lines lw 2 lc rgb '#0B6E4F' title "lines", \
                     cos(x) + 1.5 with points pt 7 ps 0.9 lc rgb '#B35C00' title "points", \
                     sin(x) - 1.5 with linespoints pt 5 ps 0.7 lc rgb '#3B6470' title "linespoints", \
                     0.35 * x with impulses lw 2 lc rgb '#7A3E9D' title "impulses"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "filled-curves",
            title = "Filled area under a curve",
            category = ExampleCategory.STYLING,
            summary = "Use transparent fill styles and filledcurves to shade the " +
                "area between a curve and the x-axis.",
            script = """
                set title "Area between curves"
                set xlabel "x"
                set ylabel "y"
                set samples 300
                set grid
                set key top right
                set style fill transparent solid 0.30 noborder
                plot sin(x) with lines lw 2 lc rgb '#0B6E4F' title "sin(x)", \
                     cos(x) with lines lw 2 lc rgb '#B35C00' title "cos(x)", \
                     sin(x) with filledcurves y1=0 lc rgb '#0B6E4F' title "area under sin(x)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "log-scale",
            title = "Logarithmic y-axis",
            category = ExampleCategory.STYLING,
            summary = "Switch on a logarithmic y-axis to compare exponential " +
                "growth with polynomial growth.",
            script = """
                set title "Logarithmic scale"
                set xlabel "x"
                set ylabel "y (log scale)"
                set logscale y
                set key top left
                set grid
                plot exp(x) with lines lw 2 lc rgb '#0B6E4F' title "exp(x)", \
                     10.0 * x**2 with linespoints lw 2 pt 7 lc rgb '#B35C00' title "10 x^2", \
                     0.5 * exp(1.5 * x) with lines dt 2 lw 2 lc rgb '#3B6470' title "0.5 exp(1.5x)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "polar-rose",
            title = "Polar rose",
            category = ExampleCategory.MATH,
            summary = "Plot r = a cos(4t) in polar coordinates with a light polar " +
                "grid.",
            script = """
                set title "Polar rose"
                set polar
                set samples 600
                set size square
                unset border
                unset tics
                set grid polar lc rgb '#C0C9C0'
                plot 2.2 * cos(4*t) with lines lw 2.5 lc rgb '#0B6E4F' title "r = 2.2 cos(4t)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "lissajous",
            title = "Lissajous curve",
            category = ExampleCategory.MATH,
            summary = "A parametric curve: x and y are both functions of a shared " +
                "parameter t.",
            script = """
                set title "Lissajous curve"
                set parametric
                set samples 800
                set xrange [-1.2:1.2]
                set yrange [-1.2:1.2]
                set size square
                unset tics
                set grid
                plot sin(3*t), sin(4*t) with lines lw 2.5 lc rgb '#0B6E4F' title "x = sin(3t), y = sin(4t)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "piecewise-steps",
            title = "Piecewise and step functions",
            category = ExampleCategory.MATH,
            summary = "Define your own functions with the ternary operator and draw " +
                "one of them as a step function.",
            script = """
                set title "Piecewise and step functions"
                set xlabel "x"
                set ylabel "f(x)"
                set grid
                set samples 600
                set key top right
                absolute(x) = x < 0 ? -x : x
                integer_step(x) = floor(x)
                plot [-3:3] absolute(x) with lines lw 2 lc rgb '#0B6E4F' title "|x| (ternary)", \
                     integer_step(x) with steps lw 2 dt 2 lc rgb '#B35C00' title "floor(x)"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "data-errorbars",
            title = "Measurements with error bars",
            category = ExampleCategory.DATA,
            summary = "Read a data file from the script's private run directory " +
                "and draw y error bars from the third column.",
            script = """
                set title "Measurements with error bars"
                set xlabel "sample"
                set ylabel "value"
                set grid
                set key top left
                plot 'measurements.dat' using 1:2:3 with yerrorbars pt 7 ps 1.1 lw 1.6 lc rgb '#0B6E4F' title "measured", \
                     'measurements.dat' using 1:2 with lines lw 1.5 dt 2 lc rgb '#4E6355' title "trend"
            """.trimIndent(),
            dataFiles = listOf(
                DataFile(
                    name = "measurements.dat",
                    content = """
                        1 2.1 0.3
                        2 2.9 0.4
                        3 3.8 0.3
                        4 4.9 0.5
                        5 6.2 0.4
                        6 7.1 0.3
                        7 7.8 0.4
                    """.trimIndent() + "\n",
                ),
            ),
        ),
        GnuplotExample(
            id = "data-linear-fit",
            title = "Least-squares line fit",
            category = ExampleCategory.DATA,
            summary = "Let gnuplot fit a straight line to data with the fit command " +
                "and plot the result next to the points.",
            script = """
                set title "Least-squares line fit"
                set xlabel "x"
                set ylabel "y"
                set grid
                set key top left
                set fit nologfile
                line(x) = a * x + b
                a = 1.0
                b = 0.0
                fit line(x) 'scatter.dat' using 1:2 via a, b
                plot 'scatter.dat' using 1:2 with points pt 7 ps 1.2 lc rgb '#0B6E4F' title "data", \
                     line(x) with lines lw 2 dt 2 lc rgb '#B35C00' title sprintf("fit: %.2fx + %.2f", a, b)
            """.trimIndent(),
            dataFiles = listOf(
                DataFile(
                    name = "scatter.dat",
                    content = """
                        0.0 1.1
                        1.0 2.9
                        2.0 4.8
                        3.0 7.2
                        4.0 8.9
                        5.0 11.1
                        6.0 12.8
                    """.trimIndent() + "\n",
                ),
            ),
        ),
        GnuplotExample(
            id = "data-bars",
            title = "Bar chart with text labels",
            category = ExampleCategory.DATA,
            summary = "Turn a two-column table with month names into a filled bar " +
                "chart using xticlabels.",
            script = """
                set title "Monthly signups"
                set ylabel "signups"
                set style data histograms
                set style fill solid 0.65 border -1
                set boxwidth 0.8
                set xtics rotate by -30
                set yrange [0:100]
                set grid ytics
                unset key
                plot 'sales.dat' using 2:xticlabels(1) lc rgb '#0B6E4F'
            """.trimIndent(),
            dataFiles = listOf(
                DataFile(
                    name = "sales.dat",
                    content = """
                        Jan 42
                        Feb 58
                        Mar 49
                        Apr 71
                        May 66
                        Jun 83
                    """.trimIndent() + "\n",
                ),
            ),
        ),
        GnuplotExample(
            id = "data-time-series",
            title = "Time series",
            category = ExampleCategory.DATA,
            summary = "Parse ISO dates with set xdata time and timefmt, then draw " +
                "a monthly line chart.",
            script = """
                set title "Time series"
                set xlabel "month"
                set ylabel "value"
                set xdata time
                set timefmt "%Y-%m-%d"
                set format x "%b"
                set xtics rotate by -45
                set grid
                set key top left
                plot 'series.dat' using 1:2 with linespoints lw 2 pt 7 ps 0.9 lc rgb '#0B6E4F' title "monthly value"
            """.trimIndent(),
            dataFiles = listOf(
                DataFile(
                    name = "series.dat",
                    content = """
                        2026-01-01 12
                        2026-02-01 18
                        2026-03-01 15
                        2026-04-01 27
                        2026-05-01 33
                        2026-06-01 38
                        2026-07-01 31
                        2026-08-01 45
                    """.trimIndent() + "\n",
                ),
            ),
        ),
        GnuplotExample(
            id = "multiplot-dashboard",
            title = "Four-panel dashboard",
            category = ExampleCategory.MULTIPLOT,
            summary = "Use set multiplot layout to arrange four different graphs " +
                "in one output file.",
            script = """
                set title "Dashboard"
                set multiplot layout 2,2 title "Four views, one figure" font ",15"
                set grid
                set title "sin(x)"
                plot [-2*pi:2*pi] sin(x) with lines lw 2 lc rgb '#0B6E4F' notitle
                set title "cos(x)"
                plot [-2*pi:2*pi] cos(x) with lines lw 2 lc rgb '#B35C00' notitle
                set title "x^2"
                plot [-3:3] x**2 with lines lw 2 lc rgb '#3B6470' notitle
                set title "exp(-x^2)"
                plot [-2:2] exp(-x*x) with lines lw 2 lc rgb '#7A3E9D' notitle
                unset multiplot
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "surface-saddle",
            title = "3D saddle surface",
            category = ExampleCategory.THREE_D,
            summary = "A first three-dimensional plot: splot x^2 - y^2 with hidden " +
                "lines and a rotated viewpoint.",
            script = """
                set title "Saddle surface"
                set xlabel "x"
                set ylabel "y"
                set zlabel "z"
                set hidden3d
                set isosamples 35,35
                set xrange [-2:2]
                set yrange [-2:2]
                set zrange [-4:4]
                set view 60, 30, 1, 1
                splot x**2 - y**2 with lines lc rgb '#0B6E4F' title "x^2 - y^2"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "contour-map",
            title = "3D contour map",
            category = ExampleCategory.THREE_D,
            summary = "View a 3D function from above and draw only contour lines " +
                "with set view map and set contour.",
            script = """
                set title "Contour map"
                set xlabel "x"
                set ylabel "y"
                unset ztics
                set view map
                set isosamples 60,60
                set contour base
                set cntrparam levels 12
                unset surface
                set grid
                splot sin(sqrt(x*x + y*y)) / (1 + 0.25*sqrt(x*x + y*y)) with lines lc rgb '#0B6E4F' title "ripples"
            """.trimIndent(),
        ),
        GnuplotExample(
            id = "parametric-3d",
            title = "3D parametric lobes",
            category = ExampleCategory.THREE_D,
            summary = "Two parameters, u and v, drive a smooth 3D surface with " +
                "hidden lines.",
            script = """
                set title "Parametric lobes"
                set parametric
                set urange [0:2*pi]
                set vrange [0:2*pi]
                set isosamples 48,16
                set hidden3d
                set view 65, 25, 1, 1
                unset border
                unset tics
                splot cos(3*u)*(2 + cos(v)), sin(3*u)*(2 + cos(v)), sin(v) with lines lw 1.4 lc rgb '#0B6E4F' notitle
            """.trimIndent(),
        ),
    )

    fun find(id: String): GnuplotExample? = all.firstOrNull { it.id == id }
}
