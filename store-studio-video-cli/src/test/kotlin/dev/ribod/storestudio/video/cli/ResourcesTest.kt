package dev.ribod.storestudio.video.cli

import dev.ribod.storestudio.video.model.MediaItem
import dev.ribod.storestudio.video.model.TextItem
import dev.ribod.storestudio.video.model.VideoJson
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ResourcesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var videos: VideoFolder

    private fun file(path: String, text: String) =
        File(temporary.root, path).apply { parentFile.mkdirs() }.writeText(text)

    private fun values(path: String, body: String) = file(path, "<resources>$body</resources>")

    @Before
    fun project() {
        file("settings.gradle.kts", "")
        val app = "app/src/main/res"
        values(
            "$app/values/strings.xml",
            """<string name="title">  It\'s
                 yours\nnow "  " &amp; <b>free</b> </string>
            <string name="hello">Hello %1${'$'}s, %2${'$'}d days</string>
            <string name="shared">From the app</string>
            <string name="only_english">Only English</string>
            <plurals name="days"><item quantity="one">%d day</item><item quantity="other">%d days</item></plurals>
            <color name="brand">#38F</color><color name="link">@color/brand</color>""",
        )
        values("$app/values-es/strings.xml", """<string name="title">Es tuyo</string>""")
        values("$app/values-es-rMX/strings.xml", """<string name="title">Es tuyo, wey</string>""")
        values(
            "app/src/debug/res/values/strings.xml",
            """<string name="debug">Only debug</string>""",
        )
        values("app/src/androidTest/res/values/strings.xml", """<string name="test">No</string>""")
        values(
            "app/build/x/src/main/res/values/strings.xml",
            """<string name="built">No</string>""",
        )
        for (module in listOf("one", "two")) {
            values(
                "feature/$module/src/main/res/values/strings.xml",
                """<string name="twice">$module</string><string name="shared">$module</string>""",
            )
        }
        val shared = "shared/src/commonMain/composeResources"
        values(
            "$shared/values/strings.xml",
            """<string name="title">Don't "quote"\nme</string><string name="hi">Hi %1${'$'}s</string>""",
        )
        values("$shared/values-es/strings.xml", """<string name="title">No "cites"</string>""")
        file(
            "$app/drawable/mark.xml",
            """<vector xmlns:android="http://schemas.android.com/apk/res/android"
              android:viewportWidth="10" android:viewportHeight="10">
              <group android:translateX="5"><path android:fillColor="@color/brand"
              android:pathData="M0,0H5V10H0Z"/></group></vector>""",
        )
        file(
            "$app/drawable/themed.xml",
            """<vector xmlns:android="http://schemas.android.com/apk/res/android"
              android:viewportWidth="10" android:viewportHeight="10">
              <path android:fillColor="?attr/colorPrimary" android:pathData="M0,0H5V10H0Z"/></vector>""",
        )
        for (folder in listOf("drawable-mdpi", "drawable-xxhdpi", "drawable-night-xxxhdpi")) {
            file("$app/$folder/photo.png", folder)
        }
        file("$app/drawable-es-mdpi/photo.png", "spanish")
        videos = VideoFolder(File(temporary.root, "app/videos"))
    }

    private fun open(
        items: String,
        type: String = "text",
        locales: String = "\"es-419\",\"en-US\"",
    ) = VideoFolder(File(temporary.root, "app/videos")).run {
        file("v").delete()
        create(
            "v",
            VideoJson.parse(
                """{"schemaVersion":1,"id":"v","size":"90x160","duration":2,"locales":[$locales],
                    "tracks":[{"id":"t","type":"$type","items":[{"id":"i","start":0,"end":2,$items}]}]}""",
            ),
        )
        open("v")
    }

    private fun text(value: String, locale: String, locales: String = "\"$locale\""): String {
        val video = open(""""text":$value""", locales = locales)
        assertEquals(emptyList<String>(), video.problems.filter { it.error }.map { it.message })
        val item = video.project.tracks.single().items.single() as TextItem
        return item.text.resolve(locale, video.project.locales)
    }

    private fun failure(value: String) =
        open(""""text":$value""").problems.single { it.error }.message

    @Test
    fun `android texts follow the rules of strings xml`() {
        assertEquals("It's yours\nnow    & free", text("\"@string/title\"", "en-US"))
        assertEquals("Hello Ana, 3 days", text(HELLO, "en-US"))
        assertEquals("1 day", text("""{"resource":"@plurals/days","count":1}""", "en-US"))
        assertEquals("4 days", text("""{"resource":"@plurals/days","count":4}""", "en-US"))
    }

    @Test
    fun `a wrong code in a text does not stop the video`() {
        assertEquals("uZZZZ é u12", androidText("\\uZZZZ \\u00e9 \\u12"))
    }

    @Test
    fun `compose texts keep their quotes`() {
        assertEquals("Don't \"quote\"\nme", text("\"Res.string.title\"", "en-US"))
        assertEquals("No \"cites\"", text("\"Res.string.title\"", "es-419"))
        assertEquals("Hi Ana", text("""{"resource":"Res.string.hi","args":["Ana"]}""", "en-US"))
    }

    @Test
    fun `each language gets its text like in Android`() {
        assertEquals("Es tuyo", text("\"@string/title\"", "es-419"))
        assertEquals("Es tuyo, wey", text("\"@string/title\"", "es-MX"))
        assertEquals("Es tuyo", text("\"@string/title\"", "es-AR"))
        assertEquals("Only debug", text("\"@string/debug\"", "en-US"))
        // Only one language comes from the app
        val mixed = """{"es-419":"@string/title","en-US":"Written here"}"""
        assertEquals("Written here", text(mixed, "en-US", "\"es-419\",\"en-US\""))
        assertEquals("Es tuyo", text(mixed, "es-419", "\"es-419\",\"en-US\""))
    }

    @Test
    fun `a missing translation is a warning`() {
        val problem = open("\"text\":\"@string/only_english\"").problems.single()
        assertTrue(!problem.error && "es-419" in problem.message)
    }

    @Test
    fun `nothing is chosen in silence`() {
        assertEquals("From the app", text("\"@string/shared\"", "en-US"))
        assertEquals("one", text("\":feature:one#@string/shared\"", "en-US"))
        assertTrue("write :feature:one#@string/twice" in failure("\"@string/twice\""))
        for (name in listOf("nope", "test", "built")) {
            assertTrue("there is no" in failure("\"@string/$name\""))
        }
        assertTrue("needs a count" in failure("\"@plurals/days\""))
        assertTrue("args" in failure("""{"resource":"@string/hello","args":["Ana"]}"""))
        assertThrows(VideoException::class.java) { videos.load("v") }
    }

    @Test
    fun `colours pictures and vectors`() {
        val media = open("\"colors\":[\"@color/link\",\"#000000\"]", "media").project
        val item = media.tracks.single().items.single() as MediaItem
        assertEquals(listOf("#3388FF", "#000000"), item.colors)

        fun picture(name: String, locale: String): File {
            val video = open("\"image\":\"@drawable/$name\"", "media")
            val image = (video.project.tracks.single().items.single() as MediaItem).image!!
            return videos.asset(image.resolve(locale, listOf("es-419")))
        }
        assertEquals("drawable-xxhdpi", picture("photo", "en-US").readText())
        assertEquals("spanish", picture("photo", "es-419").readText())
        val mark = Bitmap.makeFromImage(Image.makeFromEncoded(picture("mark", "en-US").readBytes()))
        assertEquals(0, mark.getColor(100, 500))
        assertEquals(0xFF3388FF.toInt(), mark.getColor(900, 500))
        val refused = assertThrows(VideoException::class.java) { picture("themed", "en-US") }
        assertTrue("depends on the theme" in refused.message!!)
    }

    @Test
    fun `only resources can be read from the project`() {
        file("local.properties", "secret")
        for (path in listOf("local.properties", "app/src/main/res/../../../../local.properties")) {
            assertThrows(VideoException::class.java) { videos.asset("resource:$path") }
        }
    }

    @Test
    fun `resources can be searched and changes are seen`() {
        val search = OPERATIONS.single { it.name == "resources" }
        fun find(text: String) = search.run(videos, Args.parse(search, listOf(text))).text
        assertEquals(":shared#Res.string.hi  Hi %1\$s", find("Res.string.hi"))
        assertTrue(":app#@drawable/mark" in find("mark"))
        open("\"text\":\"@string/debug\"")
        assertEquals("Only debug", shown())
        values("app/src/debug/res/values/strings.xml", """<string name="debug">Changed</string>""")
        assertEquals("Changed", shown())
    }

    private fun shown() = (videos.load("v").tracks.single().items.single() as TextItem)
        .text.resolve("en-US", listOf("en-US"))

    private companion object {
        const val HELLO = """{"resource":"@string/hello","args":["Ana",3]}"""
    }
}
