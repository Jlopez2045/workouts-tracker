package dev.xrob0t.base

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.xrob0t.base.core.data.di.ApplicationScope
import dev.xrob0t.base.core.data.seed.CatalogueSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point.
 *
 * `@HiltAndroidApp` is what triggers Dagger's code generation for the whole
 * dependency graph — it must sit on the Application class and nowhere else.
 *
 * The only work here is seeding the exercise catalogue, and it is launched on
 * the application scope rather than awaited: it touches the database off the
 * main thread and no frame waits for it. Everything else belongs in an
 * `androidx.startup.Initializer` or lazy injection, because work in `onCreate`
 * delays cold start directly.
 */
@HiltAndroidApp
class MainApplication : Application() {
    @Inject
    lateinit var seeder: CatalogueSeeder

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        scope.launch { seeder.seedIfEmpty() }
    }
}
