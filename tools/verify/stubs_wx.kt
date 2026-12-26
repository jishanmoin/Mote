package androidx.work
enum class ExistingWorkPolicy { KEEP, REPLACE }
class Data { fun getBoolean(k: String, d: Boolean) = d }
fun workDataOf(vararg p: Pair<String, Any?>) = Data()
class OneTimeWorkRequest : WorkRequest()
class OneTimeWorkRequestBuilderStub { fun setInitialDelay(d: Long, u: java.util.concurrent.TimeUnit) = this; fun setInputData(d: Data) = this; fun setConstraints(c: Constraints) = this; fun build() = OneTimeWorkRequest() }
inline fun <reified W : ListenableWorker> OneTimeWorkRequestBuilder() = OneTimeWorkRequestBuilderStub()
