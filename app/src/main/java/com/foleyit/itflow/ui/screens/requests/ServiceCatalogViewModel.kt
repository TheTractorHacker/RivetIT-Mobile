package com.foleyit.itflow.ui.screens.requests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.foleyit.itflow.data.model.CatalogItem
import com.foleyit.itflow.data.model.CatalogResult
import com.foleyit.itflow.data.model.SubmitResult
import com.foleyit.itflow.data.repo.*
import com.foleyit.itflow.ui.util.ListLoad
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import retrofit2.HttpException

sealed interface RequestStage {
    data object Catalog : RequestStage
    data class Form(val item: CatalogItem) : RequestStage
    data class Done(val item: CatalogItem, val result: SubmitResult) : RequestStage
}

data class RequestUiState(
    val load: ListLoad<CatalogResult> = ListLoad(),
    val query: String = "",
    val stage: RequestStage = RequestStage.Catalog,
    val answers: Map<String, String> = emptyMap(),
    val errors: Map<String, FieldError> = emptyMap(),
    val submitting: Boolean = false,
    val submitError: Throwable? = null,
    /** The last send got no clear answer, so the server may have it. Only [ServiceCatalogViewModel.resend] sends again. */
    val unconfirmed: Boolean = false,
    /** One id per opened form, sent with every attempt so the server can recognise a repeat. */
    val requestId: String = "",
    /** The answers of a send that got no clear answer, kept to spot an edit made after it. */
    val unclearAnswers: Map<String, String>? = null,
    /** The server already has this id with different answers: only [ServiceCatalogViewModel.sendAsNew] sends. */
    val changedAfterSend: Boolean = false,
)

class ServiceCatalogViewModel(
    private val repo: CatalogRepository = ApiCatalogRepository(),
    private val cache: FeatureCache = FeatureCache.shared,
    private val newRequestId: () -> String = { java.util.UUID.randomUUID().toString() },
    private val pause: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) : ViewModel() {

    private val _state = MutableStateFlow(RequestUiState(load = ListLoad.initial(cache.catalog)))
    val state: StateFlow<RequestUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        _state.update { it.copy(load = it.load.started()) }
        viewModelScope.launch {
            try {
                val result = repo.load()
                cache.catalog = result
                _state.update { it.copy(load = it.load.succeeded(result)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(load = it.load.failed(e)) }
            }
        }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun open(item: CatalogItem) = _state.update {
        it.copy(stage = RequestStage.Form(item), answers = emptyMap(), errors = emptyMap(), submitError = null, submitting = false, unconfirmed = false,
            requestId = newRequestId(), unclearAnswers = null, changedAfterSend = false)
    }

    /** Leaves the form (answers are dropped) or the result screen. */
    fun backToCatalog() = _state.update {
        it.copy(stage = RequestStage.Catalog, answers = emptyMap(), errors = emptyMap(), submitError = null, submitting = false, unconfirmed = false)
    }

    /** Stores an answer and clears the answers (and errors) of any field this change hides. */
    fun setAnswer(key: String, value: String) {
        _state.update { s ->
            val form = s.stage as? RequestStage.Form ?: return@update s
            val next = ShowIfEvaluator(form.item.fields).clearHidden(s.answers + (key to value))
            val visible = next.keys
            s.copy(answers = next, errors = s.errors.filterKeys { it != key && it in visible }, submitError = null)
        }
    }

    /** Sends again after an unclear outcome, once the user has said they checked. */
    fun resend() {
        _state.update { it.copy(unconfirmed = false) }
        submit()
    }

    /** Sends the edited answers as a separate request, once the user has agreed to that. */
    fun sendAsNew() {
        _state.update { it.copy(requestId = newRequestId(), unclearAnswers = null, changedAfterSend = false, unconfirmed = false) }
        submit()
    }

    fun submit() {
        val s = _state.value
        val form = s.stage as? RequestStage.Form ?: return
        if (s.submitting || s.unconfirmed || s.changedAfterSend) return
        val errors = RequestFormLogic.validate(form.item.fields, s.answers)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        val payload = RequestFormLogic.buildAnswers(form.item.fields, s.answers)
        _state.update { it.copy(submitting = true, submitError = null, errors = emptyMap()) }
        viewModelScope.launch {
            try {
                val result = send(form.item.id, payload, s.requestId)
                _state.update { it.copy(stage = RequestStage.Done(form.item, result), submitting = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = (e as? HttpException)?.code()
                _state.update {
                    // 422 is also a plain validation refusal; it means "id already used" only after an unclear send.
                    if (code == 422 && it.unclearAnswers != null && it.unclearAnswers != payload) {
                        it.copy(submitting = false, submitError = null, changedAfterSend = true)
                    } else {
                        // A missing ticket_id is a success reply we can't read: the request may well exist.
                        val unclear = outcomeUnclear(e) || code == 409 || e is UnexpectedResponseException
                        it.copy(
                            submitting = false, submitError = e, unconfirmed = unclear,
                            unclearAnswers = if (unclear) it.unclearAnswers ?: payload else it.unclearAnswers,
                        )
                    }
                }
            }
        }
    }

    /** 409 means an earlier send with this id is still being processed, so wait and ask again with the same id. */
    private suspend fun send(itemId: Int, answers: Map<String, String>, requestId: String): SubmitResult {
        for (wait in BUSY_WAITS_MS) {
            try {
                return repo.submit(itemId, answers, null, requestId)
            } catch (e: HttpException) {
                if (e.code() != 409) throw e
                pause(wait)
            }
        }
        return repo.submit(itemId, answers, null, requestId)
    }

    companion object {
        private val BUSY_WAITS_MS = longArrayOf(2_000, 4_000, 8_000)

        val Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ServiceCatalogViewModel() as T
        }
    }
}
