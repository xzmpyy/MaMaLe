package com.example.mamale

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mamale.data.LocalStore
import com.example.mamale.domain.Ledger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppState(
    val ledger: Ledger? = null,
    val busy: Boolean = false,
    val resetting: Boolean = false,
    val generation: Long = 0,
    val error: String? = null,
)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = LocalStore(app)
    private val mutable = MutableStateFlow(AppState())
    val state = mutable.asStateFlow()

    init {
        load()
    }

    fun load() = run { store.load(compact = true) }

    suspend fun details(game: com.example.mamale.domain.Game) =
        withContext(Dispatchers.IO) { store.details(game) }

    fun dismiss() {
        mutable.value = mutable.value.copy(error = null)
    }

    fun save(next: Ledger, done: () -> Unit) {
        val old = mutable.value.ledger ?: return
        run(done) {
            store.save(old, next)
            next.copy(games = next.games.map { it.compact() })
        }
    }

    fun reset() = run(resetting = true) { store.reset() }

    private fun run(done: () -> Unit = {}, resetting: Boolean = false, block: () -> Ledger) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, resetting = resetting, error = null)
        viewModelScope.launch {
            try {
                val minimum = if (resetting) launch { delay(500) } else null
                val saved = withContext(Dispatchers.IO) { block() }
                minimum?.join()
                mutable.value =
                    AppState(saved, generation = mutable.value.generation + if (resetting) 1 else 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value =
                    mutable.value.copy(
                        busy = false,
                        resetting = false,
                        error =
                            if (e is IllegalArgumentException || e is IllegalStateException)
                                e.message
                            else "本地数据读写失败，请检查可用空间并重试",
                    )
                return@launch
            }
            done()
        }
    }

    override fun onCleared() = store.close()
}
