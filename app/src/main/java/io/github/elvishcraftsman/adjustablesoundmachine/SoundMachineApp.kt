package io.github.elvishcraftsman.adjustablesoundmachine

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SoundMachineApp : Application() {
    lateinit var store: SoundStore
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        store = SoundStore(getSharedPreferences("sounds", MODE_PRIVATE))
        // Keep the widget and tile in step with whatever changed the state.
        scope.launch {
            store.state
                .map { Triple(it.playing, it.current.name, it.cycling) }
                .distinctUntilChanged()
                .collect {
                    PlayerWidget.refresh(this@SoundMachineApp)
                    PlayTileService.refresh(this@SoundMachineApp)
                }
        }
    }
}

val Context.store: SoundStore get() = (applicationContext as SoundMachineApp).store
