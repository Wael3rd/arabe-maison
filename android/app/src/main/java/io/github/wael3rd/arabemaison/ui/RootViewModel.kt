package io.github.wael3rd.arabemaison.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.wael3rd.arabemaison.audio.Speaker
import io.github.wael3rd.arabemaison.content.ContentRepository
import io.github.wael3rd.arabemaison.data.DiagnosticsLog
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.sync.AccountService
import javax.inject.Inject

/** Fabrique le contrôleur des écrans à partir des interfaces liées par Hilt, et lance le démarrage une seule fois. */
@HiltViewModel
class RootViewModel @Inject constructor(
    repo: ProgressRepository,
    contentRepo: ContentRepository,
    account: AccountService,
    speaker: Speaker,
    clock: AppClock,
    log: DiagnosticsLog,
) : ViewModel() {
    val app = AppController(repo, contentRepo, account, speaker, clock, log, viewModelScope).also { it.start() }
}
