package app.docarchive.android

import android.app.Application
import kotlinx.coroutines.launch

class DocArchiveApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch { container.session.restore() }
    }
}
