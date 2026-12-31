package vn.vtp.measure3d.core.measure

/** Một cách mở camera AR. [option] null là cấu hình mặc định do ARCore chọn, thường ổn định nhất. */
data class StartPlan(val option: Int?, val w: Int, val h: Int, val depth: Boolean) {
    val key get() = "${option?.let { "${w}x$h" } ?: "mac-dinh"}${if (depth) "+sau" else ""}"
    val label get() = (if (option == null) "mặc định" else "$w×$h") + if (depth) ", có độ sâu" else ", không độ sâu"
}

object StartPlans {
    /**
     * Thử ảnh nét trước nhưng không vượt cỡ Full HD, rồi lùi về cấu hình mặc định, cuối cùng bỏ độ sâu.
     * Cấu hình từng chạy được trên máy này ([working]) luôn được thử đầu tiên.
     */
    fun build(sizes: List<Pair<Int, Int>>, defaultSize: Pair<Int, Int>, depth: Boolean, working: String? = null): List<StartPlan> {
        val (dw, dh) = defaultSize
        val best = sizes.withIndex().filter { (_, s) -> maxOf(s.first, s.second) <= 1920 && s.first * s.second > dw * dh }.maxByOrNull { it.value.first * it.value.second }
        val all = listOfNotNull(best?.let { StartPlan(it.index, it.value.first, it.value.second, depth) }, StartPlan(null, dw, dh, depth), if (depth) StartPlan(null, dw, dh, false) else null)
        return all.sortedBy { if (it.key == working) 0 else 1 }
    }
}

enum class StartAction { NONE, RETRY, NEXT_PLAN, GIVE_UP }

/**
 * Theo dõi việc mở camera để không bao giờ bắt người dùng chờ vô hạn.
 * Camera có thể "chưa sẵn sàng" (thử lại), mở được mà không gửi ảnh (đổi cấu hình), hoặc ngừng gửi giữa chừng (mở lại, giữ mốc).
 */
class StartSupervisor(private val planCount: Int, private val firstFrameMs: Long = 6000, private val stallMs: Long = 4000, private val retryMs: Long = 1200, private val retries: Int = 3) {
    var plan = 0; private set
    var live = false; private set
    var failed = false; private set
    private var since = 0L; private var lastFrame = 0L; private var tries = 0; private var resumeFailed = false; private var everLive = false

    @Synchronized fun started(now: Long) { since = now; resumeFailed = false; live = false; failed = false }
    @Synchronized fun startFailed(now: Long) { since = now; resumeFailed = true; live = false }
    @Synchronized fun frame(now: Long) { lastFrame = now; live = true; everLive = true; tries = 0; failed = false; resumeFailed = false }

    /** Hỏi định kỳ khi màn hình đo đang mở. */
    @Synchronized fun decide(now: Long): StartAction {
        if (failed) return StartAction.NONE
        val waiting = if (resumeFailed) now - since >= retryMs else if (live) now - lastFrame >= stallMs else now - since >= firstFrameMs
        if (!waiting) return StartAction.NONE
        val stalled = live; live = false; since = now
        // Đã từng có hình: giữ nguyên cấu hình và mốc, chỉ mở lại. Camera báo bận: cũng nên thử lại trước khi đổi cấu hình.
        if ((everLive || resumeFailed || stalled) && tries < retries) { tries++; return StartAction.RETRY }
        if (!everLive && plan + 1 < planCount) { plan++; tries = 0; resumeFailed = false; return StartAction.NEXT_PLAN }
        failed = true; return StartAction.GIVE_UP
    }
}
