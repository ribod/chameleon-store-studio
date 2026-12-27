package dev.ribod.storestudio.video.model

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimelineTest {
    private val video =
        VideoJson.decode(javaClass.getResource("/version-1.video.json")!!.readText())
    private val spanish = Timeline(video, "es-419")
    private val phone = video.tracks.filterIsInstance<DeviceTrack>().single()

    @Test
    fun `a missing locale falls back by language and then to the first locale`() {
        val text = Localized(byLocale = mapOf("en-US" to "hi", "es-419" to "hola"))
        val order = listOf("es-419", "en-US")
        assertEquals("hola", text.resolve("es-MX", order))
        assertEquals("hi", text.resolve("en-GB", order))
        assertEquals("hola", text.resolve("fr", order))
        assertEquals("all", Localized("all").resolve("fr", order))
    }

    @Test
    fun `items change exactly at their edge`() {
        assertEquals("home", spanish.active(phone.items, 3.999)?.id)
        assertEquals("inbox", spanish.active(phone.items, 4.0)?.id)
        assertNull(spanish.active(phone.items, 8.0))
    }

    @Test
    fun `clip seconds follow the mark of each locale and the speed`() {
        val home = phone.items[0]
        val inbox = phone.items[1]
        fun second(locale: String, i: ScreenItem, t: Double) =
            Timeline(video, locale).clipSecond(i.clip, i.from, i.start, i.speed, t)
        assertEquals(4.8, second("es-419", home, 1.0), 1e-9)
        assertEquals(4.7, second("en-US", home, 1.0), 1e-9)
        assertEquals(15.0, second("en-US", inbox, 6.0), 1e-9)
    }

    @Test
    fun `the camera keeps what a key does not say and lands on its zone`() {
        val still = phone.copy(sway = 0.0, beat = null)
        val before = spanish.pose(still, 1.0)
        assertEquals(0.65, before.size, 1e-9)
        val after = spanish.pose(still, 7.0)
        assertEquals(0.9, after.size, 1e-9)
        assertEquals(before.x, after.x, 1e-9)
        assertEquals(0.5, after.focusX, 1e-9)
        assertEquals(0.078, after.focusY, 1e-9)
        val half = spanish.pose(still, 2.4)
        assertTrue(half.size > 0.65 && half.yaw > -14)
    }

    @Test
    fun `a rotated point gets closer to the viewer on one side`() {
        val pose = Pose(yaw = 30.0)
        val left = pose.project(-400.0, 0.0, 0.0, 2700.0).first
        val right = pose.project(400.0, 0.0, 0.0, 2700.0).first
        assertTrue(abs(left) > abs(right))
        assertEquals(-5.0 to 3.0, Pose().project(-5.0, 3.0, 0.0, 2700.0))
    }

    @Test
    fun `a moving zone keeps its last place and is written back the same`() {
        val text = """{"schemaVersion":1,"id":"v","size":"90x160","duration":9,"locales":["en"],
            "clips":{"app":{"src":"a","zones":{"card":[[1,0,0,0.5,0.1],[2,0,0.4,0.5,0.1]]}}},
            "tracks":[{"id":"p","type":"device","items":[
            {"id":"i","start":3,"end":9,"clip":"app","from":0.5}]}]}"""
        val video = VideoJson.decode(text)
        val item = (video.tracks.single() as DeviceTrack).items.single()
        fun top(t: Double) = Timeline(video, "en").zone(ZoneRef.Named("card"), item, t)?.y
        assertEquals(listOf(0.0, 0.0, 0.4, 0.4), listOf(3.0, 4.4, 4.5, 8.0).map(::top))
        assertNull(Timeline(video, "en").zone(ZoneRef.Named("other"), item, 3.0))
        assertEquals(video, VideoJson.decode(VideoJson.format(VideoJson.parse(text))))
    }

    @Test
    fun warnsWhenAPartPlaysTheStartOfTheNextOne() {
        fun problems(end: Double) = VideoJson.decode(
            """{"schemaVersion":1,"id":"v","size":"540x960","duration":10,"locales":["en"],
            "clips":{"app":{"src":"app","marks":{"home":5}}},"tracks":[
            {"id":"p","type":"device","items":[
            {"id":"a","start":0,"end":$end,"clip":"app","from":2},
            {"id":"b","start":$end,"end":9,"clip":"app","from":"home"}]}]}""",
        ).check()
        assertEquals(emptyList(), problems(3.0))
        assertEquals("a", problems(3.4).single().where)
    }
}
