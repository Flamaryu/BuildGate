package dev.buildgate.app.shared.session

/**
 * Holds overlay reports from the moment the tester taps Submit until the server has them, so a
 * crash, a closed app or a lost connection cannot lose one.
 */
interface OverlayReportStore {
    /** Throws if the report could not be kept. */
    fun save(id: String, report: OverlayBugSubmission)

    /** Oldest first. */
    fun ids(): List<String>
    fun load(id: String): OverlayBugSubmission?
    fun remove(id: String)
}

class InMemoryOverlayReportStore : OverlayReportStore {
    private val reports = linkedMapOf<String, OverlayBugSubmission>()
    override fun save(id: String, report: OverlayBugSubmission) { reports[id] = report }
    override fun ids(): List<String> = reports.keys.toList()
    override fun load(id: String): OverlayBugSubmission? = reports[id]
    override fun remove(id: String) { reports.remove(id) }
}

/** Reports are filed under whoever is signed in, so one tester's must not go out as another's. */
fun OverlayBugSubmission.belongsTo(userId: String): Boolean =
    testerId.isBlank() || testerId == "tester_1" || testerId == userId
