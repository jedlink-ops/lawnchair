package app.lawnchair.bugreport

object UploaderUtils {

    private val katbinService = KatbinService.create()
    // Foxel: hlášení o chybách nikam neodesílat
    const val IS_ALIVE_AVAILABLE = false

    suspend fun upload(report: BugReport): String {
        val body = KatbinUploadBody(KatbinPaste(content = report.contents))
        val result = katbinService.upload(body)
        return "https://katb.in/${result.id}"
    }
}
