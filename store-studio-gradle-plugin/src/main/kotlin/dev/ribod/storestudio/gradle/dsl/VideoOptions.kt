package dev.ribod.storestudio.gradle.dsl

import dev.ribod.storestudio.annotations.DeviceFamily
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.ProjectLayout
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import javax.inject.Inject

/** Videos of the app: where they are and what the `storeVideo…` tasks record. */
public abstract class VideoOptions @Inject constructor(
    objects: ObjectFactory,
    layout: ProjectLayout,
) {
    /** Folder with the `*.video.json` files. */
    public val directory: DirectoryProperty = objects.directoryProperty()
        .convention(layout.projectDirectory.dir("videos"))

    /** Device families the clips are recorded on. By default the ones of `defaultDevices`. */
    public val devices: SetProperty<DeviceFamily> = objects.setProperty(DeviceFamily::class.java)

    /** Unit test task the clips are compiled with. By default the one of `variant`. */
    public val testTask: Property<String> = objects.property(String::class.java)

    /** Memory of the programs that record the clips and draw the videos. */
    public val maxHeapSize: Property<String> = objects.property(String::class.java)
        .convention("2g")
}
