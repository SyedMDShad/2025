package bd.shad.steps

import com.shad.syed.core.*

/** The way to the page that shares or saves a report. */
class ShareBox(page: StepsPage) : StepBox(page) {
    override fun fill() { view.addView(opener(a, "share", AppTheme.look!!.blue, if (half) "Share" else "Share or save", if (half) "" else "Day to all time", "right") { a.open("Share or save", SharePage(a)) }) }
}
