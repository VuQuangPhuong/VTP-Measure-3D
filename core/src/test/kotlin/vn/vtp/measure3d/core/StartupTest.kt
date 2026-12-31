package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.measure.*

class StartupTest {
    private val sizes = listOf(640 to 480, 1280 to 720, 1920 to 1080, 4080 to 3060)

    @Test fun `khong chon anh qua lon va luon co cau hinh mac dinh de lui ve`() {
        val p = StartPlans.build(sizes, 640 to 480, true); assertEquals(listOf("1920x1080+sau", "mac-dinh+sau", "mac-dinh"), p.map { it.key }); assertEquals(2, p[0].option)
        assertEquals(listOf("mac-dinh"), StartPlans.build(listOf(640 to 480), 640 to 480, false).map { it.key }); assertEquals(listOf("mac-dinh+sau", "mac-dinh"), StartPlans.build(emptyList(), 640 to 480, true).map { it.key })
        assertEquals("mac-dinh+sau", StartPlans.build(sizes, 640 to 480, true, "mac-dinh+sau").first().key)
    }

    /** Chạy đồng hồ giả tới [end], trả về các quyết định khác NONE. */
    private fun run(s: StartSupervisor, from: Long, end: Long, act: (StartAction, Long) -> Unit = { _, _ -> }): List<StartAction> { val out = ArrayList<StartAction>(); for (t in from..end step 300) s.decide(t).let { if (it != StartAction.NONE) { out += it; act(it, t) } }; return out }

    @Test fun `camera mo ma khong gui anh thi doi cau hinh roi bao loi, khong cho mai`() {
        val s = StartSupervisor(3); s.started(0); val a = run(s, 0, 60_000) { x, t -> if (x != StartAction.GIVE_UP) s.started(t) }
        assertEquals(listOf(StartAction.NEXT_PLAN, StartAction.NEXT_PLAN, StartAction.GIVE_UP), a); assertTrue(s.failed); assertEquals(2, s.plan)
        val t = StartSupervisor(3); t.started(0); var end = 0L; run(t, 0, 60_000) { x, at -> if (x == StartAction.GIVE_UP) end = at else t.started(at) }; assertTrue("$end ms", end in 1..20_000)
    }

    @Test fun `camera dang ban thi thu lai truoc khi doi cau hinh`() {
        val s = StartSupervisor(2); s.startFailed(0); val a = run(s, 0, 30_000) { x, t -> if (x != StartAction.GIVE_UP) s.startFailed(t) }
        assertEquals(List(3) { StartAction.RETRY } + StartAction.NEXT_PLAN + List(3) { StartAction.RETRY } + StartAction.GIVE_UP, a)
        val ok = StartSupervisor(2); ok.startFailed(0); assertEquals(StartAction.RETRY, ok.decide(1500)); ok.started(1500); ok.frame(1700); assertTrue(ok.live); assertEquals(0, ok.plan)
    }

    @Test fun `dang do ma mat hinh thi mo lai, khong doi cau hinh va khong mat moc`() {
        val s = StartSupervisor(3); s.started(0); for (t in 300L..10_000 step 33) { s.frame(t); assertEquals(StartAction.NONE, s.decide(t)) }
        val a = run(s, 10_000, 60_000) { x, t -> if (x == StartAction.RETRY) s.started(t) }; assertEquals(List(3) { StartAction.RETRY } + StartAction.GIVE_UP, a); assertEquals(0, s.plan)
        s.started(61_000); s.frame(61_100); assertFalse("bấm Thử lại thì chạy tiếp được", s.failed)
    }
}
