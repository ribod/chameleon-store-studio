package dev.ribod.storestudio.video.engine

import org.jetbrains.skia.DirectContext

/**
 * The graphics card of a Mac, without a window. Skiko has it but only opens it for its own windows,
 * so it is reached by reflection; without it, or in another system, null means drawing with the CPU.
 */
internal object MetalCard {
    private val api by lazy { Class.forName("org.jetbrains.skiko.MetalApiKt") }
    private val pool by lazy {
        api.methods.first { it.name == "autoreleasepool" }
    }

    fun context(): DirectContext? = runCatching {
        if ("mac" !in System.getProperty("os.name").lowercase()) return null
        org.jetbrains.skiko.Library.load()
        val auto = Class.forName("org.jetbrains.skiko.GpuPriority").enumConstants[0]
        val adapter = api.methods.first { it.name == "chooseMetalAdapter" }.invoke(null, auto)
        val card = adapter.javaClass.getMethod("getPtr").invoke(adapter)
        // The method uses nothing of its object, which would need a window to be made
        val owner = Class.forName("org.jetbrains.skiko.swing.MetalSwingRedrawer")
        val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe")
            .apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val pointer = owner.getDeclaredMethod("makeMetalContext", Long::class.java)
            .apply { isAccessible = true }.invoke(unsafe.allocateInstance(owner), card)
        DirectContext::class.java.getConstructor(Long::class.java).newInstance(pointer)
            // The 256 MB of Skia are only more memory: the clips change in every frame
            .also { it.resourceCacheLimit = 128L shl 20 }
    }.getOrNull()

    /** Metal leaves objects for later in every frame; this frees them. */
    fun <T> pool(block: () -> T): T {
        var out: Result<T>? = null
        val run: () -> Unit = { out = runCatching(block) }
        pool.invoke(null, run)
        return out!!.getOrThrow()
    }
}
