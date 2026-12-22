package dev.ribod.storestudio.ksp

import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider

/**
 * Service provider interface for [StoreStudioSymbolProcessor].
 *
 * Registered in `META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider`
 * to enable compile-time symbol discovery in KSP 2.x.
 *
 * Extracts Gradle configuration arguments:
 * - `storeStudio.modulePath`: Gradle module path (e.g. `":feature:onboarding"`).
 * - `storeStudio.projectRootDir`: Absolute path to project root directory for path relativization.
 */
public class StoreStudioSymbolProcessorProvider : SymbolProcessorProvider {

    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor {
        val rawModulePath = environment.options[OPTION_MODULE_PATH]?.trim()
        val modulePath = if (rawModulePath.isNullOrEmpty()) {
            environment.logger.warn(
                "Store Studio KSP: missing option '$OPTION_MODULE_PATH'; falling back to " +
                    "'$DEFAULT_MODULE_PATH'. Apply the 'dev.ribod.storestudio' Gradle plugin or " +
                    "pass ksp { arg(\"$OPTION_MODULE_PATH\", project.path) }.",
            )
            DEFAULT_MODULE_PATH
        } else {
            rawModulePath
        }

        val rawRootDir = environment.options[OPTION_PROJECT_ROOT_DIR]?.trim()
        val projectRootDir = if (rawRootDir.isNullOrEmpty()) {
            environment.logger.warn(
                "Store Studio KSP: missing option '$OPTION_PROJECT_ROOT_DIR'; falling back to " +
                    "'$DEFAULT_ROOT_DIR'. Source paths in the manifest may not relativize cleanly.",
            )
            DEFAULT_ROOT_DIR
        } else {
            rawRootDir
        }

        return StoreStudioSymbolProcessor(
            codeGenerator = environment.codeGenerator,
            logger = environment.logger,
            modulePath = modulePath,
            projectRootDir = projectRootDir,
        )
    }

    public companion object {
        public const val OPTION_MODULE_PATH: String = "storeStudio.modulePath"
        public const val OPTION_PROJECT_ROOT_DIR: String = "storeStudio.projectRootDir"
        public const val DEFAULT_MODULE_PATH: String = ":app"
        public const val DEFAULT_ROOT_DIR: String = "."
    }
}
